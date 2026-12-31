package app.minhavida.dados

import androidx.compose.runtime.*
import androidx.core.content.edit
import app.minhavida.App
import app.minhavida.nucleo.*
import kotlinx.coroutines.*
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.util.UUID

/*
 * Conversa por voz com a Rami: um toque abre, e daí os dois falam sem apertar nada. As regras (quando ele terminou, em que frases ela fala) estão em
 * nucleo/ConversaPorVoz.kt; o que é do Android (reconhecedor local, voz, foco do som), em dados/VozAndroid.kt; a tela, em ui/telas/RamiVoz.kt.
 *
 * Um de cada vez: com a Rami falando o microfone fica fechado, para ela não se ouvir no viva-voz. Enquanto ela pensa, fica aberto por mais uns segundos: quem só
 * tinha parado para respirar continua a frase, e a continuação vai para a mesma resposta.
 * O que ele diz mora no rascunho da conversa enquanto não é enviado: cair a rede, tocar o telefone ou o app morrer não perde a fala.
 */

/** Quem transforma a fala em texto: o próprio aparelho ou o notebook dele. Nunca outra empresa. */
enum class QuemOuve(val id: String, val nome: String) { CELULAR("celular", "Celular"), NOTEBOOK("notebook", "Notebook") }
/** O português do reconhecedor que roda dentro do aparelho. */
enum class PortuguesLocal { VENDO, PRONTO, BAIXAR, BAIXANDO, NAO_TEM }
enum class Sinal { SUA_VEZ, MANDEI }

/** Uma vez de fala virando texto. Tudo na linha da tela. */
interface Ouvido {
    val dito: String
    val semRede: Boolean
    fun ouvir(som: ByteArray)
    /** Ele parou, talvez só para respirar: o que falta pode virar texto já. */
    fun respirou()
    /** Não vem mais som: quero o texto certo. Se ele voltar a falar, voltar(). */
    fun terminar(pronto: () -> Unit)
    fun voltar()
    fun soltar()
}
/** A voz da Rami. Cada frase tem um número, e as funções dizem quando a dele começou e acabou (ou falhou: também acabou). */
interface Boca {
    /** null = pronta; senão, por que não fala. */
    fun preparar(pronta: (String?) -> Unit)
    fun falar(n: Int, texto: String)
    fun calar()
    fun fechar()
}
interface AparelhoDeVoz {
    /** Toma o som do aparelho. perdeu = ligação, outro app ou fone tirado; vem com o motivo pronto para a tela. */
    fun entrar(perdeu: (String) -> Unit): String?
    fun sair()
    fun microfone(): Escuta
    fun sinal(s: Sinal)
    /** A voz do próprio aparelho. */
    fun boca(comecou: (Int) -> Unit, acabou: (Int) -> Unit): Boca
    /** Por onde sai a voz da Rami, que o notebook gera (dados/VozDaRami.kt). null = aqui só fala a do aparelho. */
    fun saida(): SaidaDeSom? = null
    fun verPortugues(e: (PortuguesLocal) -> Unit)
    fun baixarPortugues(e: (PortuguesLocal) -> Unit)
    /** O reconhecedor de dentro do aparelho. */
    fun ouvido(mudou: () -> Unit, falhou: (String) -> Unit): Ouvido
    /** Só na versão de teste: anota o momento de cada coisa, para medir a demora. */
    fun marcar(o: String) {}
}
/** Os testes trocam por um aparelho de mentira. */
var novoAparelhoDeVoz: (App) -> AparelhoDeVoz = ::AparelhoDeVozDoSistema

