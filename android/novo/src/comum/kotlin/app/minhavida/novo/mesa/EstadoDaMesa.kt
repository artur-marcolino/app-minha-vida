package app.minhavida.novo.mesa

import androidx.compose.runtime.*
import app.minhavida.dados.*
import app.minhavida.novo.base.Casca
import app.minhavida.nucleo.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import java.util.WeakHashMap

/** Um passo que dá para desfazer: como estava antes dele. itens: tarefa ou compromisso que ele mudou dentro da peça. */
internal class Passo(val rot: String, val lugares: Arrumacao, val edicoes: Map<String, JsonObject?>, val guardadas: Map<String, Boolean>, val itens: List<Triple<String, String, JsonObject>> = emptyList(), val versaoDe: String? = null, /** o que mais desfazer, fora da arrumação */ val volta: (() -> Unit)? = null)
/** Uma linha da conversa que não veio do servidor: o que ele fez com a mão, ou uma frase que o app respondeu sozinho. */
internal class Ato(val em: Long, val texto: String, val dela: Boolean)

/**
 * O que a Mesa sabe e faz, sem desenho: vale no computador e no celular, e continua vivo quando ele vai a outra área.
 * Mover, juntar, esticar, fixar, guardar, editar e desfazer moram aqui e não chamam o Claude.
 */
@Stable internal class EstadoDaMesa(val cs: Conversas, val tela: String) {
    /** A Mesa do celular desde a 2.6 (MesaDeLer.kt): as respostas no centro, e em lugares só o que ele fixou. */
    val ler get() = tela == "leitura" || pc
    /** A Mesa do computador desde a 2.6 (MesaNoPc.kt): as mesmas regras de ler, com a composição e a mão dela. */
    val pc get() = tela == "bancada"; val leitura by lazy { LeituraDaMesa(this) }; val bancada by lazy { Bancada(this) }
    val cel get() = tela == "celular" || tela == "leitura"; val rede get() = cs.mesa; private val escopo: CoroutineScope get() = cs.mv.escopo
    var grade by mutableStateOf(GradeDaMesa(6, 10, cel, ::medida)); private set
    /** A arrumação à vista. */
    var lugares by mutableStateOf<Arrumacao>(emptyMap()); private set
    /** A última que ele viu na janela do tamanho dela: abrir um painel ao lado aperta a mesa, fechar devolve cada peça ao lugar. */
    private var casa: Triple<Int, Int, Arrumacao>? = null
    var sel by mutableStateOf<List<String>>(emptyList()); private set
    var ultima by mutableStateOf<String?>(null); private set
    var maisUma by mutableStateOf(false)
    val passado = mutableStateListOf<Passo>(); val futuro = mutableStateListOf<Passo>()
    val atos = mutableStateListOf<Ato>()
    /** O que ela diz agora por conta do app; nulo = vale a conversa. */
    var frase by mutableStateOf<String?>(null); private set
    /** Sobe quando ela percebe um gesto: a forma da voz acena, sem texto. */
    var acenos by mutableIntStateOf(0); private set
    private val gestos = ArrayList<String>()
    /** Peça na mão dele ou em edição não recebe conteúdo novo: fica esta até ele querer a outra. */
    private val presas = mutableStateMapOf<String, PecaDaMesa>()
    var editando by mutableStateOf<String?>(null); private set
    var pronta by mutableStateOf(false); private set
    /** De onde a fala saiu, para a peça que ela traz nascer dali. Lido por quem desenha. */
    var nasceDaFala by mutableStateOf<Set<String>>(emptySet())
    var recado: ((String) -> Unit)? = null; var abrirConversa: ((String) -> Unit)? = null

