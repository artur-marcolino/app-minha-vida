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
 * As etapas andam juntas (docs/nativo/VOZ-FLUIDA.md). O microfone fica aberto do começo ao fim. Numa pausa curta a fala já segue como rascunho (src/rascunho.js), e a resposta vem vindo enquanto
 * o fim não se confirma. Som dele com ela pensando ou falando vira dúvida: a voz dela abaixa, e nucleo/PorCima.kt decide se é barulho, eco, "aham", ordem de parar, continuação ou outra fala.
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
    /** Tudo o que ele disse até a última pausa já virou texto. */
    val emDia: Boolean
    /** Só o notebook, e só por cima da voz dela: reconheceu uma ordem curta de parar. */
    val ordem: Boolean get() = false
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
    /** De 0 a 1, já; vale para a fala inteira. A do aparelho não tem volume: na dúvida, ela segue igual. */
    fun volume(v: Float) {}
    /** Esta frase deve vir logo: pode ir gerando o som, sem tocar. */
    fun adiantar(texto: String) {}
}
interface AparelhoDeVoz {
    /** Toma o som do aparelho. perdeu = ligação, outro app ou fone tirado; vem com o motivo pronto para a tela. */
    fun entrar(perdeu: (String) -> Unit): String?
    fun sair()
    /** semEco: ele vai ouvir com ela falando, e o sistema tira a voz dela, se souber. */
    fun microfone(semEco: Boolean): Escuta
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

/** O notebook escuta, pelo mesmo caminho do ditado. Pedidos de 1 s: mais curtos, a pausa quase sempre achava um no meio e esperava por ele. Por cima da voz dela, de 0,25 s, porque ela só para quando houver palavra. */
private class OuvidoDoNotebook(cs: Conversas, cima: Boolean, /** com a resposta adiantada, pedidos de 0,35 s: o texto já está quase todo lido quando ele faz uma pausa */ depressa: Boolean, private val mudou: () -> Unit, private val falhou: (String) -> Unit) : Ouvido {
    private val fio = FioDoDitado(cs, if (cima) FilaDitado.HZ / 4 else if (depressa) FilaDitado.HZ * 35 / 100 else FilaDitado.HZ, cima); private var pronto: (() -> Unit)? = null
    override val dito get() = fio.fila.dito
    override val semRede get() = fio.semRede
    override val emDia get() = fio.fila.emDia
    override val ordem get() = fio.ordem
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
    /** Quem diz a frase de agora, com a Boca rápida ligada: sonnet, opus ou vazio. */
    val quemDiz: String get() = if (fala.isEmpty()) "" else if (fala in doSonnet) "sonnet" else (c.viva ?: c.turnos.lastOrNull { !it.dono })?.quem.orEmpty()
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
    private val detector = DetectorDeVoz(); private var retomadas = 0 /* vezes que ele continuou esta fala depois de um pedaço dela já ter ido */; private var contada = false; private val fim = FimDaVez(PAUSA) { pacienciaDaFala(it, retomadas) }
    private var mic: Escuta? = null; private var vez = 0; private var abrindo: Job? = null; private var relogio: Job? = null
    private var aberta = false; private var saiu = false
    private var guardado = "" // o rascunho que já existia: volta quando a conversa por voz acaba
    // a vez dele
    private var base = ""; private var som = ByteArrayOutputStream(); private var terminando = false; private var pronto = false; private var fechou = false; private var respirou = false; private var local = false; private var segunda = false; private var falhas = 0; private var mandando = false; private var ignorando = false; private var falouPor = 0L
    /** O que vai junto da próxima fala: até onde ele ouviu a resposta que interrompeu, e o que apontou na Mesa. */
    private var ouviu = ""; private var apontado: kotlinx.serialization.json.JsonObject? = null
    /** O que já estava pronto e ele não ouviu, porque falou outra coisa: vai com a próxima fala, e ela retoma em uma frase. Só com a Boca rápida ou a Resposta adiantada ligadas. */
    private var perdeu = ""; private val avisinhos = HashSet<String>() /* "vou olhar", "só um segundo": não são resposta */; private val doSonnet = HashSet<String>()
    /** Com a Boca rápida, ele falou com ela ocupada, e pode ser só um "tá fazendo?" ou um comentário: nada é desfeito até saber. */
    private class Aparte(val run: Execucao, /** o começo da fala, se for a mesma */ val antes: String, val continua: Boolean, val ouviu: String, /** ela já dizia a resposta */ val dizia: Boolean, /** os envios e as retomadas que esta fala já teve */ val rascunhos: Int, val retomadas: Int)
    private var aparte: Aparte? = null; private var aviso: Execucao? = null /* o "vou olhar" que espera ele se calar */
    private var rasc: Conversas.Rascunho? = null; private var rascLido = true /* o rascunho saiu com todo o som já lido */; private var vozNoRascunho = 0L; private var mandouParar = false; private var rascunhos = 0; private var largado = ""
    // som dele com ela pensando ou falando
    private class PorCima(val ouvido: Ouvido, /** ele abriu a boca antes dela, ou quase junto: não deu tempo de reagir ao que ela disse, então continua a fala dele */ val junto: Boolean) { val som = ByteArrayOutputStream(); val volumes = ArrayList<Double>(); var respirou = false }
    private var cima: PorCima? = null; private val resto = ByteArrayOutputStream(); private val eco = EcoDela(); private var veioDeCima = false
    private var ultima: Execucao? = null /* a resposta à última fala, se já acabou */; private var perguntou = ""; private var disse = false // a última fala que foi, e se ela já abriu a boca depois dela
    private val ditas = ArrayList<String>(); private var tocaDesde = 0L; private var dura = 0L
    // a vez dela
    private class Leitura { val frases = FrasesDaResposta(); var muda = false; val pedidos = HashSet<String>(); val guardadas = ArrayList<String>() }
    private class Frase(val n: Int, val texto: String)
    private val leituras = HashMap<String, Leitura>(); private val porFalar = ArrayDeque<String>(); private val naBoca = ArrayDeque<Frase>(); private var nFrase = 0; private var prazo = 0L
    private var religou = false
    private val boca = novaBoca({ n -> religou = false; naBoca.find { it.n == n }?.let { fala = it.texto; tocaDesde = tempo(); dura = it.texto.length * 62L; aparelho.marcar("voz"); prazo = tempo() + it.texto.length * 150 + 10_000 } }, ::acabouFrase)
    private var pensaDesde = 0L; private var avisos = 0; private var sinais = 0; private var sinalSeguido = false; private var deuSinal = false; private var palavraAte = 0L; private var ouveDesde = 0L; private val pedidosDosAgentes = HashSet<String>(); private var erroDaResposta = ""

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
        fecharMic(); largarRascunho(); if (agora == Fase.OUVINDO) adiantarFim() // o que ele disse termina de virar texto e espera na tela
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
    private fun falhar(m: String) { fecharMic(); largarRascunho(); guardarFala(); agora = Fase.ERRO; motivo = m; espera = 0f; aparelho.sair() }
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