/** O notebook escuta, pelo mesmo caminho do ditado. Pedidos de 1 s: metade do processador, e aqui o texto não precisa aparecer palavra a palavra. */
private class OuvidoDoNotebook(cs: Conversas, private val mudou: () -> Unit, private val falhou: (String) -> Unit) : Ouvido {
    private val fio = FioDoDitado(cs, FilaDitado.HZ); private var pronto: (() -> Unit)? = null
    override val dito get() = fio.fila.dito
    override val semRede get() = fio.semRede
    private fun levar() = fio.levar(mudou, falhou) { mudou(); pronto?.let { pronto = null; it() } }
    override fun ouvir(som: ByteArray) { fio.fila.por(som, som.size); levar() }
    override fun respirou() { fio.fila.empurrar(); levar() }
    override fun terminar(pronto: () -> Unit) { this.pronto = pronto; fio.fila.parou(); levar() }
    override fun voltar() { pronto = null; fio.fila.voltou() }
    override fun soltar() { pronto = null; fio.soltar() }
}

class ConversaPorVoz(private val cs: Conversas, conversa: ConversaAberta) {
    enum class Fase { OUVINDO, PENSANDO, FALANDO, PAUSADA, SEM_REDE, ERRO }
    var c by mutableStateOf(conversa); private set
    internal var agora by mutableStateOf(Fase.PAUSADA)
    internal var semRede by mutableStateOf(false)
    private var ouvido by mutableStateOf<Ouvido?>(null)
    /** O que a tela mostra. */
    val fase: Fase get() = if (agora == Fase.OUVINDO && ouvido?.semRede == true || agora == Fase.PENSANDO && (semRede || ouvido?.semRede == true || c.execucao?.reconectando == true)) Fase.SEM_REDE else agora
    /** Sem rede, mas ainda ouvindo: ele pode continuar falando. */
    val ouvindo get() = agora == Fase.OUVINDO
    /** Volume da voz dele, para as barras. */
    var volume by mutableStateOf(List(Gravador.BARRAS) { 0f }); internal set
    /** De 0 (fala) a 1 (terminou): quanto da espera pelo fim da vez já passou. */
    var espera by mutableFloatStateOf(0f); internal set
    /** A frase que ela diz agora. */
    var fala by mutableStateOf(""); internal set
    /** Por que pausou ou parou. */
    var motivo by mutableStateOf(""); internal set
    var falhouResposta by mutableStateOf(false); private set
    /** Já disse algo nesta vez. */
    val disseAlgo get() = c.texto.isNotBlank()
    var quem by mutableStateOf(QuemOuve.entries.find { it.id == cs.mv.prefs.getString("voz.quem", null) } ?: QuemOuve.CELULAR); private set
    var portugues by mutableStateOf(PortuguesLocal.VENDO); internal set
    /** O celular tentou e não conseguiu: o notebook assumiu até ele escolher de novo. */
    var celularFalhou by mutableStateOf(""); private set
    /** Quem ouve de verdade agora. */
    val usando get() = if (quem == QuemOuve.CELULAR && portugues == PortuguesLocal.PRONTO && celularFalhou.isEmpty()) QuemOuve.CELULAR else QuemOuve.NOTEBOOK
    /** A tela põe aqui o que fazer quando a conversa nova ganha endereço. */
    var aoCriar: (String) -> Unit = {}
    /** Aberta na Mesa: o que ele apontou e fez com a mão, para "isso" valer também falando. */
    internal var junto: (() -> kotlinx.serialization.json.JsonObject?)? = null