    /* ---------- ler ---------- */
    fun peca(id: String): PecaDaMesa? = presas[id] ?: rede.pecas[id]
    fun nome(id: String): String = if (ehGrupo(id)) lugares[id]?.de.orEmpty().joinToString(" e ") { nome(it) } else if (ehFala(id)) rede.falas.find { it.peca == id }?.titulo?.ifEmpty { null } ?: "Resposta" else peca(id)?.let { if (ler) it.diz else it.nome } ?: "Peça"
    private fun existe(l: LugarNaMesa) = l.de?.any { ehFala(it) || it in rede.pecas } ?: if (ehFala(l.id)) rede.falas.any { it.peca == l.id } else l.id in rede.pecas
    private fun medida(id: String, t: Tam) = medidaDaPeca(if (ehGrupo(id)) null else peca(id), t)
    fun naMesa(id: String) = lugares[id]?.on == true
    private val dentro get() = lugares.values.filter { it.on && it.de != null }.flatMap { it.de!! }.toSet()
    val visiveis: List<LugarNaMesa> get() = if (ler) lugares.values.filter { it.on && it.fix && existe(it) }.sortedBy { it.o } else lugares.values.filter { it.on && (it.de != null || rede.pecas[it.id]?.guardada == false) }.sortedBy { it.o }
    val esperam: List<PecaDaMesa> get() = rede.pecas.values.filter { it.espera && respondida(it) == null }.sortedBy { it.em }
    /** O que está na lista, por assunto, do mais recente ao mais antigo. O que ele não acha em assunto nenhum fica em "Soltas". */
    val lugaresDaLista: List<Pair<Assunto, List<PecaDaMesa>>> get() { val d = dentro
        return rede.pecas.values.filter { !(it.espera && respondida(it) == null) }.groupBy { it.dono ?: SOLTAS }.toList().sortedByDescending { (_, l) -> l.maxOf { it.em } }.map { (a, l) -> a to l.filter { it.id !in d && !naMesa(it.id) }.sortedByDescending { it.em } } }
    val trabalhando: List<PecaDaMesa> get() = rede.pecas.values.filter { it.fazendo && (it.tipo == "passo" || it.conteudo.txt("estado") == "rodando") }.sortedByDescending { it.em }
    /** Ele respondeu daqui e o servidor ainda não contou. */
    fun respondida(p: PecaDaMesa): Boolean? = p.conteudo["pedidos"].lista()?.firstOrNull()?.obj()?.id?.let { respostas[it] }
    private val respostas = mutableStateMapOf<String, Boolean>()

