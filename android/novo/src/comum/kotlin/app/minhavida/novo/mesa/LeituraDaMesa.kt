package app.minhavida.novo.mesa

import androidx.compose.runtime.*
import app.minhavida.dados.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

/** O recado dentro da caixa. desfaz: com o botão, por 6 s. */
internal class Dizer(val texto: String, val desfaz: Boolean)
/** O que ele acabou de mandar, até o servidor contar. */
internal class Enviada(val texto: String, val em: Long)

/**
 * O que a Mesa do celular sabe além de EstadoDaMesa: o que está aberto nesta visita, qual destaque está grande, para quem é a próxima fala.
 * Regras em docs/nativo/MESA.md, "A Mesa do celular". Nada aqui chama o Claude.
 */
@Stable internal class LeituraDaMesa(private val est: EstadoDaMesa) {
    private val cs get() = est.cs; private val rede get() = est.rede; private val prefs get() = cs.mv.prefs
    /** Uma tela por vez pergunta ao servidor: a Mesa, a lista e a peça podem estar montadas juntas. */
    val vigia = Mutex()

    /* ---------- na tela ---------- */
    /** Abertas por ele ou lidas nesta visita: continuam inteiras até ele sair, para o texto não pular. */
    val abertas = mutableStateMapOf<String, Boolean>(); /** eram novas quando ele chegou */ val eramNovas = mutableStateMapOf<String, Boolean>()
    val falas: List<FalaDaMesa> get() = rede.falas.filter { !it.guardada }
    val novas: List<FalaDaMesa> get() = falas.filter { !it.vista && !it.andando }
    fun frente(id: String): Frente? = rede.frentes[id]; val frentes: Collection<Frente> get() = rede.frentes.values
    fun leu(ids: List<String>) { val l = ids.filter { i -> rede.falas.any { it.peca == i && !it.vista } }; if (l.isEmpty()) return; for (i in l) { abertas[i] = true; eramNovas[i] = true }; rede.marcar(l, "vista", true) }
    fun viu(id: String) { val l = est.folhas(id).filter { est.peca(it)?.vista == false }; rede.marcar(l, "vista", true) }
    fun saiu() { abertas.clear(); eramNovas.clear() }
    fun trabalhando() = rede.pecas.values.filter { it.fazendo && (it.tipo == "passo" || it.conteudo.txt("estado") == "rodando") }.sortedByDescending { it.em }
    /** O que se consulta, do que chegou por último ao mais antigo. */
    fun lista(c: Consulta): List<PecaDaMesa> = rede.pecas.values.filter { consultaDe(it) == c && !it.fazendo }.sortedByDescending { it.em }
    fun respostas(): List<FalaDaMesa> = rede.falas.filter { !it.andando && it.resposta.isNotEmpty() }.sortedByDescending { it.em }
    fun contagem(c: Consulta): Int = if (c == Consulta.RESPOSTAS) novas.size else rede.pecas.values.count { consultaDe(it) == c && contaComoNova(it) }

    /* ---------- o que precisa dele ---------- */
    /** O mais novo primeiro. Um pedido que ele já respondeu daqui não volta enquanto o servidor não conta. */
    val pede: List<EsperaEle> get() = rede.pede.filter { p -> p.tipo != "ok" || est.peca(p.peca)?.let { est.respondida(it) } == null }
    /** Na folha, primeiro o que trava um trabalho. */
    val pedeNaFolha: List<EsperaEle> get() = pede.sortedByDescending { it.tipo == "ok" || it.tipo == "duvida" }
    fun dispensa(p: EsperaEle) { rede.marcar(listOf(p.id), "fora", true); est.faz("Não espera mais") { rede.marcar(listOf(p.id), "fora", false); rede.jaMudou() } }