    private val escopo get() = cs.mv.escopo; private val aparelho = novoAparelhoDeVoz(cs.app)
    private val detector = DetectorDeVoz(); private val fim = FimDaVez()
    private var mic: Escuta? = null; private var vez = 0; private var abrindo: Job? = null; private var relogio: Job? = null
    private var aberta = false; private var saiu = false
    private var guardado = "" // o rascunho que já existia: volta quando a conversa por voz acaba
    // a vez dele
    private var base = ""; private var som = ByteArrayOutputStream(); private var terminando = false; private var pronto = false; private var fechou = false; private var respirou = false; private var local = false; private var segunda = false; private var falhas = 0; private var mandando = false; private var ignorando = false; private var continuando = false; private var falouPor = 0L
    private var pular = 0; private var depois = 0; private val resto = ByteArrayOutputStream() // o microfone enquanto ela pensa
    // a vez dela
    private class Leitura { val frases = FrasesDaResposta(); var muda = false; val pedidos = HashSet<String>() }
    private class Frase(val n: Int, val texto: String)
    private val leituras = HashMap<String, Leitura>(); private val porFalar = ArrayDeque<String>(); private val naBoca = ArrayDeque<Frase>(); private var nFrase = 0; private var prazo = 0L
    private var religou = false
    private val boca = novaBoca({ n -> religou = false; naBoca.find { it.n == n }?.let { fala = it.texto; aparelho.marcar("voz"); prazo = tempo() + it.texto.length * 150 + 10_000 } }, ::acabouFrase)
    private var pensaDesde = 0L; private var avisos = 0; private var palavraAte = 0L; private var ouveDesde = 0L; private val pedidosDosAgentes = HashSet<String>(); private var erroDaResposta = ""

    private fun tempo() = System.nanoTime() / 1_000_000
    private fun novaBoca(comecou: (Int) -> Unit, acabou: (Int) -> Unit): Boca { val s = aparelho.saida() ?: return aparelho.boca(comecou, acabou); var dela: VozDaRami? = null; return VozDaRami(cs, s, aparelho.boca(comecou) { n -> dela?.reservaAcabou(n) }, comecou, acabou, aparelho::marcar).also { dela = it } }

    /* ---------- entrar, pausar, sair ---------- */
    /** Quem chama já tem a permissão do microfone. */
    internal fun abrir() {
        guardado = c.texto; if (guardado.isNotBlank()) cs.mv.prefs.edit { putString("voz.antes.${c.guarda}", guardado) }; c.escrever("")
        // o que já estava sendo escrito antes de ele entrar aparece na tela; em voz alta, só o que vier daqui em diante
        c.execucao?.let { leituras.getOrPut(it.id) { Leitura() }.frases.pular(textoDe(it)) }
        verPortugues()
        aquecer(); relogio = escopo.launch { while (true) { delay(PASSO); passo() } }
        continuar()
    }
    private fun ligarVoz() = boca.preparar { e -> if (e != null && !saiu) falhar(e) } // já ligada, não faz nada
    /** Volta de uma pausa ou de um erro, no ponto em que parou. */
    fun continuar() {
        if (saiu || aberta && agora != Fase.PAUSADA && agora != Fase.ERRO) return
        aparelho.entrar { m -> escopo.launch { pausar(m) } }?.let { falhar(it); return }
        aberta = true; motivo = ""; falhouResposta = false; ligarVoz()
        when {
            fechou && ouvido != null && !pronto -> { pensar(); adiantarFim() } // a fala dele ainda estava virando texto
            c.saindo != null && !disseAlgo -> { fechou = true; pensar(); semRede = !c.enviando; if (c.saindo?.parada == true) cs.mandarDeNovo(c) } // a pausa pegou o envio no meio: ele termina sozinho e avisa (saiu)
            fechou && disseAlgo -> { pensar(); mandar() }
            porFalar.isNotEmpty() -> falarProxima()
            (c.execucao != null || c.fila.isNotEmpty()) && !disseAlgo -> pensar()
            else -> ouvir()
        }
    }
    fun pausar(porque: String = "") {
        if (saiu || agora == Fase.PAUSADA || agora == Fase.ERRO) return
        fecharMic(); if (agora == Fase.OUVINDO) adiantarFim() // o que ele disse termina de virar texto e espera na tela
        aparelho.marcar("pausou: $porque"); guardarFala(); agora = Fase.PAUSADA; motivo = porque; espera = 0f; aparelho.sair()
    }
    /** Fecha tudo. O que ele disse e não foi enviado fica na caixa de escrever. */
    fun sair() {
        if (saiu) return
        val o = ouvido; val falta = o != null && !pronto && som.size() > 0
        pausar(); saiu = true; relogio?.cancel(); boca.fechar(); aparelho.sair(); if (cs.porVoz === this) cs.porVoz = null
        devolverRascunho()
        if (!falta) largar() // senão, a última palavra ainda chega: escrever() a põe na caixa
    }
    /** Outra conversa por voz começou: esta não mexe mais no texto. */
    internal fun largar() { ouvido?.soltar(); ouvido = null }
    private fun devolverRascunho() { val t = juntar(guardado, c.texto); if (t != c.texto) c.escrever(t); base = juntar(guardado, base); cs.mv.prefs.edit { remove("voz.antes.${c.guarda}") } }
    private fun falhar(m: String) { fecharMic(); guardarFala(); agora = Fase.ERRO; motivo = m; espera = 0f; aparelho.sair() }
    /** A conversa que era nova passou a existir no servidor. */
    internal fun passarPara(nova: ConversaAberta) { cs.mv.prefs.edit { remove("voz.antes.${c.guarda}"); if (guardado.isNotBlank()) putString("voz.antes.${nova.guarda}", guardado) }; c = nova }