    /* ---------- a mesa em dia ---------- */
    private var medida = false; private var guardadaLa: List<LugarNaMesa>? = null
    fun mede(c: Int, r: Int) {
        if (medida && grade.C == c && grade.R == r) return; val era = grade; if (casa == null && pronta) casa = Triple(era.C, era.R, lugares); grade = GradeDaMesa(c, r, cel, ::medida); medida = true; if (!pronta) return chegou(null)
        val k = casa!!; lugares = if (k.first == c && k.second == r) k.third.also { casa = null } else grade.encaixa(k.third)
    }
    fun abre() { if (pronta) return; if (ler && rede.lugaresDaqui(tela) == null) (if (pc) rede.lugaresDaqui("largo")?.takeIf { l -> l.any { it.fix && it.on } } ?: rede.lugaresDaqui("pc") else rede.lugaresDaqui("celular"))?.filter { it.fix && it.on }?.let { l -> if (l.isNotEmpty()) lugares = l.associateBy { it.id } } // o que já estava fixado continua
        rede.lugaresDaqui(tela)?.let { l -> lugares = l.associateBy { it.id } } }
    /** Chegou coisa do servidor. deLa: a arrumação que ele guardou, na primeira vez deste aparelho. */
    fun chegou(deLa: List<LugarNaMesa>?) {
        if (deLa != null) guardadaLa = deLa; if (!rede.lida || !medida) return; guardadaLa?.let { if (lugares.isEmpty()) lugares = it.associateBy { l -> l.id } }; guardadaLa = null
        if (ler) { sel = sel.filter { ehGrupo(it) && it in lugares || ehFala(it) || it in rede.pecas }; pronta = true; vistas = rede.pecas.mapValues { it.value.refeita }; return }
        val ps = rede.pecas; var m = lugares.filterValues { it.de != null || it.id in ps }; val primeira = !pronta
        for (g in m.values.filter { it.de != null }) { val ficam = g.de!!.filter { it in ps }; if (ficam.size < g.de!!.size) m = if (ficam.size < 2) grade.separa(m + (g.id to g.copy(de = ficam)), g.id) else m + (g.id to g.copy(de = ficam)) }
        sel = sel.filter { ehGrupo(it) && it in m || it in ps }; presas.keys.filter { it !in ps }.forEach { presas.remove(it) }
        // guardada em outro aparelho sai daqui também; trazida de volta lá, volta aqui
        for (l in m.values.toList()) if (l.de == null) { val g = ps[l.id]!!.guardada; if (l.on && g) m = grade.tira(m, l.id) }
        if (primeira) { pronta = true; m = grade.encaixa(m) }
        val d = m.values.filter { it.de != null }.flatMap { it.de!! }.toSet(); val agora = System.currentTimeMillis()
        val novas = ps.values.filter { !it.guardada && it.id !in m && it.id !in d && (!it.espera || agora - it.em < 600_000) }.sortedBy { it.em }
        for (p in novas) m = grade.poe(m, p.id, if (m.values.none { it.on } && novas.size == 1) Tam.G else Tam.M, intocaveis()).let { n -> if (p.id in n) n else n + (p.id to LugarNaMesa(p.id, on = false)) }
        if (novas.isNotEmpty()) { m = grade.aperta(m, intocaveis() + novas.last().id); nasceDaFala = novas.map { it.id }.toSet() }
        if (m != lugares) { lugares = m; if (casa == null) rede.arrumar(tela, m.values.toList()) }
        for ((id, v) in vistas) { val p = ps[id] ?: continue; if (p.refeita > v) passo("nova versão de ${p.nome}", versaoDe = id) }; vistas = ps.mapValues { it.value.refeita }
    }
    private var vistas: Map<String, Int> = emptyMap()
    private fun intocaveis(): Set<String> = sel.toSet() + presas.keys + listOfNotNull(editando)

    /* ---------- fazer e desfazer ---------- */
    private fun passo(rot: String, itens: List<Triple<String, String, JsonObject>> = emptyList(), versaoDe: String? = null, antes: Arrumacao = lugares, volta: (() -> Unit)? = null) {
        passado += Passo(rot, antes, rede.pecas.mapValues { it.value.edicao }, rede.pecas.mapValues { it.value.guardada }, itens, versaoDe, volta); if (passado.size > 80) passado.removeAt(0); futuro.clear()
    }
    private fun poe(m: Arrumacao) { lugares = m; casa = null; rede.arrumar(tela, m.values.toList()) }
    fun desfaz(refaz: Boolean = false): Boolean {
        val de = if (refaz) futuro else passado; val para = if (refaz) passado else futuro; val h = de.removeLastOrNull() ?: return false
        val itens = h.itens.mapNotNull { (mod, id, _) -> item(mod, id)?.let { Triple(mod, id, it) } }
        para += Passo(h.rot, lugares, rede.pecas.mapValues { it.value.edicao }, rede.pecas.mapValues { it.value.guardada }, itens, h.versaoDe)
        for ((mod, id, era) in h.itens) cs.mv.editar(mod, id) { era }; h.volta?.invoke()
        if (h.versaoDe != null) escopo.launch { if (!rede.voltarVersao(h.versaoDe)) recado?.invoke("Sem conexão. A versão não mudou.") }
        else for (p in rede.pecas.values.toList()) { if (p.id in h.edicoes) rede.editar(p.id, h.edicoes[p.id]); h.guardadas[p.id]?.let { rede.guardar(p.id, it) } }
        if (ler) { poe(h.lugares); sel = emptyList(); return true }
        // o que chegou depois daquele passo não some por causa dele: procura um vão
        var m = h.lugares.filterKeys { ehGrupo(it) || it in rede.pecas }; val d = m.values.flatMap { it.de.orEmpty() }.toSet(); for (l in lugares.values) if (l.id !in m && l.id !in d && !ehGrupo(l.id)) m = if (l.on) grade.poe(m, l.id, l.t).let { n -> if (l.id in n) n else n + (l.id to l.copy(on = false)) } else m + (l.id to l)
        poe(m); sel = sel.filter { it in m }; frase = null; conta((if (refaz) "Refeito: " else "Desfeito: ") + h.rot); aceno(); return true
    }
    fun conta(t: String, dela: Boolean = false) { atos += Ato(System.currentTimeMillis(), t, dela); if (atos.size > 60) atos.removeAt(0) }
    /** O app responde sozinho, sem chamar ninguém. */
    fun diz(t: String) { if (ler) leitura.avisa(t) else frase = t; conta(t, true) }
    /** Na Mesa de ler: faz, deixa como desfazer e diz isso na caixa por 6 s. */
    internal fun faz(rot: String, lug: Arrumacao = lugares, volta: (() -> Unit)? = null) { passo(rot, volta = volta); if (lug != lugares) poe(lug); sel = emptyList(); leitura.avisa(rot, true) }
    fun aceno() { acenos++ }
    private fun gesto(t: String) { gestos += t; while (gestos.size > 4) gestos.removeAt(0) }