    /** A vez dele. O microfone já está aberto: nada de espera nem de bipe. Só na primeira vez, e depois de uma pausa, ele abre com o sinal. */
    private fun ouvir() {
        if (saiu) return
        agora = Fase.OUVINDO; fala = ""; fechou = false; ouveDesde = tempo()
        cima?.let { return tomar(it, "") } // ele já falava quando ela acabou
        val o = ouvido
        if (o != null && !pronto) { if (terminando) o.voltar(); terminando = false; respirou = false; espera = 0f; detector.recomecar(); fim.comecou(tempo(), c.texto) } else comecarVez(c.texto) // a mesma vez, depois de uma pausa
        abrirMic(true)
    }
    private fun abrirMic(sinal: Boolean) {
        if (mic != null || abrindo?.isActive == true) return
        abrindo = escopo.launch {
            if (sinal) { aparelho.sinal(Sinal.SUA_VEZ); delay(200) } // o sinal não pode ser ouvido
            val n = ++vez; val m = aparelho.microfone(true)
            m.abrir({ b, q -> val x = b.copyOf(q); escopo.launch { if (n == vez) chegou(x) } }, { escopo.launch { if (n == vez) pausar("Outro app pegou o microfone.") } })?.let { falhar(it); return@launch }
            mic = m; aparelho.marcar("ouvindo")
        }
    }
    private fun comecarVez(ja: String) {
        if (ja.isBlank()) aparte = null
        ouvido?.soltar(); ouvido = null; base = ja; som = ByteArrayOutputStream(); terminando = false; pronto = false; respirou = false; segunda = false; espera = 0f; falaNova(ja); largado = ""; veioDeCima = false; mandouParar = false; vozNoRascunho = 0
        ignorando = false; detector.recomecar(); detector.comSilencio = usando == QuemOuve.CELULAR; fim.comecou(tempo(), ja)
    }
    /** Com um começo (ja), é a mesma fala: o que se aprendeu do jeito dele de pausar e o teto de envios seguem valendo. */
    private fun falaNova(ja: String) { if (ja.isBlank()) { rascunhos = 0; retomadas = 0 } }
    /** Ele continuou: conta uma vez por pedaço, na voz, sem esperar o texto, que com o notebook cheio chega tarde. */
    private fun retomou() { if (!contada) { contada = true; retomadas++ } }
    private fun fecharMic() { abrindo?.cancel(); vez++; mic?.fechar {}; mic = null; volume = List(Gravador.BARRAS) { 0f }; nadaDele() }