    /* ---------- a vez dele ---------- */
    fun escolher(q: QuemOuve) {
        if (q == quem && celularFalhou.isEmpty()) return
        quem = q; celularFalhou = ""; falhas = 0; cs.mv.prefs.edit { putString("voz.quem", q.id) }
        if (q == QuemOuve.CELULAR && portugues != PortuguesLocal.PRONTO) verPortugues()
        aquecer()
        if (agora == Fase.OUVINDO && ouvido == null) detector.comSilencio = usando == QuemOuve.CELULAR // a vez que já começou termina com quem começou
    }
    private fun verPortugues() = aparelho.verPortugues { portugues = it; aparelho.marcar("português: $it"); aquecer() }
    private var quente = 0L
    /** O notebook solta o modelo de voz depois de 5 minutos parado, e carregar leva segundos: um pedido vazio o acorda antes de ele falar. Com o celular ouvindo, fica quieto. */
    private fun aquecer() {
        if (saiu || usando != QuemOuve.NOTEBOOK || portugues == PortuguesLocal.VENDO && quem == QuemOuve.CELULAR || quente > 0 && tempo() - quente < 200_000) return
        quente = tempo(); escopo.launch { runCatching { cs.mv.http.mandar("DELETE", "/api/ditado/" + UUID.randomUUID(), ByteArray(0).toRequestBody()) } }
    }
    fun baixarPortugues() { aparelho.baixarPortugues { portugues = it; if (it == PortuguesLocal.PRONTO) celularFalhou = "" } }

    private fun ouvir(quieto: Boolean = false) {
        if (saiu) return
        agora = Fase.OUVINDO; fala = ""; fechou = false; ouveDesde = tempo()
        val o = ouvido
        if (o != null && !pronto) { if (terminando) o.voltar(); terminando = false; respirou = false; espera = 0f; detector.recomecar(); fim.comecou(tempo(), c.texto) } else comecarVez(c.texto) // a mesma vez, depois de uma pausa
        if (mic != null || abrindo?.isActive == true) return
        abrindo = escopo.launch {
            // o som dela ainda sai da caixa por um instante depois de a frase acabar, e o sinal também não pode ser ouvido
            if (!quieto) { delay(150); aparelho.sinal(Sinal.SUA_VEZ); delay(200) }
            val n = ++vez; val m = aparelho.microfone()
            m.abrir({ b, q -> val x = b.copyOf(q); escopo.launch { if (n == vez) chegou(x) } }, { escopo.launch { if (n == vez) pausar("Outro app pegou o microfone.") } })?.let { falhar(it); return@launch }
            mic = m; aparelho.marcar("ouvindo")
        }
    }
    private fun comecarVez(ja: String, continua: Boolean = false) {
        ouvido?.soltar(); ouvido = null; base = ja; som = ByteArrayOutputStream(); terminando = false; pronto = false; respirou = false; segunda = false; espera = 0f
        ignorando = false; continuando = continua; if (!continua) detector.recomecar(); detector.comSilencio = usando == QuemOuve.CELULAR; fim.comecou(tempo(), ja)
    }
    private fun fecharMic() { abrindo?.cancel(); vez++; mic?.fechar {}; mic = null; volume = List(Gravador.BARRAS) { 0f } }