    /* ---------- apontar ---------- */
    fun aponta(id: String, soma: Boolean = maisUma) { sel = if (soma) (if (id in sel) sel - id else (sel + id).takeLast(4)) else if (sel == listOf(id)) emptyList() else listOf(id); if (sel.isNotEmpty()) ultima = id; maisUma = false }
    fun solta(id: String) { sel = sel - id }
    fun soltaTudo() { sel = emptyList(); maisUma = false }

    /* ---------- a mão dele ---------- */
    fun move(id: String, a: Arranjo) { val era = lugares; val n = grade.aplica(era, a).let { it + (id to it.getValue(id).copy(seu = true)) }; ultima = id; if (n == era) return; passo((if (era[id]?.on == true) "mover " else "trazer ") + nome(id)); foraDaLista(id); poe(n); for (i in a.fora) conta("${nome(i)} voltou para a lista, por falta de espaço"); aceno() }
    fun moveNaLista(id: String, ordem: List<String>) { val era = lugares; val n = grade.ordena(era, id, ordem); ultima = id; if (n.mapValues { it.value.o } == era.mapValues { it.value.o }) return; passo("mover ${nome(id)}"); poe(n); aceno() }
    fun move(id: String, dc: Int, dr: Int) { val l = lugares[id] ?: return; val n = grade.move(lugares, id, l.c + dc, l.r + dr); if (n == lugares || n[id]?.c == l.c && n[id]?.r == l.r) return; passo("mover ${nome(id)}"); poe(n) }
    fun tamanho(id: String, t: Tam) { val l = lugares[id] ?: return; if (l.t == t) return; val n = grade.cresce(lugares, id, t); if (n == lugares) return; passo("mudar o tamanho de ${nome(id)}"); poe(n); ultima = id; aceno() }
    fun tamanho(id: String, a: Arranjo) { passo("mudar o tamanho de ${nome(id)}"); poe(grade.aplica(lugares, a).let { it + (id to it.getValue(id).copy(seu = true)) }); ultima = id; aceno() }
    /** No celular o toque abre e fecha a peça; não é passo de desfazer. */
    fun abreAqui(id: String, t: Tam) { val l = lugares[id] ?: return; poe(lugares + (id to l.copy(t = t, seu = true))); ultima = id }
    fun fixa(id: String) { val l = lugares[id] ?: return; passo((if (l.fix) "soltar " else "fixar ") + nome(id)); poe(lugares + (id to l.copy(fix = !l.fix, seu = true))); ultima = id; aceno() }
    fun guarda(ids: List<String>) {
        val l = ids.filter { lugares[it]?.on == true }; if (l.isEmpty()) return; passo("guardar " + l.joinToString(" e ") { nome(it) }); for (i in l) gesto("guardou ${nome(i)}"); var m = lugares
        for (i in l) { val de = m[i]?.de; if (de != null) { m = grade.separa(m, i); for (x in de) { m = grade.tira(m, x); rede.guardar(x, true) } } else { m = grade.tira(m, i); rede.guardar(i, true) } }
        poe(m); sel = sel - l.toSet(); aceno()
    }
    private fun foraDaLista(id: String) { if (rede.pecas[id]?.guardada == true) rede.guardar(id, false) }
    fun traz(ids: List<String>, dele: Boolean = true) {
        val l = ids.filter { it in rede.pecas && !naMesa(it) }; if (l.isEmpty()) return; passo("trazer " + if (l.size == 1) nome(l[0]) else "${l.size} peças"); var m = lugares; for (i in l) { foraDaLista(i); m = grade.poe(m, i, Tam.M, intocaveis() + l); if (dele) m[i]?.let { m = m + (i to it.copy(seu = true)) } }; poe(m); ultima = l.last(); aceno()
    }
    /** Que nome dar à ação antes de ele soltar. */
    fun nomeDeJuntar(a: String, b: String): String { val n = folhas(a) + folhas(b); return if (n.size > GradeDaMesa.MAX_JUNTAS) "No máximo três" else if (n.size == 2 && n.all { peca(it)?.tipo == "numero" }) "Comparar" else if (n.all { imagem(it) }) "Lado a lado" else "Juntar" }
    fun combina(a: String, b: String) = nomeDeJuntar(a, b).let { it == "Comparar" || it == "Lado a lado" }
    private fun imagem(id: String) = peca(id)?.conteudo?.txt("tipo").orEmpty().startsWith("image/")
    fun folhas(id: String): List<String> = lugares[id]?.de ?: listOf(id)
    fun junta(a: String, b: String) {
        val n = grade.junta(if (a in lugares) lugares else lugares + (a to LugarNaMesa(a, on = false)), a, b, "jt_" + java.util.UUID.randomUUID().toString().take(8)); if (n == null) { diz("Cabem três peças juntas. Separe uma antes."); return }
        passo("juntar ${nome(b)} e ${nome(a)}"); foraDaLista(a); foraDaLista(b); val g = n.values.first { it.de != null && it.id !in lugares }; gesto("juntou ${g.de!!.joinToString(" e ") { nome(it) }}"); conta("Você juntou ${g.de!!.joinToString(" e ") { nome(it) }}"); poe(n); sel = listOf(g.id); ultima = g.id
        val t = g.de!!.mapNotNull(::peca); diz(if (t.size == 2 && t.all { it.tipo == "numero" }) fraseDaComparacao(compararTabelas(TabelaViva(t[0]), TabelaViva(t[1]))) else if (g.de!!.all(::imagem)) "Lado a lado." else "Juntei. Fale delas como uma coisa só.")
    }
    fun separa(id: String) { if (lugares[id]?.de == null) return; passo("separar"); gesto("separou ${nome(id)}"); poe(grade.separa(lugares, id)); sel = sel - id; aceno() }
    fun limpa() { val l = visiveis.filter { !it.fix }.map { it.id }; if (l.isEmpty()) return diz("A mesa já está livre."); val fix = visiveis.any { it.fix }; guarda(l); diz(if (fix) "Limpei. O que você fixou ficou." else "Limpei. Está tudo na lista.") }