    private fun chegou(b: ByteArray) {
        if (tempo() < surdaAte) return // ele tocou em Mandar no meio da fala
        if (agora == Fase.PENSANDO && fechou) return voltouAFalar(b)
        if (agora != Fase.OUVINDO) return porCima(b)
        val t = tempo(); detector.pisoDoEco = eco.piso(t); eco.ouviu(emptyList(), false, false, t) // o rabo do som dela ainda anda pela sala
        val util = detector.ouvir(b); if (ignorando) { if (!detector.falando && (!detector.falou || detector.mudoHa > 500)) comecarVez(""); return }
        if (util.isEmpty()) return
        if (terminando || fechou) { if (!detector.falando) return; ouvido?.voltar(); terminando = false; pronto = false } // respirou e continuou
        if (detector.falando) { if (detector.mudoHa < CEDO) respirou = false; if (rasc != null && detector.comVoz - vozNoRascunho > 300) retomou() }
        if (som.size() < MAX_SOM) som.write(util)
        val o = ouvido ?: novoOuvido(usando == QuemOuve.CELULAR).also { ouvido = it; aparelho.marcar("começou a falar, ouve o ${usando.id}") }
        o.ouvir(util); andar(t)
    }

    /* ---------- ele fala por cima ---------- */
    /** Som com ela pensando ou falando. Um quarto de segundo de voz abre a dúvida: a voz dela abaixa, e um ouvido à parte procura palavra. */
    private fun porCima(b: ByteArray) {
        val t = tempo(); val soa = agora == Fase.FALANDO && fala.isNotEmpty() && tocaDesde > 0; detector.pisoDoEco = eco.piso(t); detector.comSilencio = usando == QuemOuve.CELULAR
        val util = detector.ouvir(b); eco.ouviu(detector.quadrosDb, soa, cima != null || detector.falando, t); val x = cima
        if (x == null) {
            if (util.isNotEmpty() && resto.size() < 4 * 32_000) resto.write(util)
            if (detector.comVoz < DUVIDA) { if (!detector.falando && detector.mudoHa > 400) { detector.recomecar(); resto.reset() }; return }
            lateinit var o: Ouvido; val mudou = { if (cima?.ouvido === o) decidir() else if (ouvido === o) escrever() }
            val falhou = { m: String -> if (cima?.ouvido === o) nadaDele() else if (ouvido === o) { if (local) celularNaoOuviu(m) else { terminando = false; falhar(m) } } }
            o = if (usando == QuemOuve.CELULAR) aparelho.ouvido(mudou, falhou) else OuvidoDoNotebook(cs, true, false, mudou, falhou)
            aparelho.marcar("dúvida"); if (agora == Fase.FALANDO) boca.volume(BAIXO)
            cima = PorCima(o, ditas.isEmpty() && (!soa || t - tocaDesde < JUNTO)).also { it.som.write(resto.toByteArray()); it.volumes += detector.quadrosDb }; val y = resto.toByteArray(); resto.reset(); o.ouvir(y)
        } else { x.volumes += detector.quadrosDb; if (util.isNotEmpty()) { x.som.write(util); if (detector.falando) x.respirou = false; x.ouvido.ouvir(util) }; decidir() }
    }
    private fun ate() = ouvidoAte(ditas, fala, if (tocaDesde == 0L) 0 else tempo() - tocaDesde, dura)
    private fun dela() = (ditas.takeLast(4) + fala).joinToString(" ")
    private fun decidir() {
        val x = cima ?: return; val o = x.ouvido
        if (!x.respirou && detector.mudoHa >= 160) { x.respirou = true; o.respirou() }
        val continua = (!disse || x.junto) && perguntou.isNotBlank()
        when (julgar(o.dito, o.ordem, o.emDia, detector.mudoHa, dela(), agora == Fase.PENSANDO, usando == QuemOuve.CELULAR, x.junto)) {
            Juizo.ESPERA -> Unit
            Juizo.NADA -> { aparelho.marcar("não era fala"); if (o.dito.isNotBlank() && ehEco(o.dito, dela())) eco.eraEco(x.volumes); nadaDele(); detector.recomecar() }
            // cala já, e continua ouvindo: depois de "chega" pode vir um pedido. Se não vier, a ordem não vira pergunta
            Juizo.PARE -> { aparelho.marcar("mandou parar"); if (agora == Fase.FALANDO) ouviu = ate(); interromper(c.execucao); agora = Fase.OUVINDO; tomar(x, ""); mandouParar = true }
            Juizo.FALA -> if (!c.enviando) { // a caminho: decide quando souber se chegou
                aparelho.marcar(if (continua) "continuou a frase" else "falou por cima"); val r = c.execucao; val dela = r ?: ultima
                if (cs.bocaRapida && dela != null && dela.quem != "sonnet" && (r != null || agora == Fase.FALANDO) && podeSerAceno(o.dito, perguntou)) {
                    aparelho.marcar("pode ser só um aceno"); val dizia = agora == Fase.FALANDO && disse
                    aparte = Aparte(dela, perguntou, continua, if (dizia) ate() else "", dizia, rascunhos, retomadas); if (agora == Fase.FALANDO) guardarFala(); agora = Fase.OUVINDO; tomar(x, "")
                } else if (continua && dela != null) desfazer(x, dela)
                else { val ate = if (agora == Fase.FALANDO) ate() else ""; perdeu = faltou(); interromper(r); if (ate.isNotEmpty()) ouviu = ate; agora = Fase.OUVINDO; val n = retomadas; tomar(x, ""); if (continua) retomadas = n + 1 /* a resposta curta já tinha acabado: a fala vai em duas, mas ele segue pensando */ }
            }
        }
    }
    /** Não era ele: a voz dela volta ao volume, e o que se ouviu é esquecido. */
    private fun nadaDele() { resto.reset(); val x = cima ?: return; cima = null; x.ouvido.soltar(); boca.volume(1f) }
    /** O que ele disse por cima vira a vez dele, sem perder som. ja = o começo da frase. */
    private fun tomar(x: PorCima, ja: String) {
        cima = null; resto.reset(); ouvido?.soltar(); ouvido = x.ouvido; base = ja; som = ByteArrayOutputStream().also { it.write(x.som.toByteArray()) }; terminando = false; pronto = false; respirou = false; segunda = false; espera = 0f; falaNova(ja); largado = ""; ignorando = false; veioDeCima = true; mandouParar = false; vozNoRascunho = 0
        local = usando == QuemOuve.CELULAR; fechou = false; fala = ""; ouveDesde = tempo(); fim.comecou(tempo(), ja); escrever()
    }
    /** Cala, e a resposta segue por escrito. Se ela só escrevia, sem mexer em nada, para também de gerar: a conversa fica livre para o que ele diz agora. */
    private fun interromper(r: Execucao?) {
        boca.calar(); naBoca.clear(); porFalar.clear(); erroDaResposta = ""; if (r == null) return
        leituras.getOrPut(r.id) { Leitura() }.muda = true; if (r.blocos.none { it is BlocoConversa.Etapa || it is BlocoConversa.Aprovar }) cs.parar(c)
    }
    /** Ele continuou a frase que já tinha ido, e ela ainda não abriu a boca. Se ela não fez nada, a troca some e vai tudo junto; se já fez, o que ele diz agora vai como orientação. */
    private fun desfazer(x: PorCima, r: Execucao) {
        val antes = perguntou; agora = Fase.OUVINDO; tomar(x, antes); desfazer(antes, r)
    }
    private fun desfazer(antes: String, r: Execucao) {
        perguntou = ""; retomou(); leituras.getOrPut(r.id) { Leitura() }.muda = true; boca.calar(); naBoca.clear(); porFalar.clear(); c.enviando = true
        cs.desfazer(c, r) { ok -> c.enviando = false; if (!ok && base.startsWith(antes)) { base = base.removePrefix(antes).trimStart(); if (saiu) c.escrever(c.texto.removePrefix(antes).trimStart()) else escrever() }; aparelho.marcar(if (ok) "a resposta à metade sumiu" else "ela já tinha agido") }
    }
    /** As frases prontas que ele não ouviu, contando a que foi cortada no meio. */
    private fun faltou() = if (!cs.bocaRapida && !cs.adiantada) "" else (naBoca.map { it.texto } + porFalar).filter { it !in avisinhos }.joinToString(" ").take(600)
    /** Não era aceno: segue como sempre foi, a continuação da frase ou uma fala nova por cima. */
    private fun eraFala(a: Aparte) {
        aparte = null; aparelho.marcar("era fala mesmo")
        if (a.continua && a.antes.isNotBlank()) { base = a.antes; rascunhos = a.rascunhos; retomadas = a.retomadas; desfazer(a.antes, a.run) } else { val f = faltou(); interromper(c.execucao); ouviu = a.ouviu; perdeu = f }
        escrever()
    }
    /** A fala acabou, e ainda pode ser um aceno: o servidor diz. */
    private fun decidirAparte(a: Aparte) {
        aparte = null; c.enviando = true; val texto = c.texto; val m = apontar()
        escopo.launch {
            val so = cs.acena(c, texto, m); c.enviando = false; if (saiu) return@launch
            if (agora != Fase.PENSANDO || c.texto != texto) { aparte = a; return@launch } // pausou no meio: pergunta de novo quando voltar
            if (!so) { eraFala(a); if (!c.enviando) mandar(); return@launch } // desfazendo, passo() manda quando acabar
            aparelho.marcar("era só um aceno"); val anda = c.execucao === a.run
            fun larga() { ouvido?.soltar(); ouvido = null; apontado = null }
            if (porFalar.any { it !in avisinhos } && (anda || !a.dizia)) { larga(); c.escrever(""); fechou = false; falarProxima() } // a resposta está aqui: é ela que ele espera
            else if (anda) { larga(); cs.enviar(c, voz = true, mesa = m, depois = { nova, e -> if (!saiu) { if (e == null && nova.execucao !== a.run) { perguntou = texto; ultima = null; disse = false }; enviou(nova, texto, e) } }) }
            else { perdeu = faltou(); porFalar.clear(); mandar() } // ela já tinha acabado, e ele falou por cima do fim: retoma em uma frase
        }
    }
    /** O Sonnet respondeu ao aceno. */
    internal fun acenou(x: ConversaAberta, t: String) { if (x !== c || saiu || t.isBlank() || porFalar.any { it !in avisinhos }) return; avisinhos += t; doSonnet += t; avisos = maxOf(avisos, 1); porFalar.clear(); porFalar += t }
    /** O "vou olhar" do Sonnet, se a resposta ainda não chegou. Com ele fazendo som espera; com a resposta pedida há mais de OLHAR, ela já vem vindo, e a frase só a atrasaria. */
    internal fun avisou(x: ConversaAberta, run: Execucao) { if (x === c && !saiu && run.frase.isNotBlank()) { aviso = run; dizerAviso() } }
    private fun dizerAviso() {
        val r = aviso ?: return; if (agora != Fase.PENSANDO || disse || aparte != null || porFalar.isNotEmpty() || naBoca.isNotEmpty() || leituras[r.id]?.muda == true || tempo() - r.soube > OLHAR) { aviso = null; return }
        if (fechou || cima != null || detector.falando || detector.comVoz > 0) return // passo() tenta de novo
        aviso = null; val t = r.frase; avisinhos += t; doSonnet += t; avisos = maxOf(avisos, 1); porFalar += t; aparelho.marcar("vou olhar"); falarProxima()
    }
    /** Ele tinha terminado, e o texto ainda está vindo: voltou a falar, é a mesma fala. */
    private fun voltouAFalar(b: ByteArray) {
        val util = detector.ouvir(b); resto.write(util); if (detector.comVoz < 300) { if (!detector.falando && detector.mudoHa > 400) { detector.recomecar(); resto.reset() }; return }
        if (c.enviando || semRede) return
        aparelho.marcar("continuou a falar"); retomou(); agora = Fase.OUVINDO; ouveDesde = tempo(); ouvido?.voltar(); terminando = false; pronto = false; respirou = false; fim.comecou(tempo(), c.texto); fechou = false
        val y = resto.toByteArray(); resto.reset(); som.write(y); (ouvido ?: novoOuvido(usando == QuemOuve.CELULAR).also { ouvido = it }).ouvir(y)
    }