    private fun chegou(b: ByteArray) {
        if (agora == Fase.PENSANDO) return continuou(b)
        val util = detector.ouvir(b); if (ignorando) { if (!detector.falando && (!detector.falou || detector.mudoHa > 500)) comecarVez(""); return }
        if (util.isEmpty()) return
        if (terminando || fechou) { if (!detector.falando) return; ouvido?.voltar(); terminando = false; pronto = false } // respirou e continuou
        if (detector.falando) respirou = false
        if (som.size() < MAX_SOM) som.write(util)
        val o = ouvido ?: novoOuvido(usando == QuemOuve.CELULAR).also { ouvido = it; aparelho.marcar("começou a falar, ouve o ${usando.id}") }
        o.ouvir(util)
    }
    private fun novoOuvido(noCelular: Boolean): Ouvido {
        local = noCelular; lateinit var o: Ouvido; val mudou = { if (ouvido === o) escrever() }
        o = if (noCelular) aparelho.ouvido(mudou) { m -> if (ouvido === o) celularNaoOuviu(m) } else OuvidoDoNotebook(cs, mudou) { m -> if (ouvido === o) { terminando = false; falhar(m) } } // o som continua na fila: continuar() tenta de novo
        return o
    }
    private fun escrever() { val t = base + emendar(base, ouvido?.dito.orEmpty()); fim.disse(t, tempo()); if (t != c.texto) { if (c.texto.isBlank()) aparelho.marcar("primeiras palavras"); c.escrever(t) } }

    /** O celular falhou no meio, ou não entendeu nada: o mesmo som vai para o notebook, e nada do que ele disse se perde. */
    private fun celularNaoOuviu(m: String) {
        aparelho.marcar("o celular não ouviu, vai ao notebook: $m"); ouvido?.soltar(); if (m.isNotEmpty() && ++falhas >= 2) celularFalhou = m // uma falha só não tira o celular: a próxima vez tenta de novo
        val o = novoOuvido(false); ouvido = o; detector.comSilencio = false; pronto = false; val estava = terminando; terminando = false
        o.ouvir(som.toByteArray()); if (estava || fechou) adiantarFim()
    }
    private fun adiantarFim() {
        if (terminando) return
        val o = ouvido; if (o == null) { pronto = true; return }
        terminando = true; o.terminar { if (ouvido === o) { escrever(); pronto = true; aparelho.marcar("texto pronto"); if (fechou && agora == Fase.PENSANDO) mandar() } }
    }
    /** Ele terminou, ou tocou em Mandar. */
    fun mandarJa() { if (agora == Fase.OUVINDO && !mandando && (disseAlgo || detector.falou)) { mandando = true; escopo.launch { delay(if (detector.falando) 350 else 0); mandando = false; if (agora == Fase.OUVINDO) fecharVez() } } } // a última sílaba ainda está no caminho
    private fun fecharVez() {
        aparelho.marcar("fim da vez, ${detector.mudoHa} ms depois da última palavra")
        falouPor = detector.comVoz
        // calou: escuto mais um pouco. Tocou em Mandar no meio da fala, ou é barulho: fecho já
        if (detector.falando) fecharMic() else { volume = List(Gravador.BARRAS) { 0f }; detector.recomecar(); resto.reset(); pular = 300 * 32; depois = 0 }
        aparelho.sinal(Sinal.MANDEI); fechou = true; pensar(); adiantarFim(); if (pronto) mandar()
    }
    /** Som que chega com ela pensando. Meio segundo de voz: ele não tinha terminado, e o que vem é da mesma conversa. */
    private fun continuou(b: ByteArray) {
        if (pular > 0) { pular -= b.size; return } // o próprio sinal de enviado
        depois += b.size; resto.write(detector.ouvir(b))
        if (detector.comVoz < 500) { if (depois > CONTINUA && !detector.falando) fecharMic(); return }
        if (c.enviando || semRede) return // decide quando souber se a primeira parte chegou
        aparelho.marcar("continuou a falar"); agora = Fase.OUVINDO; ouveDesde = tempo()
        if (fechou && ouvido != null && !pronto) { ouvido?.voltar(); terminando = false; respirou = false; fim.comecou(tempo(), c.texto) } else comecarVez(c.texto, true) // ainda não tinha ido: é a mesma fala
        fechou = false; val x = resto.toByteArray(); resto.reset(); som.write(x); (ouvido ?: novoOuvido(usando == QuemOuve.CELULAR).also { ouvido = it }).ouvir(x)
    }
    /** Esquece o que ele disse agora e continua ouvindo. */
    fun cancelar() { if (agora == Fase.OUVINDO || agora == Fase.PAUSADA || agora == Fase.ERRO) { val fala = agora == Fase.OUVINDO && detector.falando; c.escrever(""); fechou = false; comecarVez(""); ignorando = fala } } // o resto da frase que ele apagou também não conta