    /* ---------- editar no lugar ---------- */
    fun comecaEdicao(id: String) { peca(id)?.let { presas[id] = it }; editando = id }
    fun acabaEdicao(id: String) { if (editando == id) editando = null; val p = presas[id] ?: return; if (rede.pecas[id]?.refeita == p.refeita) presas.remove(id) }
    fun seguraNaMao(id: String, sim: Boolean) { if (sim) { if (id !in presas) peca(id)?.let { presas[id] = it } } else if (editando != id) acabaEdicao(id) }
    /** Há versão nova esperando ele querer ver. */
    fun temNova(id: String): Boolean = presas[id]?.let { p -> id != editando && (rede.pecas[id]?.refeita ?: 0) > p.refeita } == true || editando == id && (rede.pecas[id]?.refeita ?: 0) > (presas[id]?.refeita ?: 99)
    fun verNova(id: String) { editando = null; presas.remove(id) }
    fun edita(id: String, e: JsonObject?, rot: String = "editar ${nome(id)}") {
        val p = rede.pecas[id] ?: return; if (p.edicao == e) return; passo(rot); val antes = p.takeIf { it.tipo == "numero" }?.let(::TabelaViva); rede.editar(id, e); presas[id]?.let { presas[id] = it.copy(edicao = e) }; lugares[id]?.let { poe(lugares + (id to it.copy(seu = true))) }
        ultima = id; gesto("mudou ${nome(id)}"); conta("Você mudou ${nome(id)}"); val r = antes?.let { reacaoDaTabela(it, TabelaViva(rede.pecas.getValue(id))) }; if (r != null) diz(r) else aceno()
    }
    /** O item de verdade da peça de tarefa ou compromisso, nos dados deste aparelho. */
    fun item(mod: String, id: String): JsonObject? = cs.mv.sincronia.docs.value[mod]?.get("items").lista().orEmpty().firstNotNullOfOrNull { x -> x.obj()?.takeIf { it.id == id } }
    fun editaItem(peca: String, mod: String, id: String, rot: String, f: (JsonObject) -> JsonObject) { val era = item(mod, id) ?: return; val n = f(era); if (n == era) return; passo(rot, listOf(Triple(mod, id, era))); cs.mv.editar(mod, id) { f(it) }; lugares[peca]?.let { poe(lugares + (peca to it.copy(seu = true))) }; ultima = peca; conta("Você: $rot"); aceno() }