    /* ---------- o rascunho ---------- */
    /** O texto igual ao do rascunho só prova alguma coisa se o som de depois dele já foi lido: com o reconhecedor devagar, a segunda metade da frase ainda não aparece, e o começo iria sozinho. */
    private fun tudoLido() = rascLido && detector.comVoz - vozNoRascunho <= 120 || ouvido?.emDia == true
    private fun vale(t: String) = rasc?.let { rascunhoVale(it.texto, t, detector.comVoz - vozNoRascunho) } == true
    private fun mesmas(a: String, b: String) = palavrasDaFala(a) == palavrasDaFala(b)
    /** Pausa curta, e a frase parece inteira: segue para a Rami já. Se ele continuar, some sem deixar rastro. */
    private fun adiantarRascunho() {
        val fechada = agora == Fase.PENSANDO && fechou // a vez já acabou, e só falta o texto certo: o de agora quase sempre é ele
        val t = c.texto; val ja = cs.adiantada; val lido = ouvido?.emDia == true
        // adiantada: a pausa já vale no começo dela, e a leitura que demora não a segura além de meio segundo (o texto certo ainda é conferido no fim)
        val falta = if (ja) (if (!adiantaAgora(t, rascunhos)) null else if (lido) CEDO else 500L) else esperaDoRascunho(t, rascunhos)
        if (aparte != null || rasc != null || cs.semRascunho || detector.mudoHa < (falta ?: Long.MAX_VALUE).let { if (fechada && it < Long.MAX_VALUE) 0 else it } || !fechada && (detector.falando || !ja && !pareceInteira(t)) || fechada && detector.comVoz > 120 /* já voltou a falar */ || t.none { it.isLetterOrDigit() } || !lido && (!ja || fechada) || !cs.una || c.id.isEmpty() || c.execucao != null || c.fila.isNotEmpty() || c.enviando || c.saindo != null || c.anexos.isNotEmpty() || mesmas(t, largado)) return
        if (veioDeCima && ehEco(t, dela()) || mandouParar && !sobrouPedido(t, usando == QuemOuve.CELULAR)) return
        rascunhos++; contada = false; aparelho.marcar("rascunho, ${detector.mudoHa} ms depois da última palavra"); vozNoRascunho = if (fechada) 0 else detector.comVoz; rascLido = lido; rasc = cs.rascunhar(c, t, ouviu, apontar(), perdeu)
    }
    private fun largarRascunho() { val r = rasc ?: return; rasc = null; largado = r.texto; cs.largar(r); boca.adiantar(""); aparelho.marcar("rascunho largado") }
    private fun apontar() = junto?.invoke().let { n -> val a = apontado; (if (a == null) n else if (n == null) a else kotlinx.serialization.json.JsonObject(a + n)).also { apontado = it } }
    /** A resposta ao rascunho vem vindo: a primeira frase já pode virar som. */
    internal fun adiantou(x: ConversaAberta, run: Execucao) {
        if (x !== c || saiu || rasc?.run !== run) return
        val l = leituras.getOrPut(run.id) { Leitura() }; val novas = l.frases.chegou(textoDe(run), cedo = l.guardadas.isEmpty()); if (novas.isEmpty()) return
        if (l.guardadas.isEmpty()) { aparelho.marcar("primeira frase do rascunho"); boca.adiantar(novas.first()) }; l.guardadas += novas
    }