    private fun mandar() {
        if (c.enviando) return
        if (c.saindo != null) { semRede = true; return } // a fala de antes ainda não chegou: esta vai logo depois dela
        if (c.texto.none { it.isLetterOrDigit() }) {
            // houve voz e o celular não achou palavra: o notebook ouve o mesmo som antes de eu desistir
            if (local && !segunda && falouPor > 700) { segunda = true; celularNaoOuviu(""); return }
            // era só uma tosse: a resposta segue
            c.escrever(""); if (porFalar.isNotEmpty()) falarProxima() else if (continuando && c.execucao != null) { fecharMic(); fechou = false; pensar() } else ouvir(quieto = true); return
        }
        if (continuando) { porFalar.clear(); c.execucao?.let { leituras.getOrPut(it.id) { Leitura() }.muda = true } } // a resposta à metade da frase fica só por escrito
        if (segunda) { if (++falhas >= 2 && celularFalhou.isEmpty()) celularFalhou = "O celular não entendeu duas vezes." } else if (local) falhas = 0
        ouvido?.soltar(); ouvido = null; fechou = true; enviar()
    }
    private fun enviar() {
        val texto = c.texto; avisos = 0; aparelho.marcar("enviado")
        cs.enviar(c, voz = true, mesa = junto?.invoke(), aoCriar = { aoCriar(it) }, depois = { nova, erro -> if (!saiu) enviou(nova, texto, erro) })
    }
    private fun enviou(nova: ConversaAberta, texto: String, erro: Exception?) {
        if (erro == null) {
            semRede = false; pensaDesde = tempo()
            if (fechou && c.texto.isNotBlank() && agora == Fase.PENSANDO) return mandar() // ele disse outra coisa enquanto a de antes não ia
            if (agora != Fase.OUVINDO) fechou = false
            // foi como orientação para a resposta que ele tinha calado: o que vier agora já é para ele
            if (nova.fila.isEmpty()) nova.execucao?.let { r -> leituras[r.id]?.let { l -> if (l.muda) { l.muda = false; l.frases.pular(textoDe(r)) } } }
            return
        }
        val x = nova.saindo // guardada no aparelho: ela segue tentando sozinha, e saiu() conta o fim
        if (x != null) { nova.recado = null; if (agora == Fase.OUVINDO) return; if (x.parada) falhar(x.motivo.ifEmpty { "Não consegui enviar o que você disse." }) else semRede = true; return }
        if (agora == Fase.OUVINDO) { base = if (base.isBlank()) texto else "$texto $base"; escrever(); nova.recado = null; return } // ele já voltou a falar: vai tudo junto na próxima
        if (nova.texto.isBlank()) nova.escrever(texto)
        nova.recado = null; falhar(erro.message ?: "Não consegui enviar o que você disse.")
    }
    /** A mensagem que tinha ficado no aparelho chegou, voltou para a caixa ou parou de tentar. */
    internal fun saiu(de: ConversaAberta, para: ConversaAberta, x: Envio, erro: Exception?) { if (saiu || c !== de && c !== para) return; if (para !== c) { passarPara(para); aoCriar(para.id) }; enviou(para, x.texto, erro) }