    /* ---------- o destaque ---------- */
    private var escolhido by mutableStateOf("")
    private var recolhidos by mutableStateOf(prefs.getStringSet("mesa.recolhidos", emptySet())!!.toSet()); private fun chave(d: Destaque) = "${d.id}:${d.em}"
    private fun recolhe(l: Set<String>) { recolhidos = l; prefs.edit().putStringSet("mesa.recolhidos", l).apply() }
    /** Um grande por vez: o que ele abriu; senão o primeiro que ainda espera resposta; senão o último que só informa. */
    val grande: Destaque? get() { val l = rede.destaques.filter { chave(it) !in recolhidos }; return l.find { it.id == escolhido } ?: l.firstOrNull { it.espera } ?: l.lastOrNull { it.quer.isEmpty() && it.estado.isEmpty() } }
    /** Os que ainda pedem lugar grande, na ordem do servidor. Quem escolhe um por vez no computador é a Bancada. */
    val destaques: List<Destaque> get() = rede.destaques.filter { chave(it) !in recolhidos && (it.espera || it.quer.isEmpty() && it.estado.isEmpty()) }
    fun mostraGrande(id: String) { rede.destaques.find { it.id == id }?.let { recolhe(recolhidos - chave(it)) }; escolhido = id }
    /** O X: guarda para depois, só neste aparelho, e o que espera resposta continua esperando. O que só informa não tem o que esperar: sai de vez. */
    fun recolheDestaque(d: Destaque, diz: String = "Recolhida. Está na conversa, em miniatura", volta: () -> Unit = {}) { if (d.quer.isEmpty() && d.estado.isEmpty()) return jaFalei(d, volta); val era = recolhidos; recolhe((recolhidos + chave(d)).filter { c -> rede.destaques.any { chave(it) == c } }.toSet()); escolhido = ""; est.faz(diz) { recolhe(era); volta() } }
    /** "Já falei disso": ele respondeu conversando. Sai de todos os aparelhos, sem mensagem, com Desfazer. */
    fun jaFalei(d: Destaque, volta: () -> Unit = {}) { escolhido = ""; if (resp?.id == d.id) tira(); rede.tirarDestaque(d.id, true); est.faz("Tirada da Mesa. Está na conversa") { rede.tirarDestaque(d.id, false); volta() } }
    fun aprova(d: Destaque) { escolhido = d.id; rede.responderDestaque(d.id, "aprovado") { avisa(it) }; est.falaDireto(d.conversa, "Aprovado: ${d.nome}"); escolhido = ""; avisa("${frente(d.frente)?.nome ?: "Resposta"}: aprovada") }

    /* ---------- para quem é a próxima fala ---------- */
    var resp by mutableStateOf<EsperaEle?>(null); private set
    var falar by mutableStateOf<List<String>>(emptyList()); private set
    /** Ele tocou em Trocar. */ var escolheu by mutableStateOf<Assunto?>(null)
    /** O que o carteiro achou enquanto ele escreve. */ var achou by mutableStateOf<Assunto?>(null)
    var focar by mutableIntStateOf(0); private set
    fun responde(p: EsperaEle) { resp = p; falar = emptyList(); escolheu = null; focar++ }
    fun fala(l: List<String>) { falar = l; resp = null; escolheu = null; est.soltaTudo(); focar++ }
    fun tira() { resp = null; falar = emptyList() }
    fun donoDe(id: String): Assunto? = est.folhas(id).firstOrNull()?.let { i -> if (ehFala(i)) rede.falas.find { it.peca == i }?.conversa else est.peca(i)?.dono }
    fun frenteDeId(id: String): Frente? = est.folhas(id).firstOrNull()?.let { i -> if (ehFala(i)) rede.falas.find { it.peca == i }?.frente else est.peca(i)?.frente }?.let(::frente)
    /** A frente e a conversa da fala que vai sair, quando já se sabe. */
    val alvo: Pair<Frente?, Assunto>? get() = resp?.let { p -> frente(p.frente) to Assunto(p.conversa, frente(p.frente)?.nome.orEmpty()) } ?: falar.firstOrNull()?.let { i -> donoDe(i)?.let { frenteDeId(i) to it } }

    var enviada by mutableStateOf<Enviada?>(null)
    /** Manda o que está na caixa. aqui: a conversa da tela aberta. Falso: a caixa fica com o texto. */
    fun manda(texto: String, aqui: String?, aoErrar: (String) -> Unit): Boolean {
        val p = resp; val para = p?.conversa ?: alvo?.second?.id ?: aqui ?: escolheu?.let { if (it.id == ASSUNTO_NOVO) "" else it.id }; val t = texto.trim()
        if (est.caixa.anexos.isEmpty() && p == null && falar.isEmpty() && obedece(t)) return true
        val ok = est.manda(t, para) { enviada = null; aoErrar(it) }; if (!ok) return false
        enviada = Enviada(t, System.currentTimeMillis()); if (para != null && para.isNotEmpty()) rede.respondeuEm(para); if (p?.tipo == "destaque") rede.responderDestaque(p.id, "mudar") { avisa(it) }
        tira(); escolheu = null; achou = null; aviso = null; return true
    }
    /** A que ele mandou já apareceu entre as falas, ou não saiu do aparelho. */
    fun enviadaChegou() { val e = enviada ?: return; val t = compacta(e.texto).take(60); if (est.presa != null || rede.falas.any { it.em > e.em - 15_000 && compacta(it.texto).startsWith(t) }) enviada = null }