    private fun novoOuvido(noCelular: Boolean): Ouvido {
        local = noCelular; lateinit var o: Ouvido; val mudou = { if (ouvido === o) escrever() }
        o = if (noCelular) aparelho.ouvido(mudou) { m -> if (ouvido === o) celularNaoOuviu(m) } else OuvidoDoNotebook(cs, false, cs.adiantada, mudou) { m -> if (ouvido === o) { terminando = false; falhar(m) } } // o som continua na fila: continuar() tenta de novo
        return o
    }
    private fun escrever() { val t = base + emendar(base, ouvido?.dito.orEmpty()); aparte?.let { if (!podeSerAceno(t, it.antes)) return eraFala(it) }; if (rasc != null && !vale(t)) largarRascunho(); fim.disse(t, tempo()); if (t != c.texto) { if (c.texto.isBlank()) aparelho.marcar("primeiras palavras"); c.escrever(t) }; if (agora == Fase.OUVINDO && respirou || agora == Fase.PENSANDO && fechou && terminando) adiantarRascunho() }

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
    fun mandarJa() { if (agora == Fase.OUVINDO && !mandando && (disseAlgo || detector.falou)) { mandando = true; escopo.launch { delay(if (detector.falando) 350 else 0); mandando = false; if (agora == Fase.OUVINDO) { if (detector.falando) surdaAte = tempo() + 1200; fecharVez() } } } } // a última sílaba ainda está no caminho
    private var surdaAte = 0L
    private fun fecharVez() {
        aparelho.marcar("fim da vez, ${detector.mudoHa} ms depois da última palavra")
        val certo = vale(c.texto) && tudoLido(); falouPor = detector.comVoz; volume = List(Gravador.BARRAS) { 0f }; detector.recomecar(); vozNoRascunho = 0; resto.reset()
        fechou = true; pensar(); if (certo) return mandar() // o rascunho já tem tudo o que ele disse: não há texto melhor para esperar
        adiantarFim(); if (pronto) mandar()
    }
    /** Esquece o que ele disse agora e continua ouvindo. */
    fun cancelar() { if (agora == Fase.OUVINDO || agora == Fase.PAUSADA || agora == Fase.ERRO) { val fala = agora == Fase.OUVINDO && detector.falando; largarRascunho(); c.escrever(""); fechou = false; comecarVez(""); ignorando = fala } } // o resto da frase que ele apagou também não conta