    /* ---------- a vez dela ---------- */
    private fun pensar() { agora = Fase.PENSANDO; fala = ""; espera = 0f; pensaDesde = tempo() }
    private fun textoDe(run: Execucao) = textoDosBlocos(run.blocos) + if (run.blocos.lastOrNull() is BlocoConversa.Texto) "" else "\n" // usou uma ferramenta: o que ela disse antes está inteiro

    /** Conversas avisa a cada pedaço da resposta, venha de onde vier: desta fala, da fila ou da notícia de um agente. */
    internal fun mudou(x: ConversaAberta, run: Execucao) {
        if (x !== c || saiu) return
        val l = leituras.getOrPut(run.id) { Leitura() }
        val novas = l.frases.chegou(textoDe(run)); if (novas.isNotEmpty() && !l.muda) { avisos = maxOf(avisos, 1); dizer(novas) }
        if (!run.yolo) for (b in run.blocos) if (b is BlocoConversa.Aprovar && b.estado == BlocoConversa.PENDENTE && l.pedidos.add(b.id)) dizer(listOf("Preciso do seu OK. O pedido está na tela."))
    }
    /** texto = a resposta inteira; null = foi interrompida, e o pedaço que faltava não vem. */
    internal fun acabou(x: ConversaAberta, run: Execucao, texto: String?, erro: String) {
        if (x !== c || saiu) return
        val l = leituras.getOrPut(run.id) { Leitura() }; val novas = texto?.let { l.frases.chegou(it, true) }.orEmpty(); aparelho.marcar("resposta inteira")
        if (erro.isNotEmpty()) erroDaResposta = erro
        if (!l.muda) dizer(novas + if (erro.isEmpty()) emptyList() else listOf("A resposta falhou."))
        if (leituras.size > 20) leituras.keys.retainAll(setOf(run.id))
        if (agora == Fase.PENSANDO && !fechou && porFalar.isEmpty() && naBoca.isEmpty()) semMaisNada()
    }
    private fun dizer(l: List<String>) {
        if (l.isEmpty()) return
        porFalar += l
        when (agora) { Fase.FALANDO -> falarProxima(); Fase.PENSANDO -> if (!fechou) falarProxima(); Fase.OUVINDO -> tomarPalavra(); else -> Unit }
    }
    /** Ela tem o que dizer com o microfone aberto (um agente terminou): espera ele estar calado e não corta quem pediu a palavra. */
    private fun tomarPalavra() { if (porFalar.isNotEmpty() && agora == Fase.OUVINDO && !detector.falou && !disseAlgo && tempo() > palavraAte) { fecharMic(); falarProxima() } }
    private fun falarProxima() {
        if (saiu) return
        if (porFalar.isEmpty() && naBoca.isEmpty()) return semMaisNada()
        if (agora != Fase.FALANDO) { fecharMic(); aquecer(); agora = Fase.FALANDO; espera = 0f; prazo = tempo() + 12_000 }
        // as frases prontas vão todas: a voz do aparelho emenda uma na outra sem buraco
        while (porFalar.isNotEmpty()) { val f = Frase(++nFrase, porFalar.removeFirst()); naBoca += f; if (fala.isEmpty()) { fala = f.texto; aparelho.marcar("primeira frase") }; boca.falar(f.n, f.texto) }
    }
    private fun acabouFrase(n: Int) { if (naBoca.removeAll { it.n <= n } && agora == Fase.FALANDO && naBoca.isEmpty()) falarProxima() }
    /** Disse tudo o que havia: continua esperando se a resposta ainda vem; senão, é a vez dele. */
    private fun semMaisNada() {
        fala = ""; if (erroDaResposta.isNotEmpty()) { val e = erroDaResposta; erroDaResposta = ""; falhouResposta = true; return falhar(e) }
        val r = c.execucao; if (r != null && leituras[r.id]?.muda != true || c.fila.isNotEmpty() || c.enviando) pensar() else ouvir()
    }
    private fun guardarFala() { boca.calar(); porFalar.addAll(0, naBoca.map { it.texto }); naBoca.clear(); fala = "" }
    /** O toque na tela: cala a Rami, ou pede a palavra enquanto ela pensa. A resposta continua chegando por escrito. */
    fun calar() {
        if (agora != Fase.FALANDO && agora != Fase.PENSANDO || fechou && semRede) return
        if (agora == Fase.FALANDO) { boca.calar(); naBoca.clear(); porFalar.clear(); erroDaResposta = ""; c.execucao?.let { leituras[it.id]?.muda = true } }
        aparelho.marcar("calou"); palavraAte = tempo() + 8000; ouvir()
    }
    /** Depois de uma resposta que falhou: manda a mesma pergunta de novo. */
    fun repetir() {
        val t = c.turnos.lastOrNull { it.dono }?.texto ?: return continuar()
        aparelho.entrar { m -> escopo.launch { pausar(m) } }?.let { falhar(it); return }
        falhouResposta = false; motivo = ""; pensar(); cs.enviar(c, repetir = t, voz = true, depois = { d, e -> if (e != null && !saiu && d.saindo?.parada == false) semRede = true else if (e != null && !saiu) { falhouResposta = true; falhar(e.message ?: "Não consegui mandar de novo.") } })
    }