    /* ---------- o que se faz com uma coisa ---------- */
    private fun curto(l: List<String>) = if (l.size == 1) est.nome(l[0]).let { if (it.length > 34) it.take(34).substringBeforeLast(' ') + "…" else it } else "${l.size} coisas"
    private fun fixadas() = est.visiveis.map { it.id }
    private fun Arrumacao.ordem(l: List<String>): Arrumacao { val fica = filterKeys { it in l }; return l.mapIndexedNotNull { i, x -> (fica[x] ?: LugarNaMesa(x)).copy(on = true, fix = true, seu = true, o = i).let { x to it } }.toMap() + filterKeys { it !in l && it !in fixadas() } }
    /** No computador: o que fica na mesa, nesta ordem. */
    fun poe(rot: String, l: List<String>) = est.faz(rot, est.lugares.ordem(l))
    fun fixada(id: String) = est.lugares[id]?.fix == true
    fun fixar(l: List<String>) { val era = fixadas(); if (l.all { it in era }) est.faz("Solta: ${curto(l)}", est.lugares.ordem(era - l.toSet())) else est.faz("Fixada no alto: ${curto(l)}", est.lugares.ordem(era + l.filter { it !in era })) }
    fun guardar(l: List<String>) { val falas = l.filter(::ehFala); val ps = l.filter { !ehFala(it) }; ps.forEach(::viu); if (falas.isNotEmpty()) rede.marcar(falas, "guardada", true); est.faz("Guardada: ${curto(l)}", est.lugares.ordem(fixadas() - l.toSet())) { if (falas.isNotEmpty()) rede.marcar(falas, "guardada", false) } }
    fun nomeDeJuntar(l: List<String>) = l.flatMap(est::folhas).let { n -> if (n.size == 2 && n.all { est.peca(it)?.tipo == "numero" }) "Comparar" else "Juntar" }
    /** a em cima de b. As duas viram uma pastilha no alto, no lugar da que já estava lá. */
    fun junta(a: String, b: String) { val de = (est.folhas(b) + est.folhas(a)).distinct(); est.soltaTudo(); if (a == b) return; if (de.size > GradeDaMesa.MAX_JUNTAS) return avisa("Cabem três juntas. Separe uma antes.")
        val g = "jt_" + java.util.UUID.randomUUID().toString().take(8); val era = fixadas(); val j = era.indexOfFirst { it == a || it == b }; val l = (era - setOf(a, b)).toMutableList(); l.add(if (j < 0) l.size else j.coerceAtMost(l.size), g)
        est.faz((if (nomeDeJuntar(listOf(a, b)) == "Comparar") "Comparadas" else "Juntas") + if (est.pc) "" else " e fixadas no alto", (est.lugares - setOf(a, b) + (g to LugarNaMesa(g, de = de))).ordem(l)) }
    fun separa(id: String) { val de = est.lugares[id]?.de ?: return; val l = fixadas().flatMap { if (it == id) de else listOf(it) }.distinct(); est.faz("Separadas", (est.lugares - id).ordem(l)) }
    fun move(id: String, junto: String, depois: Boolean) { val l = (fixadas() - id).toMutableList(); val i = l.indexOf(junto); if (i < 0) return; l.add(if (depois) i + 1 else i, id); if (l != fixadas()) est.faz("Peça movida", est.lugares.ordem(l)) else est.soltaTudo() }

    /* ---------- ordens e recados ---------- */
    fun desfaz() { val r = est.passado.lastOrNull()?.rot; if (r != null && est.desfaz()) avisa("Desfeito.") else avisa("Nada para desfazer.") }
    fun obedece(t: String): Boolean { if (est.pc) return est.bancada.obedece(t); val s = est.sel; val o = ordemDaMesa(t, s.size, rede.pecas.values.map { it.id to it.diz }) ?: return false
        when (o.o) { Mando.DESFAZ -> desfaz(); Mando.GUARDA -> guardar(s); Mando.FIXA -> if (!s.all(::fixada)) fixar(s); Mando.SOLTA -> if (s.all(::fixada)) fixar(s); Mando.JUNTA -> junta(s[1], s[0]); Mando.SEPARA -> s.forEach(::separa); Mando.PARA -> if (!est.paraEla()) avisa("Não estou respondendo nada agora.")
            Mando.LIMPA -> { val l = falas.filter { !it.andando }.map { it.peca }; if (l.isEmpty()) avisa("A mesa já está livre.") else { rede.marcar(l, "guardada", true); est.faz("Mesa limpa. Está tudo em Respostas") { rede.marcar(l, "guardada", false) } } }
            Mando.ESPERA -> if (pede.isEmpty()) avisa("Nada espera você.") else abreFolha++; Mando.TRAZ -> abrePeca = o.id; Mando.MAIOR, Mando.MENOR -> return false }
        return true }
    /** A tela abre a folha do que precisa dele, ou esta peça: quem pediu foi uma frase. */
    var abreFolha by mutableIntStateOf(0); var abrePeca by mutableStateOf<String?>(null)
    var aviso by mutableStateOf<Dizer?>(null); private set; private var relogio: Job? = null
    fun avisa(t: String, desfaz: Boolean = false) { val a = Dizer(t, desfaz); aviso = a; relogio?.cancel(); relogio = cs.mv.escopo.launch { delay(if (desfaz) 6000 else 3200); if (aviso === a) aviso = null } }
    fun semAviso() { aviso = null }
}