    /* ---------- decidir e parar ---------- */
    fun responde(p: PecaDaMesa, sim: Boolean) { val run = p.conteudo.txt("run"); val pedido = p.conteudo["pedidos"].lista()?.firstOrNull()?.obj() ?: return; respostas[pedido.id] = sim; val falhou = { t: String -> respostas.remove(pedido.id); recado?.invoke(t); Unit }
        val ag = p.conteudo.txt("agente"); if (ag.isNotEmpty()) cs.agentes.responder(ag, run, pedido.id, sim, falhou)
        else escopo.launch { val e = rede.responder(run, pedido.id, sim); if (e != null) falhou(e) else rede.jaMudou() } }
    fun para(p: PecaDaMesa) { val ag = p.conteudo.txt("agente"); if (ag.isNotEmpty()) { cs.agentes.parar(ag); conta("Você parou ${p.nome}") } else if (p.tipo == "passo") escopo.launch { if (!rede.pararMaos()) recado?.invoke("Não consegui parar. Tente de novo.") } }

    /* ---------- falar ---------- */
    /** A conversa da última fala: é a resposta dela que aparece. */
    var atual by mutableStateOf<ConversaAberta?>(null); private set
    var mandando by mutableStateOf<String?>(null); private set
    fun lembraAtual() { if (atual == null) rede.falas.lastOrNull()?.let { atual = cs.aberta(it.conversa.id) } }
    fun voltaPara(id: String) { atual = cs.aberta(id) }
    /** O que vai junto da fala. Nulo quando ele não apontou nem mexeu em nada: aí a mensagem é a de sempre, sem um token a mais. */
    private fun junto(): JsonObject? { val a = (if (ler) sel + leitura.falar else sel).flatMap(::folhas).distinct().take(4); if (a.isEmpty() && gestos.isEmpty()) return null; return objeto(*listOfNotNull(if (a.isEmpty()) null else "apontadas" to a, if (gestos.isEmpty()) null else "gestos" to gestos.toList()).toTypedArray()) }
    /** Com quem ele fala por voz: o assunto da peça apontada, o da última fala, ou um novo. O motor é o de sempre (ConversaPorVoz). */
    fun abreVoz(): ConversaAberta { cs.mesa.juntoDaVoz = { junto().also { gestos.clear() } }; val c = sel.flatMap(::folhas).map { peca(it)?.dono?.id }.distinct().singleOrNull()?.let { cs.aberta(it) } ?: atual ?: cs.aberta(""); if (c.id.isNotEmpty()) atual = c; frase = null; return c }
    /** Uma ordem para a mesa, resolvida aqui. Nulo: não é ordem, é fala para a Rami. */
    private fun obedece(t: String): Boolean {
        if (ler) return leitura.obedece(t)
        val o = ordemDaMesa(t, sel.size, rede.pecas.values.map { it.id to it.nome }) ?: return false; conta(t); val s = sel
        when (o.o) { Mando.DESFAZ -> { val r = passado.lastOrNull()?.rot; if (desfaz()) diz("Desfiz: $r.") else diz("Não há nada para desfazer.") }
            Mando.GUARDA -> { guarda(s); diz(if (s.size > 1) "Guardei." else "Guardei na lista.") }; Mando.LIMPA -> limpa(); Mando.FIXA -> { s.filter { lugares[it]?.fix == false }.forEach(::fixa); diz("Fixei. Ninguém tira daí.") }; Mando.SOLTA -> { s.filter { lugares[it]?.fix == true }.forEach(::fixa); diz("Soltei.") }
            Mando.MAIOR -> s.forEach { tamanho(it, lugares.getValue(it).t.maior()) }; Mando.MENOR -> s.forEach { tamanho(it, lugares.getValue(it).t.menor()) }
            Mando.ESPERA -> trazEspera(); Mando.JUNTA -> junta(s[1], s[0]); Mando.SEPARA -> s.forEach(::separa); Mando.PARA -> if (!paraEla()) diz("Não estou respondendo nada agora."); Mando.TRAZ -> { if (naMesa(o.id)) { sel = listOf(o.id); ultima = o.id } else traz(listOf(o.id)); diz("${nome(o.id)}, na sua frente.") } }
        return true
    }
    fun trazEspera() { val l = esperam; if (l.isEmpty()) return diz("Nada espera você."); traz(l.map { it.id }.filter { !naMesa(it) }); diz(if (l.size == 1) "Uma coisa só: ${l[0].nome}." else "${l.size} coisas: ${l.take(3).joinToString(", ") { it.nome }}.") }
    /** Para a resposta dela, se há uma. */
    fun paraEla(): Boolean { val c = atual ?: return false; if (c.execucao == null) return false; cs.parar(c); conta("Você parou a resposta"); return true }
    val respondendo get() = mandando != null || atual?.execucao != null
    /** O que ela faz enquanto a resposta não chega: a etapa de agora, em palavras. */
    fun fazendoAgora(): String { if (mandando != null) return "Levando para o assunto certo"; val c = atual?.takeIf { it.execucao != null } ?: return ""; return (c.viva?.blocos?.lastOrNull() as? BlocoConversa.Etapa)?.takeIf { it.fim == 0L }?.let { frase(it) } ?: if (dito().isEmpty()) "Pensando" else "" }
    /** A gaveta da caixa da Mesa: anexos e ditado moram nela até a fala sair. */
    val caixa: ConversaAberta get() = cs.aberta("", "mesa")
    /** A fala da Mesa que ainda não saiu do aparelho. */
    val presa: Envio? get() = cs.saindo.firstOrNull { !it.indo && (it.guarda == caixa.guarda || it.conversa.isNotEmpty() && it.conversa == atual?.id) }
    /** Falso: a caixa fica com o texto. */
    fun manda(texto: String, /** a conversa para onde ele disse que vai; vazia: assunto novo; nula: quem escolhe é a caixa única */ para: String? = null, aoErrar: (String) -> Unit): Boolean {
        val t = texto.trim(); val anexo = caixa.anexos.isNotEmpty(); if (t.isEmpty() && !anexo || mandando != null) return false; if (!anexo && obedece(t)) return true
        presa?.let { aoErrar(if (it.parada) "A mensagem de antes não foi enviada. Tente de novo ou tire." else "A mensagem de antes ainda está saindo."); return false }
        val j = junto(); val dono = sel.flatMap(::folhas).map { peca(it)?.dono?.id }.distinct().singleOrNull(); val porta = para == null && cs.porta.ligada && cs.una
        // com a caixa única desligada, a fala vai ao assunto da peça apontada, ou começa uma conversa, como sempre foi
        val c = if (para != null) (if (para.isEmpty()) caixa else cs.aberta(para).also { d -> if (anexo) { d.anexos += caixa.anexos; caixa.anexos = emptyList(); cs.anexador.guardar(d); cs.anexador.guardar(caixa) } }) else if (!porta && dono != null && !anexo) cs.aberta(dono) else caixa; val rascunho = if (c === caixa) "" else c.texto; c.escrever(t); mandando = t; frase = null; if (para != null && c !== caixa) caixa.escrever("") // saiu da caixa: o rascunho não volta depois. Se não for, aoErrar o devolve
        cs.enviar(c, pelaPorta = porta, mesa = j, aberta = atual?.id.orEmpty(), depois = { d, erro -> mandando = null
            if (d.saindo != null) { d.recado = null; if (rascunho.isNotEmpty() && c.texto.isEmpty()) c.escrever(rascunho) } // guardada: a linha da caixa diz, e ela sai sozinha
            else if (erro != null) { if (d.texto == t) d.escrever(if (d.id.isEmpty()) "" else rascunho); d.recado = null; aoErrar(erro.message ?: "Não consegui enviar.") } else { gestos.clear(); if (d.id.isNotEmpty()) { atual = d; if (c !== d) c.escrever(""); else if (rascunho.isNotEmpty() && d.texto.isEmpty() && rascunho != t) d.escrever(rascunho) }; rede.jaMudou() } }, aoCriar = { id -> atual = cs.aberta(id) })
        return true
    }
    /** Uma fala que o app escreve por ele ("Aprovado: ..."), sem passar pela caixa. */
    internal fun falaDireto(conversa: String, texto: String) { val d = cs.aberta(conversa); atual = d; leitura.enviada = Enviada(texto, System.currentTimeMillis()); cs.enviar(d, solto = texto, depois = { e, erro -> if (erro != null && e.saindo == null) { leitura.enviada = null; recado?.invoke(erro.message ?: "Não consegui enviar.") }; rede.jaMudou() }) }
    /** A resposta de agora como ela a escreveu, com tabela e lista. */
    fun resposta(): String = if (mandando != null) "" else atual?.let { c -> (c.viva ?: c.todos.lastOrNull()?.takeIf { !it.dono })?.let { respostaDosBlocos(it.blocos).ifEmpty { it.texto } } ?: rede.falas.lastOrNull { f -> f.conversa.id == c.id && !f.andando }?.takeIf { c.execucao == null }?.resposta }.orEmpty().let(::semMarcadores)
    /** Ela não cabe na letra grande: abre em letra de leitura, com rolagem, até ele recolher. */
    val comprida get() = !cabeNaFala(resposta(), if (cel) 110 else 180)
    private var recolhida by mutableStateOf(cs.mv.prefs.getString("mesa.recolhida.$tela", "")!!)
    private fun marcaDaResposta() = atual?.id.orEmpty() + ":" + resposta().take(80).hashCode()
    val lendo get() = frase == null && comprida && marcaDaResposta() != recolhida
    fun recolhe() { recolhida = marcaDaResposta(); cs.mv.prefs.edit().putString("mesa.recolhida.$tela", recolhida).apply() }
    fun leInteira() { frase = null; recolhida = ""; cs.mv.prefs.edit().remove("mesa.recolhida.$tela").apply() }
    /** O que ela diz agora, na letra grande. */
    fun dito(): String = frase ?: falaCurta(resposta()).ifEmpty { if (pronta && !respondendo && rede.falas.isEmpty() && visiveis.isNotEmpty()) "A mesa é sua também. Pegue, junte, mude um número." else "" }

    companion object { val SOLTAS = Assunto("", "Soltas"); private val DE = WeakHashMap<Conversas, HashMap<String, EstadoDaMesa>>(); fun de(cs: Conversas, tela: String) = DE.getOrPut(cs) { HashMap() }.getOrPut(tela) { EstadoDaMesa(cs, tela).also { it.abre() } }; /** Só nas provas: a próxima janela começa do zero. */ internal fun esquece() { DE.clear() } }
}