    /* ---------- o relógio ---------- */
    private fun passo() {
        val t = tempo()
        when (agora) {
            Fase.OUVINDO -> {
                volume = volume.drop(1) + if (mic == null) 0f else detector.volume
                if (mic == null || ignorando) return
                if (fim.soBarulho(detector, t) && ouvido?.semRede != true) { detector.eraRuido(); comecarVez(c.texto); return }
                val e = fim.espera(detector, t); espera = e
                if (e > 0 && !respirou) { respirou = true; ouvido?.respirou() }
                if (e >= .6f) adiantarFim()
                if (e >= 1f) fecharVez() else { tomarPalavra(); if (!detector.falou && !disseAlgo && t - ouveDesde > OCIOSA) pausar("Fiquei dez minutos sem ouvir nada.") }
            }
            Fase.PENSANDO -> {
                if (fechou) return // o texto dele ainda está vindo, ou espera a rede
                if (porFalar.isNotEmpty()) return falarProxima()
                val r = c.execucao
                if (r == null && c.fila.isEmpty() && !c.enviando) { if (t - pensaDesde > 4000) semMaisNada(); return }
                if (r != null && !r.esperando && !r.reconectando && t - pensaDesde > esperaDoAviso(avisos)) { porFalar += fraseDeEspera(r.blocos, avisos++); falarProxima() }
            }
            // a voz do aparelho travou: ligo de novo e repito a frase; travou outra vez, a resposta fica por escrito e ele fica sabendo
            Fase.FALANDO -> if (t > prazo) { aparelho.marcar("a voz travou"); guardarFala(); if (religou) falhar("A voz do Android parou de responder. A resposta está escrita na conversa.") else { religou = true; boca.fechar(); ligarVoz(); falarProxima() } }
            else -> Unit
        }
        for (a in c.agentesPedindo()) if (pedidosDosAgentes.add(a.id + a["pedidos"])) dizer(listOf("Um agente precisa do seu OK. O pedido está na tela."))
    }
    private companion object { const val PASSO = 90L; const val CONTINUA = 8000 * 32; const val OCIOSA = 10 * 60_000L; const val MAX_SOM = 16_000 * 2 * 60 * 10 }
}
/** Dois rascunhos num só, sem perder nenhum. */
internal fun juntar(a: String, b: String) = if (a.isBlank()) b else if (b.isBlank()) a else a.trimEnd() + "\n\n" + b