    private fun mandar() {
        if (c.enviando) return
        if (c.saindo != null) { semRede = true; return } // a fala de antes ainda não chegou: esta vai logo depois dela
        if (c.texto.none { it.isLetterOrDigit() } || veioDeCima && ehEco(c.texto, dela()) || mandouParar && !sobrouPedido(c.texto, usando == QuemOuve.CELULAR)) {
            // houve voz e o celular não achou palavra: o notebook ouve o mesmo som antes de eu desistir
            if (c.texto.isBlank() && local && !segunda && falouPor > 700) { segunda = true; celularNaoOuviu(""); return }
            // era só uma tosse, ou a voz dela mesma: a resposta segue
            aparte = null; largarRascunho(); c.escrever(""); val r = c.execucao; if (porFalar.isNotEmpty()) falarProxima() else if (r != null && leituras[r.id]?.muda != true) { ouvido?.soltar(); ouvido = null; fechou = false; pensar() } else ouvir(); return
        }
        aparte?.let { return decidirAparte(it) }
        if (segunda) { if (++falhas >= 2 && celularFalhou.isEmpty()) celularFalhou = "O celular não entendeu duas vezes." } else if (local) falhas = 0
        ouvido?.soltar(); ouvido = null; fechou = true; val r = rasc
        if (r == null || !vale(c.texto)) { largarRascunho(); enviar(); return }
        rasc = null; val texto = c.texto; val o = ouviu; val p = perdeu; val m = apontar(); aparelho.marcar("firmado"); mandei(texto)
        cs.firmar(c, r, o, m, p) { nova, erro -> if (!saiu) enviou(nova, texto, erro) }
    }
    private fun enviar() {
        val texto = c.texto; val o = ouviu; val p = perdeu; val m = apontar(); aparelho.marcar("enviado"); rascunhos++; contada = false; mandei(texto)
        cs.enviar(c, voz = true, mesa = m, ouviu = o, perdeu = p, aoCriar = { aoCriar(it) }, depois = { nova, erro -> if (!saiu) enviou(nova, texto, erro) })
    }
    /** Pergunta nova: ela ainda não disse nada. Antes de mandar, e não quando a confirmação volta: a resposta ao rascunho pode já estar pronta, e ela começa a falar nesse meio-tempo. */
    private fun mandei(texto: String) { perguntou = texto; ultima = null; disse = false; ouviu = ""; perdeu = ""; apontado = null; ditas.clear(); avisos = 0; sinalSeguido = deuSinal; deuSinal = false }
    private fun enviou(nova: ConversaAberta, texto: String, erro: Exception?) {
        if (erro == null) {
            semRede = false; pensaDesde = tempo()
            if (fechou && c.texto.isNotBlank() && agora == Fase.PENSANDO) return mandar() // ele disse outra coisa enquanto a de antes não ia
            if (agora != Fase.OUVINDO) fechou = false
            // foi como orientação para a resposta que ele tinha calado: o que vier agora já é para ele
            if (nova.fila.isEmpty()) nova.execucao?.let { r -> leituras[r.id]?.let { l -> if (l.muda) { l.muda = false; l.frases.pular(textoDe(r)) } } }
            if (agora == Fase.PENSANDO && porFalar.isNotEmpty()) falarProxima()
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

    /** O que ainda não foi dito: o que o rascunho adiantou, e o que chegou agora. No começo da resposta serve até a primeira oração. */
    private fun novasDe(l: Leitura, texto: String, fim: Boolean = false): List<String> { val antes = l.guardadas.toList(); l.guardadas.clear(); return antes + l.frases.chegou(texto, fim, cedo = antes.isEmpty() && !disse && porFalar.isEmpty() && naBoca.isEmpty()) }
    /** Conversas avisa a cada pedaço da resposta, venha de onde vier: desta fala, da fila ou da notícia de um agente. */
    internal fun mudou(x: ConversaAberta, run: Execucao) {
        if (x !== c || saiu) return
        val l = leituras.getOrPut(run.id) { Leitura() }
        val novas = novasDe(l, textoDe(run)); if (novas.isNotEmpty() && !l.muda) { avisos = maxOf(avisos, 1); dizer(novas) }
        if (!run.yolo) for (b in run.blocos) if (b is BlocoConversa.Aprovar && b.estado == BlocoConversa.PENDENTE && l.pedidos.add(b.id)) dizer(listOf("Preciso do seu OK. O pedido está na tela."))
    }
    /** texto = a resposta inteira; null = foi interrompida, e o pedaço que faltava não vem. */
    internal fun acabou(x: ConversaAberta, run: Execucao, texto: String?, erro: String) {
        if (x !== c || saiu) return
        val l = leituras.getOrPut(run.id) { Leitura() }; val novas = texto?.let { novasDe(l, it, true) }.orEmpty(); aparelho.marcar("resposta inteira"); ultima = run
        if (erro.isNotEmpty()) erroDaResposta = erro
        if (!l.muda) dizer(novas + if (erro.isEmpty()) emptyList() else listOf("A resposta falhou."))
        if (leituras.size > 20) leituras.keys.retainAll(setOf(run.id))
        if (agora == Fase.PENSANDO && !fechou && porFalar.isEmpty() && naBoca.isEmpty()) semMaisNada()
    }
    private fun dizer(l: List<String>) {
        if (l.isEmpty()) return
        porFalar += l; disse = true
        when (agora) { Fase.FALANDO -> falarProxima(); Fase.PENSANDO -> if (!fechou) falarProxima(); Fase.OUVINDO -> tomarPalavra(); else -> Unit }
    }
    /** Ela tem o que dizer com o microfone aberto (um agente terminou): espera ele estar calado e não corta quem pediu a palavra. */
    private fun tomarPalavra() { if (porFalar.isNotEmpty() && agora == Fase.OUVINDO && !detector.falou && !disseAlgo && tempo() > palavraAte) falarProxima() }
    private fun falarProxima() {
        if (saiu) return
        if (porFalar.isEmpty() && naBoca.isEmpty()) return semMaisNada()
        if (agora != Fase.FALANDO) {
            if (cima != null) return // ele fez um som bem agora: primeiro saber se era fala (passo tenta de novo)
            aquecer(); agora = Fase.FALANDO; espera = 0f; tocaDesde = 0; prazo = tempo() + 12_000; volume = List(Gravador.BARRAS) { 0f }; boca.volume(1f)
        }
        // as frases prontas vão todas: a voz do aparelho emenda uma na outra sem buraco
        while (porFalar.isNotEmpty()) { val f = Frase(++nFrase, porFalar.removeFirst()); naBoca += f; if (fala.isEmpty()) { fala = f.texto; aparelho.marcar("primeira frase") }; boca.falar(f.n, f.texto) }
    }
    private fun acabouFrase(n: Int) { naBoca.filter { it.n <= n }.forEach { ditas += it.texto }; if (naBoca.removeAll { it.n <= n } && agora == Fase.FALANDO && naBoca.isEmpty()) falarProxima() }
    /** Disse tudo o que havia: continua esperando se a resposta ainda vem; senão, é a vez dele. */
    private fun semMaisNada() {
        fala = ""; if (erroDaResposta.isNotEmpty()) { val e = erroDaResposta; erroDaResposta = ""; falhouResposta = true; return falhar(e) }
        val r = c.execucao; if (r != null && leituras[r.id]?.muda != true || c.fila.isNotEmpty() || c.enviando) pensar() else ouvir()
    }
    private fun guardarFala() { boca.calar(); porFalar.addAll(0, naBoca.map { it.texto }); naBoca.clear(); fala = "" }
    /** O toque na tela: cala a Rami, ou pede a palavra enquanto ela pensa. A resposta continua chegando por escrito. */
    fun calar() {
        if (agora != Fase.FALANDO && agora != Fase.PENSANDO || fechou && semRede) return
        if (agora == Fase.FALANDO) { ouviu = ate(); boca.calar(); naBoca.clear(); porFalar.clear(); erroDaResposta = ""; c.execucao?.let { leituras[it.id]?.muda = true } }
        aparelho.marcar("calou"); palavraAte = tempo() + 8000; ouvir()
    }
    /** Depois de uma resposta que falhou: manda a mesma pergunta de novo. */
    fun repetir() {
        val t = c.turnos.lastOrNull { it.dono }?.texto ?: return continuar()
        aparelho.entrar { m -> escopo.launch { pausar(m) } }?.let { falhar(it); return }
        falhouResposta = false; motivo = ""; pensar(); cs.enviar(c, repetir = t, voz = true, depois = { d, e -> if (e != null && !saiu && d.saindo?.parada == false) semRede = true else if (e != null && !saiu) { falhouResposta = true; falhar(e.message ?: "Não consegui mandar de novo.") } })
    }

    /* ---------- o relógio ---------- */
    /** A pausa dele, medida a cada pedaço de som: manda o rascunho, pede o texto certo e fecha a vez. */
    private fun andar(t: Long) {
        // a leitura do fim leva 0,45 s no notebook: pedida já no começo do silêncio, o texto chega antes. Era só um respiro? custou uma leitura
        if (!respirou && detector.falou && detector.mudoHa >= CEDO) { respirou = true; ouvido?.respirou() }
        if (respirou && cs.adiantada) adiantarRascunho()
        val e = fim.espera(detector, t); espera = e; if (e <= 0) return
        adiantarRascunho(); if (e >= .6f && rasc == null) adiantarFim(); if (e >= 1f) fecharVez()
    }
    private fun passo() {
        val t = tempo()
        when (agora) {
            Fase.OUVINDO -> {
                volume = volume.drop(1) + if (mic == null) 0f else detector.volume
                if (mic == null || ignorando) return
                if (fim.soBarulho(detector, t) && ouvido?.semRede != true) { detector.eraRuido(); comecarVez(c.texto); return }
                andar(t); if (agora == Fase.OUVINDO) { tomarPalavra(); if (!detector.falou && !disseAlgo && t - ouveDesde > OCIOSA) pausar("Fiquei dez minutos sem ouvir nada.") }
            }
            Fase.PENSANDO -> {
                if (cima != null) decidir(); if (fechou && pronto && disseAlgo && !semRede && !c.enviando) mandar() // a troca de antes ainda estava sendo desfeita
                if (agora != Fase.PENSANDO || fechou || cima != null) return // o texto dele ainda está vindo, ou espera a rede
                dizerAviso(); if (agora != Fase.PENSANDO) return
                if (porFalar.isNotEmpty()) return falarProxima()
                val r = c.execucao
                if (r == null && c.fila.isEmpty() && !c.enviando) { if (t - pensaDesde > 4000) semMaisNada(); return }
                if (r != null && !r.esperando && !r.reconectando && t - pensaDesde > esperaDoSinal(avisos, sinalSeguido)) { deuSinal = true; sinalDeEspera(r.blocos, avisos++, sinais++).let { avisinhos += it; porFalar += it }; falarProxima() }
            }
            // a voz do aparelho travou: ligo de novo e repito a frase; travou outra vez, a resposta fica por escrito e ele fica sabendo
            Fase.FALANDO -> if (cima != null) decidir() else if (t > prazo) { aparelho.marcar("a voz travou"); guardarFala(); if (religou) falhar("A voz do Android parou de responder. A resposta está escrita na conversa.") else { religou = true; boca.fechar(); ligarVoz(); falarProxima() } }
            else -> Unit
        }
        for (a in c.agentesPedindo()) if (pedidosDosAgentes.add(a.id + a["pedidos"])) dizer(listOf("Um agente precisa do seu OK. O pedido está na tela."))
    }
    private companion object { const val PASSO = 90L; /** silêncio que já vale um rascunho, em ms */ const val PAUSA = 180L; /** silêncio que já pede a leitura do fim, em ms */ const val CEDO = 100L; /** a voz dela soou menos que isto quando a dúvida abriu (0,22 s de voz dele já dentro) */ const val JUNTO = 900L; /** voz por cima da dela que abre a dúvida, em ms */ const val DUVIDA = 220; /** a voz dela durante a dúvida */ const val BAIXO = .3f; /** o "vou olhar" só vale nesta idade do pedido, em ms: a primeira palavra do Opus vem perto de 2 s */ const val OLHAR = 1300L; const val OCIOSA = 10 * 60_000L; const val MAX_SOM = 16_000 * 2 * 60 * 10 }
}
/** Dois rascunhos num só, sem perder nenhum. */
internal fun juntar(a: String, b: String) = if (a.isBlank()) b else if (b.isBlank()) a else a.trimEnd() + "\n\n" + b
