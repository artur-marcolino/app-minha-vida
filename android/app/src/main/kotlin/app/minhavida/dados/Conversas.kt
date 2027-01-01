package app.minhavida.dados

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.*
import androidx.core.content.edit
import app.minhavida.App
import app.minhavida.MainActivity
import app.minhavida.avisos.Avisos
import app.minhavida.nucleo.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

const val RAMI = "rami"
const val HERMES = "hermes"

/** Uma resposta em andamento que este aparelho acompanha ao vivo. */
class Execucao(val id: String, val com: String, val desde: Long, val inicio: String, val interno: Boolean, val yolo: Boolean, val voz: Boolean,
    /** a Rami contando o fim de um agente */ val noticia: Boolean = false) {
    var blocos: List<BlocoConversa> = emptyList()
    var parando by mutableStateOf(false)
    var reconectando by mutableStateOf(false)
    /** Rascunho da conversa por voz: ele ainda pode continuar a frase. Nenhuma tela mostra, e o fim dela espera a confirmação em guardado. */
    internal var oculta = false; internal var guardado: EventoVivo? = null
    internal var ultimo: Long? = null; internal var tentativas = 0; internal var fechada = false
    internal var job: Job? = null; internal var publicar: Job? = null; internal var buscar: Job? = null; internal var prazo: Job? = null
    /** Boca rápida: sonnet ou opus; vazio com ela desligada. frase = o "vou olhar" que o Sonnet disse por esta resposta. */
    var quem by mutableStateOf(""); internal var frase = ""
    /** quando este aparelho soube dela, no relógio que não pula: desde vem do servidor, e os dois podem não bater */ internal val soube = System.nanoTime() / 1_000_000
    val esperando get() = blocos.any { it is BlocoConversa.Aprovar && it.estado == BlocoConversa.PENDENTE }
}
data class NaFila(val run: String, val texto: String, val saindo: Boolean = false)
data class Recado(val texto: String, val erro: Boolean = true)
enum class Permissao(val id: String, val nome: String, val texto: String) {
    INTELIGENTE("smart", "Inteligente", "Avalia o risco das ações e pode pedir sua aprovação antes de executar algo sensível."),
    PERGUNTAR("manual", "Perguntar", "Você confirma o envio. A Rami deve pedir seu aval antes de fazer mudanças. É uma instrução para a Rami, não um bloqueio técnico."),
    YOLO("yolo", "YOLO", "Aprova automaticamente pedidos de ferramentas desta resposta, mesmo com o app fechado, por até 2 h. Não retira bloqueios do servidor nem confirmações obrigatórias para exclusões e finanças."),
}

/** Com uma Rami só, a permissão é da conversa e vale também para os agentes dela. */
fun Permissao.naConversa() = when (this) {
    Permissao.INTELIGENTE -> "Apagar, publicar ou mexer em lançamento já registrado pede o seu OK."
    Permissao.PERGUNTAR -> "Qualquer mudança pede o seu OK."
    Permissao.YOLO -> "Ninguém pede nada, nem os agentes, até você desligar."
}

/** Tudo o que a tela de uma conversa mostra. id vazio = conversa que ainda não existe no servidor. */
class ConversaAberta(val id: String, private val cs: Conversas, gaveta: String = "") {
    /** Onde o rascunho e os anexos ficam guardados. Duas conversas novas abertas lado a lado têm gavetas diferentes. */
    val guarda = id.ifEmpty { gaveta }
    var titulo by mutableStateOf("Nova conversa")
    var pai by mutableStateOf<String?>(null)
    var turnos by mutableStateOf<List<Turno>>(emptyList())
    var viva by mutableStateOf<Turno?>(null)
    var execucao by mutableStateOf<Execucao?>(null)
    var fila by mutableStateOf<List<NaFila>>(emptyList())
    var carregada by mutableStateOf(id.isEmpty()); var carregando by mutableStateOf(false); var erro by mutableStateOf("")
    var custoTotal by mutableDoubleStateOf(0.0)
    var arquivos by mutableStateOf<Map<String, ArquivoConversa>>(emptyMap())
    var trabalhos by mutableStateOf<Map<String, JsonObject>>(emptyMap())
    var anexos by mutableStateOf<List<Anexo>>(emptyList())
    var texto by mutableStateOf(cs.mv.prefs.getString("rascunho.conversa.$guarda", "") ?: ""); private set
    /** Onde está o cursor na caixa: é ali que o ditado entra. */
    var cursor = texto.length
    var ditado by mutableStateOf<Ditado?>(null)
    var enviando by mutableStateOf(false)
    /** Sobe a cada envio: enviando pode ligar e desligar dentro do mesmo quadro, sem a tela perceber. */
    var envios by mutableIntStateOf(0)
    var recado by mutableStateOf<Recado?>(null)
    /** Com uma Rami só, é a da conversa, guardada no servidor. Antes: valia até fechar o app, e YOLO só para o próximo envio. */
    var permissao by mutableStateOf(Permissao.INTELIGENTE)
    var com by mutableStateOf(cs.mv.prefs.getString("conversa.com.$guarda", null)); private set
    /** Detalhes que o dono abriu ou fechou, por bloco: sobrevivem aos redesenhos. */
    val abertos = mutableStateMapOf<String, Boolean>()
    internal val mudancas = HashMap<String, List<String>>()
    /** Como cada resposta acabou neste aparelho. O histórico do servidor não guarda o pedido aprovado, o erro nem o "você parou aqui", e às vezes nem o texto que já tinha chegado. */
    internal val vistas = ArrayList<Pair<Execucao, Turno>>()
    internal var otimista: Turno? = null
    /** A mensagem em que ele tocou em Enviar e que o servidor ainda não confirmou (dados/Envio.kt). Uma por conversa. */
    val saindo get() = cs.saindo.firstOrNull { it.guarda == guarda }
    /** A conversa que ainda não existia nasceu, ou a caixa única levou a fala: a tela que ainda mostra esta vai para lá. */
    var foiPara by mutableStateOf<String?>(null)
    internal var mudandoModo = false
    internal var subsVisto = ""; internal var arquivosEm = 0L; internal var conferindo = false; internal var pedidos = 0; internal var aplicado = 0; /** respostas que acabaram com esta conversa aberta */ internal var fins = 0
    /** Hora da última mensagem que esta tela já leu do servidor. */
    internal var novidade = 0L

    fun escrever(t: String, ate: Int = t.length) { cursor = ate.coerceIn(0, t.length); if (t == texto) return; texto = t; cs.mv.prefs.edit { if (t.isEmpty()) remove("rascunho.conversa.$guarda") else putString("rascunho.conversa.$guarda", t) } }
    fun falarCom(v: String, guardar: Boolean = true) { com = v; if (guardar) cs.mv.prefs.edit { putString("conversa.com.$guarda", v) } }
    fun esquecerVoz() { com = null; cs.mv.prefs.edit { remove("conversa.com.$guarda") } }
    /** Quem responde a próxima mensagem. Trabalho aberto pelo cartão é sempre do Hermes. */
    val voz get() = if (!cs.temRami || pai != null) HERMES else if (cs.una) RAMI else com ?: RAMI
    val todos: List<Turno> get() = viva?.let { turnos + it } ?: turnos
    /** Os que ainda pedem uma olhada no servidor: os que trabalham e os que acabaram de nascer nesta resposta, de que ainda não sei o estado. */
    fun trabalhosVivos() = (agentesVivos().map { it.id } + turnos.flatMap { it.blocos }.plus(viva?.blocos.orEmpty()).filterIsInstance<BlocoConversa.Trabalho>().map { it.trab }.filter { trabalhos[it]?.txt("estado").orEmpty() in ANDANDO }).distinct()
    /** Os agentes desta conversa que trabalham ou esperam vaga. Eles não ocupam a conversa: escrever para a Rami continua livre. */
    fun agentesVivos() = trabalhos.values.filter { it.txt("estado") == "rodando" || it.txt("estado") == "fila" }
    /** Dentre eles, os que esperam o OK do dono. Em YOLO quem responde é o servidor. */
    fun agentesPedindo() = if (permissao == Permissao.YOLO) emptyList() else agentesVivos().filter { t -> t.txt("estado") == "rodando" && pedidosDeOk(t).any { it.id !in cs.agentes.respondidos } }
    fun subsVivos() = todos.flatMap { subsAbertos(it.blocos) }.filter { System.currentTimeMillis() - it.ini < 3 * 3600_000 }
    private companion object { val ANDANDO = setOf("", "fila", "rodando") }
}

/**
 * As conversas com a Rami e o Hermes. Vive fora das telas: a resposta continua chegando enquanto o dono anda pelo app.
 * Com o app em segundo plano nada fica ligado; ao voltar, pergunta como está e continua do último evento recebido.
 */
class Conversas private constructor(internal val app: App) {
    val mv = app.mv
    private val escopo get() = mv.escopo; private val prefs get() = mv.prefs; private val http get() = mv.http
    var lista by mutableStateOf<List<Conversa>?>(null); private set
    var erroLista by mutableStateOf(""); private set
    var status by mutableStateOf(prefs.getString("conversa.status", null)?.let { runCatching { lerJson(it).obj() }.getOrNull() }); private set
    val temRami get() = status?.sim("rami") == true
    /** Uma Rami só, com agentes: não há mais outra voz para escolher. */
    val una get() = status?.sim("una") == true
    val anexador = Anexador(this)
    val gravador = Gravador(this)
    val tocador = Tocador(this)
    val leitor = Leitor(this)
    val agentes = Agentes(this)
    /** A caixa única (dados/PortaUnica.kt): a fala vai para o assunto certo sem ele escolher a conversa. */
    val porta = PortaUnica(this)
    val mesa = MesaUnica(this)
    /** A conversa por voz aberta, se houver (dados/ConversaPorVoz.kt). Uma por vez. */
    var porVoz by mutableStateOf<ConversaPorVoz?>(null); internal set
    private var vozAnterior: ConversaPorVoz? = null
    /** As conversas que estão na tela agora. */
    val aVista = mutableStateListOf<ConversaAberta>()
    /** A conversa foi apagada: quem a mostra em outro lugar da tela precisa sair dela. */
    var aoApagar: ((String) -> Unit)? = null
    private val abertas = LinkedHashMap<String, ConversaAberta>()
    private var visivel = true; private var jaRetomou = false
    private val deuCurto by lazy { http.aoVivo.newBuilder().readTimeout(40, TimeUnit.SECONDS).build() } // o servidor manda um sinal a cada 10 s

    private fun voltou() { visivel = true; acorda.tryEmit(Unit); for (c in abertas.values) c.execucao?.let { acompanhar(c, it, true); if (it.com == RAMI && !una && !it.interno && it.blocos.isEmpty()) prazoDaRami(c, it, 5000) } }
    private fun saiu() { visivel = false; gravador.parar(); porVoz?.pausar("Pausei porque o app saiu da tela."); for (c in abertas.values) c.ditado?.parar(); for (c in abertas.values) c.execucao?.let { it.job?.cancel(); it.prazo?.cancel() } }
    private fun esquecer() {
        porVoz?.sair(); vozAnterior?.largar(); vozAnterior = null; gravador.parar(); leitor.parar(); tocador.parar(); for (c in abertas.values) c.ditado?.soltar()
        for (j in insistindo.values) j.cancel(); insistindo.clear()
        if (!prefs.contains("eu")) { anexador.limpar(); saindo = emptyList() } // saiu da conta; sessão vencida guarda o que esperava na barra e o que não saiu
        for (c in abertas.values) fechar(c); abertas.clear(); agentes.limpar(); porta.esquecer(); mesa.esquecer(); lista = null; status = null; aVista.clear(); pref = null; opcoes = null
    }

    fun aberta(id: String, gaveta: String = ""): ConversaAberta = abertas.getOrPut(id.ifEmpty { gaveta }) {
        if (abertas.size > 12) abertas.entries.firstOrNull { (_, c) -> c.id.isNotEmpty() && c.execucao == null && c !in aVista && c.anexos.isEmpty() && c.ditado == null && c.saindo == null && porVoz?.c !== c }?.let { abertas.remove(it.key) }
        ConversaAberta(id, this, gaveta).also { c -> lista?.find { it.id == id }?.let { c.titulo = it.titulo }; c.anexos = anexador.guardados(c.guarda)
            // morreu entre guardar a mensagem e esvaziar a caixa: ela não pode aparecer nas duas
            c.saindo?.takeIf { !it.solta }?.let { x -> if (c.texto == x.texto) c.escrever(""); val foram = x.anexos.map { it.local }; if (c.anexos.any { it.local in foram }) { c.anexos = c.anexos.filter { it.local !in foram }; anexador.guardar(c) } }
            // o app morreu no meio de uma conversa por voz: o rascunho de antes dela volta, junto do que ele tinha dito
            prefs.getString("voz.antes.${c.guarda}", null)?.let { t -> prefs.edit { remove("voz.antes.${c.guarda}") }; c.escrever(juntar(t, c.texto)) } }
    }
    /** Saiu da tela: o microfone solta, e a voz que lia algo dela para. O que toca em outra conversa à vista continua. */
    fun sairDaTela(c: ConversaAberta) {
        c.ditado?.parar(); aVista -= c; if (porVoz?.c === c) porVoz?.pausar("Pausei porque você saiu da conversa.")
        if (NO_COMPUTADOR && gravador.gravandoEm === c) gravador.parar() // o áudio espera na barra dela; sem a barra à vista, ninguém veria o microfone aberto
        if (leitor.lendo?.let { l -> aVista.none { x -> x.todos.any { it.id == l } } } == true) leitor.parar()
        if (tocador.aberto?.let { t -> aVista.none { x -> t in x.arquivos || x.anexos.any { "barra:" + it.local == t } } } == true) tocador.parar()
    }
    /** Um áudio por vez: o que estava sendo gravado em outra conversa fica na barra dela. */
    fun gravar(c: ConversaAberta) { if (gravador.gravandoEm === c || c.enviando) return; gravador.parar(); for (x in abertas.values) x.ditado?.parar(); gravador.comecar(c) }
    /** Onde contar um problema da leitura em voz alta. */
    internal fun quemLe(turno: String?) = aVista.find { x -> x.todos.any { it.id == turno } } ?: aVista.lastOrNull()
    private val microfoneAberto get() = gravador.gravandoEm != null || abertas.values.any { it.ditado?.fase == Ditado.Fase.OUVINDO }

    /* ---------- lista ---------- */
    suspend fun carregarLista() {
        try {
            val todas = http.api("GET", "/api/hermes/conversas")["conversas"].lista().orEmpty().mapNotNull { it.obj() }.map(::conversaDe)
            lista = todas.filter { it.pai == null && it.id !in escondidas }.map { x -> if (!x.trabalhando && abertas[x.id]?.execucao != null) x.copy(trabalhando = true) else x }; erroLista = "" // a resposta que acabou de começar aqui pode não estar na leitura
            for (t in todas) abertas[t.id]?.let { it.titulo = t.titulo; it.pai = t.pai }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { erroLista = e.message ?: "Não consegui carregar as conversas." }
        finally { listaEm = System.nanoTime() / 1_000_000 }
    }
    private var listaEm = -60_000L // no relógio que não volta atrás quando o do aparelho é acertado
    /** De quanto em quanto tempo a lista é lida: com alguém trabalhando e com tudo parado. */
    internal var passos = 5_000L to 15_000L
    /** Chame enquanto a lista, a entrada ou a barra do computador estão à vista: quem trabalha aparece e some sem o dono tocar em nada. */
    suspend fun vigiarLista(): Unit = coroutineScope {
        launch { mv.respostas.collect { carregarLista() } } // a mensagem do fim de um agente chegou
        fun passou() = System.nanoTime() / 1_000_000 - listaEm
        if (passou() > 1000) carregarLista()
        while (true) {
            val passo = if (Ritmo.semUso.value) Ritmo.DEVAGAR else if (erroLista.isEmpty() && lista.orEmpty().any { it.ativa }) passos.first else passos.second
            val falta = passo - passou(); if (falta <= 0) carregarLista() else delay(minOf(falta, 1000)) // duas telas olhando, uma leitura só
        }
    }
    /** Na primeira vez que a Rami abre: a última conversa, se ela ainda trabalha ou foi usada há menos de meia hora. */
    fun aRetomar(): String? {
        if (jaRetomou || lista == null) return null
        jaRetomou = true
        return lista!!.find { it.id == prefs.getString("conversa.aberta", null) }?.takeIf { (it.ativa || System.currentTimeMillis() - it.quando < 30 * 60_000) && aberta("").texto.isBlank() }?.id
    }
    fun semRetomar() { jaRetomou = true }
    fun lembrarAberta(id: String?) { jaRetomou = true; prefs.edit { if (id == null) remove("conversa.aberta") else putString("conversa.aberta", id) } }
    suspend fun lerStatus() { try { status = http.api("GET", "/api/hermes/status").also { prefs.edit { putString("conversa.status", it.toString()) } } } catch (e: CancellationException) { throw e } catch (_: Exception) {} }

    /** Conversas que saíram da lista e ainda podem voltar: só vão ao servidor quando o prazo do Desfazer passa. */
    private val escondidas = HashSet<String>()
    fun esconder(id: String) { escondidas += id; lista = lista?.filter { it.id != id } }
    fun mostrarDeNovo(id: String) { if (escondidas.remove(id)) escopo.launch { carregarLista() } }
    suspend fun renomear(id: String, titulo: String) {
        http.api("PATCH", "/api/hermes/conversas/$id", objeto("titulo" to titulo))
        lista = lista?.map { if (it.id == id) it.copy(titulo = titulo) else it }; abertas[id]?.titulo = titulo
    }
    suspend fun apagar(id: String) {
        http.api("DELETE", "/api/hermes/conversas/$id")
        saindo.filter { it.conversa == id }.forEach { tirarDoCaderno(it.id) }
        abertas.remove(id)?.let { it.ditado?.soltar(); fechar(it); it.escrever(""); anexador.esquecer(id) }
        prefs.edit { remove("rascunho.conversa.$id"); remove("conversa.com.$id"); if (prefs.getString("conversa.aberta", null) == id) remove("conversa.aberta") }
        lista = lista?.filter { it.id != id }; aoApagar?.invoke(id)
    }

    /* ---------- modelo, esforço ---------- */
    var pref by mutableStateOf(prefs.getString("conversa.pref", null)?.let { runCatching { lerJson(it).obj() }.getOrNull() }); private set
    var opcoes by mutableStateOf(prefs.getString("conversa.opcoes", null)?.let { runCatching { lerJson(it).obj() }.getOrNull() }); private set
    private var prefVez = 0
    suspend fun lerPref() {
        val vez = prefVez
        try {
            val r = http.api("GET", "/api/hermes/preferencias")
            if (vez == prefVez) pref = r["preferencias"].obj() // uma escolha feita enquanto a lista carregava vale mais
            opcoes = r["opcoes"].obj()
            prefs.edit { putString("conversa.pref", pref.toString()); putString("conversa.opcoes", opcoes.toString()) }
        } catch (e: CancellationException) { throw e } catch (_: Exception) {}
    }
    /** quem: "rami" ou "claude" (nome antigo da preferência do Hermes). Devolve o erro, se houver. */
    suspend fun escolher(quem: String, vararg campos: Pair<String, String>): String? {
        val antes = pref; val vez = ++prefVez
        pref = (pref ?: objeto()).let { it.com(quem to (it[quem].obj() ?: objeto()).com(*campos)) }
        return try {
            val r = http.api("PUT", "/api/hermes/preferencias", objeto(quem to objeto(*campos)))
            if (vez == prefVez) { pref = r["preferencias"].obj() ?: pref; prefs.edit { putString("conversa.pref", pref.toString()) } }
            null
        } catch (e: CancellationException) { throw e } catch (e: Exception) { if (vez == prefVez) pref = antes; e.message ?: "Não consegui salvar a preferência." }
    }
    var lerAuto by mutableStateOf(prefs.getBoolean("conversa.lerVoz", true)); private set
    /** A velocidade da voz do aparelho, na leitura e na conversa por voz. */
    var ritmoDaVoz by mutableFloatStateOf(prefs.getFloat("voz.ritmo", 1.05f)); private set
    fun mudarRitmoDaVoz(v: Float) { ritmoDaVoz = v; prefs.edit { putFloat("voz.ritmo", v) } }
    /** Quem fala na conversa por voz: a voz da Rami, que o notebook gera, ou a do aparelho, como era antes. */
    var quemFala by mutableStateOf(QuemFala.entries.find { it.id == prefs.getString("voz.fala", null) } ?: QuemFala.RAMI); private set
    fun mudarQuemFala(q: QuemFala) { quemFala = q; prefs.edit { putString("voz.fala", q.id) } }
    /** Quem responde na conversa por voz. Ligada, papo leve e "vou olhar" ficam com o Sonnet, e todo o resto com o Opus (src/boca.js). Vale na fala seguinte, e só para a voz. */
    var bocaRapida by mutableStateOf(prefs.getBoolean("voz.boca", false)); private set
    fun mudarBocaRapida(v: Boolean) { bocaRapida = v; prefs.edit { putBoolean("voz.boca", v) } }
    /** A fala segue para a Rami já no começo de uma pausa, e a resposta vem vindo enquanto o fim não se confirma. */
    var adiantada by mutableStateOf(prefs.getBoolean("voz.adiantada", false)); private set
    fun mudarAdiantada(v: Boolean) { adiantada = v; prefs.edit { putBoolean("voz.adiantada", v) } }
    fun mudarLerAuto(v: Boolean) { lerAuto = v; prefs.edit { putBoolean("conversa.lerVoz", v) } }
    /** Com uma resposta andando: "agora" orienta o que ela faz; "depois" espera na fila. */
    var noMeio by mutableStateOf(prefs.getString("conversa.noMeio", "agora")!!); private set
    fun mudarNoMeio(v: String) { noMeio = v; prefs.edit { putString("conversa.noMeio", v) } }

    /* ---------- mensagens ---------- */
    suspend fun carregar(c: ConversaAberta, quieto: Boolean = false, nova: Execucao? = null) {
        if (c.id.isEmpty()) return
        val vez = ++c.pedidos; val fins = c.fins
        if (!quieto) c.carregando = true
        try {
            val r = http.api("GET", "/api/hermes/conversas/${c.id}/mensagens")
            var l = r["mensagens"].lista().orEmpty().mapNotNull { it.obj() }.mapIndexed { i, m -> mensagemDe(m, i) }
            if (vez < c.aplicado) return // uma leitura mais nova já chegou
            if (fins != c.fins) return // a resposta acabou enquanto esta vinha: ela pode nem conhecer a pergunta, e terminar() já pediu outra
            c.aplicado = vez
            val run = nova ?: c.execucao
            if (run != null) l = antesDaExecucao(l, run.com, run.inicio, run.desde, run.interno)
            c.turnos = comVistas(c, comOtimista(c, juntarTurnos(l)), run).map { t -> c.mudancas[t.id]?.let { t.copy(mudancas = it) } ?: t }
            if (run == null) c.viva = null
            c.custoTotal = r.num("custoTotal") ?: 0.0; c.novidade = r["conversa"].obj()?.longo("novidade") ?: 0
            c.arquivos = r["arquivos"].lista().orEmpty().mapNotNull { it.obj() }.map(::arquivoDe).associateBy { it.id }
            c.trabalhos = c.trabalhos + r["trabalhos"].lista().orEmpty().mapNotNull { it.obj() }.associateBy { it.id }
            r["conversa"].obj()?.let { v -> if (una && !c.mudandoModo) Permissao.entries.find { it.id == v.txt("modo") }?.let { c.permissao = it }; titular(c, v.txt("titulo")); c.pai = v.txt("pai").ifEmpty { null }; if (c.com == null && v.txt("com").isNotEmpty()) c.falarCom(v.txt("com"), false) }
            c.carregada = true; c.erro = ""
        } catch (e: CancellationException) { throw e }
        catch (e: ErroServidor) { if (e.status == 404) { lista = lista?.filter { it.id != c.id }; c.erro = "Esta conversa não existe mais." } else if (!quieto) c.erro = e.message!! }
        catch (e: Exception) { if (!quieto || !c.carregada) c.erro = e.message ?: "Não consegui carregar as mensagens desta conversa." }
        finally { c.carregando = false }
    }
    /** A mensagem que começou a resposta de agora aparece mesmo antes de o servidor gravá-la. */
    private fun comOtimista(c: ConversaAberta, l: List<Turno>): List<Turno> {
        val u = c.otimista ?: return l
        return if (l.any { it.dono && (it.em ?: Long.MAX_VALUE) >= u.em!! - 120_000 && mesmoInicio(it.texto, u.texto) }) l else l + u
    }
    /** Devolve ao histórico o que só este aparelho viu do fim de cada resposta. */
    private fun comVistas(c: ConversaAberta, l: List<Turno>, run: Execucao?): List<Turno> {
        if (c.vistas.isEmpty()) return l
        val out = l.toMutableList()
        for ((r, v) in c.vistas) {
            if (r === run || r.interno) continue
            val i = out.indexOfLast { it.dono && mesmoInicio(it.texto, r.inicio) && kotlin.math.abs((it.em ?: r.desde) - r.desde) < 120_000 }; if (i < 0) continue
            val x = out.getOrNull(i + 1)
            if (x == null || x.dono) { if (v.blocos.isNotEmpty() || v.erro.isNotEmpty() || v.aviso.isNotEmpty()) out.add(i + 1, v.copy(viva = false)) }
            else out[i + 1] = x.copy(blocos = if (v.blocos.any { it is BlocoConversa.Aprovar } || v.erro.isNotEmpty() || v.aviso.isNotEmpty()) fundir(x.blocos, v.blocos) else x.blocos, texto = if (v.texto.length > x.texto.length && (v.erro.isNotEmpty() || v.aviso.isNotEmpty())) v.texto else x.texto, erro = v.erro, aviso = v.aviso, podeRepetir = v.podeRepetir)
        }
        return out
    }
    private fun titular(c: ConversaAberta, t: String) { if (t.isEmpty()) return; c.titulo = t; lista = lista?.map { if (it.id == c.id && it.titulo != t) it.copy(titulo = t) else it } }

    /** Chame enquanto a conversa está à vista (repeatOnLifecycle): carrega, retoma e acompanha o que não vem no fluxo ao vivo. */
    suspend fun vigiar(c: ConversaAberta) {
        if (c.id.isEmpty()) return
        carregar(c, c.carregada); conferir(c)
        c.anexos.filter { it.estado == Anexo.Estado.ERRO || it.estado == Anexo.Estado.PARADO }.forEach { anexador.tentar(c, it) }
        // a notificação desta conversa chegou com ela na tela: lê na hora, sem esperar a volta
        coroutineScope { launch { mv.respostas.collect { if (it == c.id && c.execucao == null) conferir(c) } }; acompanharTela(c) }
    }
    private suspend fun acompanharTela(c: ConversaAberta) {
        var falhas = 0; var volta = 0
        while (true) {
            Ritmo.pausa(if (falhas == 0) 2500 else esperaDe(falhas + 1)); volta++
            try {
                if (!c.carregada) { carregar(c, true); conferir(c); if (!c.carregada) throw SemRede(null) }
                if (c.trabalhosVivos().isNotEmpty()) olharTrabalhos(c)
                olharSubs(c); olharOutraVoz(c)
                if (c.execucao == null && c.viva != null && !c.enviando) carregar(c, true) // terminou sem internet
                if (volta % 3 == 0 && c.execucao?.esperando == true) atualizarPedidos(c, c.execucao!!)
                if (volta % 3 == 0 && c.execucao == null && !c.enviando) conferir(c) // mensagem que chegou sem esta tela ter pedido
                falhas = 0
            } catch (e: CancellationException) { throw e } catch (_: Exception) { falhas++ }
        }
    }
    private suspend fun olharTrabalhos(c: ConversaAberta) {
        val antes = c.trabalhosVivos()
        val r = http.api("GET", "/api/hermes/conversas/${c.id}/trabalhos")
        c.trabalhos = c.trabalhos + r["trabalhos"].lista().orEmpty().mapNotNull { it.obj() }.associateBy { it.id }
        marcar(c)
        if (c.trabalhosVivos().size < antes.size) { conferir(c); if (c.execucao == null) carregar(c, true) }
    }
    /** Subagentes continuam depois que a resposta termina; quando todos entregam, o servidor continua a resposta sozinho. */
    private suspend fun olharSubs(c: ConversaAberta) {
        if (c.execucao != null) return
        val ult = c.turnos.lastOrNull(); val subs = c.subsVivos()
        val entregou = ult != null && ult.blocos.lastOrNull() is BlocoConversa.Sub && ult.id != c.subsVisto
        if (subs.isEmpty() && !entregou) return
        val r = http.api("GET", "/api/hermes/conversas/${c.id}/subagentes")
        if (r.txt("run_id").isNotEmpty()) { carregar(c, true); conferir(c); return }
        if (subs.map { it.deleg }.distinct().size > r["abertas"].lista().orEmpty().size) carregar(c, true) else if (subs.isEmpty()) c.subsVisto = ult!!.id
    }
    /** Mensagem para a voz que está livre enquanto a outra trabalha: fica na faixa até terminar e então entra na conversa. */
    fun outraVozLivre(c: ConversaAberta, run: String) = c.execucao != null && vozDe(c, run) != c.execucao!!.com
    private suspend fun olharOutraVoz(c: ConversaAberta) {
        for (x in c.fila.filter { outraVozLivre(c, it.run) }) {
            val s = http.api("GET", "/api/hermes/execucoes/${x.run}").txt("status").lowercase()
            if (s !in TERMINAIS) continue
            carregar(c, true); c.fila = c.fila.filter { it.run != x.run }
            if (s == "failed") c.recado = Recado("A resposta falhou. Mande de novo.")
        }
    }
    fun vozDe(c: ConversaAberta, run: String) = if (una) (if (c.pai != null) HERMES else RAMI) else if (run.startsWith("run_rami_")) RAMI else HERMES

    /** O que está rodando e o que está na fila nesta conversa, segundo o servidor. É o que faz a resposta voltar depois de fechar o app. */
    suspend fun conferir(c: ConversaAberta) {
        if (c.id.isEmpty() || c.conferindo) return
        c.conferindo = true
        try {
            val r = http.api("GET", "/api/hermes/conversas/${c.id}/execucoes"); val l = r["execucoes"].lista().orEmpty().mapNotNull { it.obj() }
            val andando = l.filter { it.txt("status") != "queued" }
            val ativa = andando.find { it.txt("run_id") == c.execucao?.id } ?: andando.firstOrNull()
            fun paralela(x: JsonObject) = x.txt("status") != "queued" && vozDe(c, x.txt("run_id")) != vozDe(c, ativa!!.txt("run_id"))
            val locais = c.fila
            c.fila = l.filter { x -> x !== ativa && (x.txt("status") == "queued" || paralela(x)) && !x.sim("interno") }.map { x ->
                val q = locais.find { it.run == x.txt("run_id") }; NaFila(x.txt("run_id"), q?.texto ?: x.txt("texto"), q?.saindo == true)
            }
            if (ativa != null && c.execucao?.id != ativa.txt("run_id")) {
                val id = ativa.txt("run_id"); val texto = locais.find { it.run == id }?.texto ?: ativa.txt("texto"); val criado = ativa.longo("criado").takeIf { it > 0 } ?: System.currentTimeMillis()
                c.otimista = if (ativa.sim("interno") || texto.isEmpty()) null else Turno("u-$id", "dono", vozDe(c, id), texto, em = criado)
                val run = Execucao(id, vozDe(c, id), criado, texto, ativa.sim("interno"), ativa.txt("modo") == "yolo", false, ativa.sim("noticia"))
                carregar(c, true, run); comecar(c, run)
            }
            // mensagem que esta tela não acompanhou: a Rami contou o fim de um agente, ou o dono falou por outro aparelho
            if (ativa == null && c.execucao == null && c.carregada && r.longo("novidade") > c.novidade) carregar(c, true)
            if (ativa?.txt("status") == "waiting_for_approval") c.execucao?.let { atualizarPedidos(c, it) }
            // agente que começou, voltou a trabalhar ou pediu algo sem passar por esta tela (outro aparelho, a própria Rami)
            r["agentes"].obj()?.let { a -> if (una && (a.longo("rodando") + a.longo("fila") != c.agentesVivos().size.toLong() || r.sim("precisa") && c.agentesPedindo().isEmpty() && c.execucao == null)) olharTrabalhos(c) }
            marcar(c)
        } catch (e: CancellationException) { throw e } catch (_: Exception) { /* sem conexão: de novo quando o app voltar */ }
        finally { c.conferindo = false }
    }
    /** O que esta tela já sabe vale na hora também para a lista e para a barra. */
    private fun marcar(c: ConversaAberta) {
        val run = c.execucao; val ag = c.agentesVivos(); val fila = ag.count { it.txt("estado") == "fila" }
        lista = lista?.map { if (it.id != c.id) it else if (!una || !c.carregada) it.copy(trabalhando = run != null) else it.copy(trabalhando = run != null, agentes = ag.size - fila, naFila = fila, precisa = run?.esperando == true && !run.yolo || c.agentesPedindo().isNotEmpty()) }
    }
    /* ---------- ditado ---------- */
    /** O botão do microfone: começa, para, ou continua o que ainda não terminou. Um microfone por vez. */
    fun ditar(c: ConversaAberta) {
        val d = c.ditado
        if (d?.fase == Ditado.Fase.OUVINDO) { d.parar(); return }
        if (c.enviando) return
        gravador.parar(); leitor.parar(); tocador.parar(); for (x in abertas.values) x.ditado?.parar()
        if (d != null) d.continuar() else Ditado(this, c).comecar()
    }

    /** Abre a conversa por voz. Quem chama já tem a permissão do microfone. */
    fun conversarPorVoz(c: ConversaAberta) {
        porVoz?.let { if (it.c === c) return it.continuar() else it.sair() }
        if (c.enviando) return
        semRascunho = false
        gravador.parar(); leitor.parar(); tocador.parar(); for (x in abertas.values) x.ditado?.soltar(); vozAnterior?.largar()
        ConversaPorVoz(this, c).also { it.junto = mesa.juntoDaVoz; mesa.juntoDaVoz = null; porVoz = it; vozAnterior = it }.abrir()
    }

    /* ---------- enviar ---------- */
    /** Cria a conversa no servidor e leva para ela o rascunho, os anexos e as escolhas. */
    private suspend fun criar(velha: ConversaAberta, x: Envio): ConversaAberta {
        val r = http.api("POST", "/api/hermes/conversas", objeto("envio" to x.id), envio = true) // com o nome da mensagem, repetir devolve a mesma conversa
        trocarNoCaderno(x.id) { it.copy(conversa = r.txt("id"), gaveta = "") }
        val c = aberta(r.txt("id"))
        c.titulo = r.txt("titulo").ifEmpty { "Nova conversa" }; c.carregada = true
        porVoz?.takeIf { it.c === velha }?.passarPara(c); c.escrever(velha.texto); velha.escrever(""); c.permissao = velha.permissao; velha.permissao = Permissao.INTELIGENTE
        velha.com?.let { c.falarCom(it) }; velha.esquecerVoz() // a próxima conversa nova volta à Rami
        c.anexos = velha.anexos; velha.anexos = emptyList(); anexador.guardar(velha); anexador.guardar(c)
        lista = listOf(Conversa(c.id, c.titulo, System.currentTimeMillis())) + lista.orEmpty().filter { it.id != c.id }
        return c
    }

    /** Muda a permissão da conversa e dos agentes dela, na hora. Conversa que ainda não existe: vale quando for criada. */
    fun mudarPermissao(c: ConversaAberta, p: Permissao) {
        val antes = c.permissao; if (p == antes) return
        c.permissao = p; if (!una || c.id.isEmpty()) return
        c.mudandoModo = true
        escopo.launch {
            try { gravarModo(c.id, p); c.recado = Recado(if (p == Permissao.YOLO) "YOLO ligado nesta conversa, até você desligar." else "Permissão: ${p.nome}. Já vale para os agentes.", false); if (c.trabalhosVivos().isNotEmpty()) olharTrabalhos(c) }
            catch (e: CancellationException) { throw e } catch (e: Exception) { c.permissao = antes; c.recado = Recado(e.message ?: "Não consegui mudar a permissão.") }
            finally { c.mudandoModo = false }
        }
    }
    private suspend fun gravarModo(id: String, p: Permissao) { http.api("PUT", "/api/hermes/conversas/$id/modo", objeto("modo" to p.id, "confirmarYolo" to if (p == Permissao.YOLO) true else null)) }

    /* A mensagem em que ele tocou em Enviar está sempre em algum lugar: na caixa, no caderno (saindo, no disco) ou no servidor. Do toque em diante ela é do caderno, e só sai de lá quando o
       servidor confirma, quando ele a tira, ou quando o servidor recusa e ela volta para a caixa. Repetir é seguro: vai sempre com o mesmo nome, e o servidor não a entrega duas vezes. */
    /** O que ele mandou e o servidor ainda não confirmou, de todas as conversas. */
    var saindo by mutableStateOf<List<Envio>>(emptyList()); internal set
    private val insistindo = HashMap<String, Job>()
    /** Algo mudou (a rede voltou, o app voltou): quem espera tenta agora. */
    private val acorda = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private fun envio(id: String) = saindo.find { it.id == id }
    private fun anotar(l: List<Envio>) { saindo = l; prefs.edit { if (l.isEmpty()) remove("conversa.saindo") else putString("conversa.saindo", kotlinx.serialization.json.JsonArray(l.map { it.json() }).toString()) } }
    private fun trocarNoCaderno(id: String, f: (Envio) -> Envio): Envio? { anotar(saindo.map { if (it.id == id) f(it) else it }); return envio(id) }
    private fun tirarDoCaderno(id: String) { if (envio(id) != null) anotar(saindo.filter { it.id != id }); insistindo.remove(id) }
    /** Espera o que foi anotado chegar ao disco. */
    private suspend fun noDisco() = withContext(Dispatchers.IO) { prefs.edit().commit() }

    /** Manda o que está na barra. repetir = reenvia esta mensagem, sem mexer no rascunho; solto = manda este texto, idem. voz = ele falou e vai ouvir a resposta. depois traz a conversa (a nova, se ela nasceu agora) e o erro, se houve: com erro e a mensagem ainda em saindo, ela continua tentando sozinha. */
    fun enviar(conversa: ConversaAberta, repetir: String? = null, solto: String? = null, /** entra no meio desta resposta, seja qual for o ajuste */ meio: String = "", voz: Boolean = false, /** entrou pela caixa única: o servidor escolhe a conversa, e aoCriar diz qual */ pelaPorta: Boolean = false, /** o que ele apontou e fez com a mão na Mesa; vai junto da fala */ mesa: JsonObject? = null, /** interrompida: até onde ele ouviu a resposta de antes */ ouviu: String = "", /** e o que já estava pronto e ele não ouviu */ perdeu: String = "", /** a conversa que está na tela quando a caixa não é dela: é para lá que a fala vai se o carteiro não responder */ aberta: String = "", depois: (ConversaAberta, Exception?) -> Unit = { _, _ -> }, aoCriar: (String) -> Unit = {}) {
        if (conversa.enviando) return // toque duplo
        val daCaixa = repetir == null && solto == null
        leitor.parar(); if (daCaixa) conversa.ditado?.soltar()
        fun recusar(m: String) { conversa.recado = Recado(m); depois(conversa, IllegalStateException(m)) }
        if (conversa.saindo != null) return recusar("A mensagem de antes ainda não saiu.")
        val bruto = repetir?.let(::semMarcadores) ?: solto ?: conversa.texto; val texto = bruto.trim()
        if (texto.length > 100_000) return recusar("A mensagem ultrapassa 100 mil caracteres.")
        val anexos = if (daCaixa) conversa.anexos else emptyList()
        if (anexos.any { it.estado == Anexo.Estado.ENVIANDO }) return recusar("Aguarde os anexos terminarem de enviar.")
        if (texto.isEmpty() && anexos.isEmpty() && repetir.isNullOrBlank()) return
        conversa.enviando = true; conversa.envios++; conversa.recado = null
        // permissão escolhida antes de a conversa existir, ou anexo, é conversa nova de propósito
        val x = Envio(Envio.nome(), conversa.id, if (conversa.id.isEmpty()) conversa.guarda else "", bruto, anexos, repetir?.let(::arquivosDo).orEmpty(), repetir != null, !daCaixa, voz, pelaPorta && porta.ligada && una && repetir == null && anexos.isEmpty() && (conversa.id.isNotEmpty() || conversa.permissao == Permissao.INTELIGENTE), aberta, mesa,
            if (conversa.id.isEmpty() && conversa.permissao != Permissao.INTELIGENTE) conversa.permissao.id else "", meio, ouviu = ouviu, perdeu = perdeu, boca = voz && bocaRapida, em = System.currentTimeMillis(), indo = true)
        anotar(saindo + x) // primeiro o caderno, depois a caixa: em nenhum instante ela falta nos dois
        if (daCaixa) { conversa.escrever(""); conversa.anexos = emptyList(); anexador.guardar(conversa) }
        escopo.launch {
            noDisco(); val (c, erro) = tentar(conversa, x.id, aoCriar); if (envio(x.id) != null) insistir(x.id)
            depois(c, erro)
        }
    }
    /** Uma ida. Devolve onde a mensagem ficou e o erro, se houve; ela sai do caderno se chegou ou se voltou para a caixa. */
    private suspend fun tentar(conversa: ConversaAberta, id: String, aoCriar: (String) -> Unit): Pair<ConversaAberta, Exception?> {
        var c = conversa; conversa.enviando = true
        try {
            var x = envio(id) ?: return c to null
            if (!x.indo && !x.porta) jaChegou(x)?.let { onde -> c = estavaLa(conversa, id, onde, aoCriar); return c to null }
            val d = if (x.porta && una && (porta.ligada || !x.indo)) irPelaPorta(c, x, aoCriar) else null
            if (d != null) c = d else {
                if (c.id.isEmpty()) { if (!x.indo && x.modo.isNotEmpty()) c.permissao = Permissao.entries.find { it.id == x.modo } ?: c.permissao; c = criar(c, x).also { it.enviando = true }; aoCriar(c.id); x = envio(id) ?: return c to null }
                if (x.modo.isNotEmpty() && una) { gravarModo(c.id, Permissao.entries.first { it.id == x.modo }); x = trocarNoCaderno(id) { it.copy(modo = "") } ?: return c to null }
                for (a in x.anexos) if (a.id == null) { val pronto = anexador.subir(c.id, a); x = trocarNoCaderno(id) { e -> e.copy(anexos = e.anexos.map { if (it.local == a.local) pronto else it }) } ?: return c to null }
                if (!x.indo && c.execucao == null) conferir(c) // o app abriu agora: ela pode ter de esperar na fila de uma resposta que esta tela ainda não conhece
                mandar(c, x)
            }
            tirarDoCaderno(id)
            return c to null
        } catch (e: CancellationException) { throw e } catch (e: Exception) { return c to naoFoi(c, id, e) }
        finally { conversa.enviando = false; c.enviando = false }
    }
    /** Não deu. Sem saber se chegou, ela fica no caderno; recusada, volta para a caixa com os anexos. */
    private fun naoFoi(c: ConversaAberta, id: String, e: Exception): Exception? {
        val x = envio(id) ?: return e; val s = (e as? ErroServidor)?.status ?: 0; val codigo = (e as? ErroServidor)?.codigo.orEmpty()
        if (codigo == "desistiu") { tirarDoCaderno(id); return null }
        val espera = e is SemRede || e is SemSessao || codigo == "incerta" || s >= 500 && codigo.startsWith("http_") // só o caminho falhou (túnel, notebook reiniciando)
        if (espera || s >= 500) { trocarNoCaderno(id) { it.copy(indo = false, semRede = espera && codigo != "incerta", parada = !espera, motivo = if (espera) "" else e.message.orEmpty()) }; return e }
        tirarDoCaderno(id); devolver(c, x, e.message.orEmpty()); c.recado = Recado(e.message ?: "Não consegui enviar a mensagem."); return e
    }
    private fun devolver(c: ConversaAberta, x: Envio, erro: String = "") {
        if (!x.repetida) c.escrever(juntar(x.texto, c.texto))
        if (x.anexos.isNotEmpty()) { c.anexos = x.anexos.map { if (it.id == null && erro.isNotEmpty()) it.copy(estado = Anexo.Estado.ERRO, erro = erro) else it } + c.anexos; anexador.guardar(c) }
    }

    /** Pergunta ao servidor pela mensagem. Nulo: não chegou, ou ele não sabe dizer (e repetir com o mesmo nome resolve). Vazio: chegou, sem conversa ainda (a dúvida da caixa única). */
    private suspend fun jaChegou(x: Envio): String? = try {
        val r = http.api("GET", "/api/hermes/envios/${x.id}", envio = true); if (r.txt("estado") == "recebida") r.txt("conversa").ifEmpty { x.conversa } else null
    } catch (e: ErroServidor) { if (e.status == 404) x.conversa.takeIf { it.isNotEmpty() && pareceQueChegou(x) } else throw e } // o servidor de antes não conhece o nome: compara o texto
    private suspend fun pareceQueChegou(x: Envio): Boolean {
        val t = compacta(x.completo); fun mesma(y: String, em: Long) = compacta(y) == t && em > x.em - 120_000
        return http.api("GET", "/api/hermes/conversas/${x.conversa}/execucoes")["execucoes"].lista().orEmpty().any { it.obj()?.let { r -> mesma(r.txt("texto"), r.longo("criado")) } == true } ||
            http.api("GET", "/api/hermes/conversas/${x.conversa}/mensagens")["mensagens"].lista().orEmpty().mapNotNull { it.obj() }.mapIndexed { i, m -> mensagemDe(m, i) }.let(::juntarTurnos).any { it.dono && mesma(it.texto, it.em ?: 0) }
    }
    /** Só a resposta se perdeu: a conversa mostra o que o servidor já tem, e nada vai de novo. */
    private suspend fun estavaLa(c: ConversaAberta, id: String, onde: String, aoCriar: (String) -> Unit): ConversaAberta {
        val x = envio(id); val d = if (onde.isEmpty() || onde == c.id) c else aberta(onde)
        if (onde.isEmpty()) porta.ler() else { carregar(d, d.carregada); conferir(d) }
        tirarDoCaderno(id); x?.let { anexador.enviados(d, it.anexos) }; if (d !== c) aoCriar(d.id); escopo.launch { carregarLista() }; return d
    }

    /** Ao abrir o app: o que ficou no caderno volta para a tela e segue tentando. */
    private fun retomarEnvios() {
        if (saindo.isEmpty()) {
            var l = prefs.getString("conversa.saindo", null)?.let { runCatching { lerJson(it).lista() }.getOrNull() }.orEmpty().mapNotNull { it.obj()?.let { o -> Envio.de(o, anexador.pasta) } }
            // a versão de antes guardava só o texto, sem nome e sem dizer desde quando: espera o toque dele
            val velhas = prefs.all.keys.filter { it.startsWith("novo.guardada.") }; val agora = System.currentTimeMillis()
            for (k in velhas) { val g = k.removePrefix("novo.guardada."); val t = prefs.getString(k, null).orEmpty(); val nova = g.isEmpty() || g == "mesa"; if (t.isNotBlank() && l.none { it.guarda == g }) l = l + Envio(Envio.nome(), if (nova) "" else g, if (nova) g else "", t, em = agora, toque = agora - VAI_SOZINHA - 1000, parada = true) }
            // gaveta de uma coluna que não volta mais: ela aparece no chat novo
            l = l.map { x -> if (x.conversa.isEmpty() && x.gaveta !in setOf("", "mesa") && l.none { it.guarda.isEmpty() }) x.copy(gaveta = "") else x }
            if (l.isNotEmpty() || velhas.isNotEmpty()) { anotar(l); prefs.edit { velhas.forEach { remove(it) } } }
        }
        for (x in saindo) insistir(x.id, true)
    }
    /** Tenta até chegar. A que passou da idade para e espera o toque dele, mas ainda pergunta: se já tinha chegado, some da espera. */
    private fun insistir(id: String, ja: Boolean = false) {
        if (insistindo[id]?.isActive == true) return
        insistindo[id] = escopo.launch {
            var n = 0; val parada = envio(id)?.parada == true
            while (true) {
                if (!ja || n > 0) { n = if (withTimeoutOrNull(esperaDe(n + 1)) { acorda.first() } == null) n + 1 else 1 } else n++
                var x = envio(id) ?: break; val c = aberta(x.conversa, x.gaveta); if (c.enviando) continue
                if (x.parada && !x.velha() && !parada) break
                if (x.parada || x.velha()) {
                    if (!x.parada) x = trocarNoCaderno(id) { it.copy(parada = true, indo = false, semRede = false) } ?: break
                    val onde = try { if (status == null) lerStatus(); jaChegou(x) } catch (e: CancellationException) { throw e } catch (_: Exception) { continue }
                    if (onde != null) { val d = estavaLa(c, id, onde) { c.foiPara = it }; porVoz?.saiu(c, d, x, null) } else porVoz?.saiu(c, c, x, IllegalStateException("O que você disse não foi enviado."))
                    break
                }
                if (status == null) lerStatus()
                val (d, erro) = tentar(c, id) { c.foiPara = it }
                if (envio(id)?.parada != false) { porVoz?.saiu(c, d, x, erro); break }
            }
        }
    }
    /** Ele tocou em Tentar: a idade volta ao zero e ela vai agora. */
    fun mandarDeNovo(c: ConversaAberta) {
        val x = c.saindo ?: return; if (c.enviando) return
        trocarNoCaderno(x.id) { it.copy(parada = false, motivo = "", toque = System.currentTimeMillis()) }; insistindo.remove(x.id)?.cancel(); insistir(x.id, true)
    }
    /** Ele não quer mais que ela vá: o texto volta para a caixa. Só quando o servidor garante que não chegou, e aí ele também a recusa se ainda vier atrasada. */
    fun desistirDoEnvio(c: ConversaAberta, depois: () -> Unit = {}) {
        val x = c.saindo ?: return; if (c.enviando) return
        insistindo.remove(x.id)?.cancel(); c.enviando = true
        escopo.launch {
            var e = false
            try {
                val r = try { http.api("POST", "/api/hermes/envios/${x.id}/desistir", objeto(), envio = true) } catch (e: ErroServidor) { if (e.status != 404) throw e; objeto("estado" to if (jaChegou(x) != null) "recebida" else "nao") }
                when (r.txt("estado")) {
                    "recebida" -> { estavaLa(c, x.id, r.txt("conversa").ifEmpty { x.conversa }) { c.foiPara = it }; c.recado = Recado("Ela já tinha chegado.", false) }
                    "indo" -> { c.recado = Recado("Ainda não sei se ela chegou. Vou conferir."); e = true }
                    else -> { tirarDoCaderno(x.id); devolver(c, x); depois() }
                }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { e = true; c.recado = Recado("Sem conexão. Dá para tirar quando ela voltar.") }
            finally { c.enviando = false }
            if (e) insistir(x.id)
        }
    }
    /** A fala vai ao servidor sem conversa e volta com ela. Devolve a conversa em que ficou (a mesma, se é dúvida); nulo = a caixa está desligada. */
    private suspend fun irPelaPorta(c: ConversaAberta, x: Envio, aoIr: (String) -> Unit): ConversaAberta? {
        val texto = x.texto.trim(); val desde = System.currentTimeMillis(); val mostra = x.indo && c.id.isNotEmpty() && c.execucao == null && c.fila.isEmpty()
        if (mostra) { assentar(c); c.otimista = Turno("u-$desde", "dono", RAMI, texto, em = desde); c.turnos = c.turnos + c.otimista!! }
        fun tirar() { if (mostra) { c.turnos = c.turnos.filter { it.id != "u-$desde" }; if (c.otimista?.id == "u-$desde") c.otimista = null } }
        val f = try { porta.entrar(x.id, texto, c.id.ifEmpty { x.aberta }, x.voz, x.mesa) } catch (e: Exception) { tirar(); throw e }
        if (f == null) { tirar(); return null }
        val para = f.conversa ?: run { tirar(); return c } // dúvida: a fala está guardada no servidor
        val d = if (para.id == c.id) c else { tirar(); aberta(para.id) }
        chegou(d, f, desde); if (d !== c) aoIr(d.id)
        return d
    }
    /** A fala chegou a esta conversa: a pergunta e a resposta aparecem já, e o resto do histórico vem com a tela (vigiar). */
    private fun chegou(d: ConversaAberta, f: FalaDaPorta, desde: Long) {
        val para = f.conversa!!; d.titulo = para.titulo; if (f.nova) d.carregada = true
        lista = listOf((lista?.find { it.id == d.id } ?: Conversa(d.id, para.titulo, desde)).copy(quando = desde, titulo = para.titulo)) + lista.orEmpty().filter { it.id != d.id }
        if (f.run.isEmpty() || d.execucao?.id == f.run || d.fila.any { it.run == f.run }) return
        if (d.execucao != null || d.fila.isNotEmpty()) { d.fila = d.fila + NaFila(f.run, f.texto); return }
        if (d.otimista == null || !mesmoInicio(d.otimista!!.texto, f.texto)) { assentar(d); d.otimista = Turno("u-$desde", "dono", RAMI, f.texto, em = desde); d.turnos = d.turnos + d.otimista!! }
        comecar(d, Execucao(f.run, RAMI, desde, f.texto, false, d.permissao == Permissao.YOLO, false)); marcar(d)
    }
    /** Ele respondeu a uma dúvida ou trocou o assunto. A conversa de onde a fala saiu relê o histórico: lá ela não aparece mais. */
    internal fun levou(f: FalaDaPorta, de: String?) {
        val para = f.conversa ?: return; if (f.espera) return
        val antes = de?.takeIf { it != para.id }?.let { abertas[it] }
        if (antes != null) { antes.fila = antes.fila.filter { it.texto != f.texto }; if (antes.execucao?.inicio == f.texto) { fechar(antes); antes.viva = null }; antes.otimista = null; antes.vistas.removeAll { it.first.inicio == f.texto }; antes.turnos = antes.turnos.filter { !(it.dono && mesmoInicio(it.texto, f.texto) && kotlin.math.abs((it.em ?: 0) - f.em) < 120_000) }; escopo.launch { carregar(antes, true) } }
        val d = aberta(para.id); d.novidade = 0
        if (de == null) chegou(d, f, System.currentTimeMillis()) else escopo.launch { carregar(d, d.carregada); conferir(d) }
        escopo.launch { carregarLista() }
    }
    /** O texto escrito na Hoje. O que já esperava na barra (rascunho, voz gravada) não vai junto: só sai quando o dono tocar em Enviar. */
    fun enviarDaHoje(texto: String, aoCriar: (String) -> Unit) { val e = aberta(""); if (e.saindo != null || e.enviando) e.escrever(juntar(e.texto, texto)) else enviar(e, solto = texto, aoCriar = aoCriar) }
    private suspend fun mandar(c: ConversaAberta, x: Envio) {
        val texto = x.texto.trim(); val ids = x.ids; val desde = System.currentTimeMillis(); val prontos = x.anexos
        val para = if (ids.isNotEmpty() && !una) HERMES else c.voz // no jeito antigo a Rami não abre arquivos
        val run = c.execucao; val permissao = c.permissao
        // de volta de uma queda, só orienta a mesma resposta que já tinha tentado orientar: o servidor sabe o que houve lá
        if (run != null && !run.parando && run.com == para && texto.isNotEmpty() && ids.isEmpty() && (x.meio == run.id || x.indo && noMeio == "agora")) {
            trocarNoCaderno(x.id) { it.copy(meio = run.id) }; noDisco()
            try {
                val r = http.api("POST", "/api/hermes/execucoes/${run.id}/orientar", daVoz(objeto("texto" to texto, "id" to x.id).let { if (x.ouviu.isEmpty()) it else it.com("ouviu" to x.ouviu) }, x.perdeu, x.boca).let { if (x.boca) it.com("voz" to true).let { o -> if (x.mesa != null) o.com("mesa" to x.mesa) else o } else it }, envio = true)
                if (acenou(c, x, r)) return
                run.blocos = run.blocos + BlocoConversa.Voce(texto); publicar(c, run); return
            } catch (e: ErroServidor) { if (e.codigo != "nao_orientavel") throw e } // terminou nesse instante: vai para a fila
        }
        if (permissao == Permissao.YOLO && !una) c.permissao = Permissao.INTELIGENTE
        val ocupado = run != null || c.fila.isNotEmpty(); val completo = x.completo; val antes = c.turnos
        c.arquivos = c.arquivos + prontos.mapNotNull { it.meta }.associateBy { it.id }
        fun mostrar() {
            assentar(c)
            if (x.repetida) { c.turnos = c.turnos.filter { !(it.erro.isNotEmpty() && it.podeRepetir) }; c.vistas.removeAll { it.second.podeRepetir } }
            c.otimista = Turno("u-$desde", "dono", if (temRami) para else null, completo, em = desde); c.turnos = c.turnos + c.otimista!!
        }
        if (!ocupado && x.indo) mostrar() // na volta de uma queda ela já está na tela, com o estado dela
        porta.passou(c.id); if (x.voz) largando?.join()
        val r = try {
            http.api("POST", "/api/hermes/conversas/${c.id}/enviar", (if (una) objeto("texto" to texto, "modoDaConversa" to true) else objeto("texto" to texto, "modo" to permissao.id, "confirmarYolo" to if (permissao == Permissao.YOLO) true else null)).com("id" to x.id).let { if (ids.isEmpty()) it.com("para" to para) else it.com("anexos" to ids) }.let { if (x.voz) it.com("voz" to true) else it }.let { if (x.ouviu.isEmpty()) it else it.com("ouviu" to x.ouviu) }.let { if (x.mesa != null) it.com("mesa" to x.mesa) else it }.let { daVoz(it, x.perdeu, x.boca) }, envio = true)
        } catch (e: Exception) {
            if (!ocupado && x.indo) { c.turnos = antes; c.otimista = null }
            if (permissao == Permissao.YOLO) c.permissao = permissao
            throw e
        }
        val id = r.txt("run_id"); anexador.enviados(c, prontos)
        if (r.sim("repetida")) { carregar(c, true); conferir(c); return } // já estava lá: só a resposta tinha se perdido
        if (acenou(c, x, r)) return
        if (c.execucao?.id == id || c.fila.any { it.run == id }) return // conferir() chegou antes
        if (ocupado && c.execucao != null || c.fila.isNotEmpty()) { c.fila = c.fila + NaFila(id, completo); return }
        if (ocupado) { conferir(c); return }
        if (!x.indo) mostrar()
        if (c.titulo == "Nova conversa") titular(c, compacta(texto.ifEmpty { if (prontos.all { it.tipo.startsWith("audio/") }) "Mensagem de voz" else prontos.first().nome }).take(60))
        lista = lista?.let { l -> l.find { it.id == c.id }?.let { x -> listOf(x.copy(quando = desde, titulo = c.titulo)) + (l - x) } ?: l }
        comecar(c, Execucao(id, vozDe(c, id), desde, completo, false, permissao == Permissao.YOLO, prontos.any { it.voz }).also { it.quem = r.txt("quem") }); marcar(c)
    }
    /* ---------- boca rápida (src/boca.js) ---------- */
    private fun daVoz(o: JsonObject, perdeu: String, boca: Boolean) = o.let { if (perdeu.isEmpty()) it else it.com("perdeu" to perdeu) }.let { if (boca) it.com("boca" to true) else it }
    /** O Opus trabalha, e a fala era só um "tá fazendo?" ou um comentário: o Sonnet já respondeu, e a resposta que anda não foi tocada. */
    private fun acenou(c: ConversaAberta, x: Envio, r: JsonObject): Boolean {
        val d = r["boca"].obj() ?: return false; val em = System.currentTimeMillis()
        c.turnos = c.turnos.filter { it.id != "u-${x.em}" } + Turno("u-${x.em}", "dono", RAMI, x.completo, em = x.em) + Turno("boca-$em", "hermes", RAMI, d.txt("texto"), em = em, quem = d.txt("quem")); porVoz?.acenou(c, d.txt("texto")); return true
    }
    /** A fala inteira, com ela ocupada, é só um aceno? Na dúvida ou sem resposta a tempo, não. */
    internal suspend fun acena(c: ConversaAberta, texto: String, mesa: JsonObject?): Boolean = try { withTimeoutOrNull(2500) { http.api("POST", "/api/hermes/conversas/${c.id}/acena", objeto("texto" to texto).let { if (mesa != null) it.com("mesa" to mesa) else it }) }?.sim("acena") == true } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
    /* ---------- rascunho da conversa por voz (src/rascunho.js) ---------- */
    /** A fala dele que já foi para a Rami, com o fim ainda por confirmar. Nada aparece na tela, nada tem efeito e nada é dito até firmar(). */
    /** O servidor é o de antes: não conhece rascunho, e a fala vai só no fim, como sempre foi. Pergunta de novo a cada conversa por voz. */
    internal var semRascunho = false
    internal class Rascunho(val texto: String) { var run: Execucao? = null; var largado = false; var job: Job? = null }
    internal fun rascunhar(c: ConversaAberta, texto: String, ouviu: String, mesa: JsonObject?, perdeu: String = ""): Rascunho {
        val r = Rascunho(texto); val desde = System.currentTimeMillis()
        r.job = escopo.launch {
            largando?.join(); if (r.largado) return@launch
            try {
                val o = http.api("POST", "/api/hermes/conversas/${c.id}/rascunho", daVoz(objeto("texto" to texto, "modoDaConversa" to true, "para" to c.voz, "voz" to true, "ouviu" to ouviu).let { if (mesa != null) it.com("mesa" to mesa) else it }, perdeu, bocaRapida), umaVez = true); val id = o.txt("run_id")
                val run = Execucao(id, vozDe(c, id), desde, texto, false, c.permissao == Permissao.YOLO, false).also { it.oculta = true; it.quem = o.txt("quem") }; r.run = run
                if (r.largado) soltar(run) else acompanhar(c, run, false)
            } catch (e: CancellationException) { throw e } catch (e: ErroServidor) { if (e.status == 404) semRascunho = true } catch (_: Exception) {} // não coube ou não chegou: a fala vai do jeito comum, quando ele terminar
        }
        return r
    }
    /** A fala seguinte espera a anterior sair do caminho: senão ela entraria na fila atrás de uma resposta que ninguém quer. */
    private var largando: Job? = null
    private suspend fun soltar(run: Execucao) { fecharRun(run); runCatching { http.api("POST", "/api/hermes/execucoes/${run.id}/largar", objeto()) } }
    /** Ele continuou a frase. O servidor larga sozinho em segundos se este aviso não chegar. */
    internal fun largar(r: Rascunho) { r.largado = true; val run = r.run; largando = if (run != null) escopo.launch { soltar(run) } else r.job }
    /** Ele terminou mesmo: a pergunta aparece e a resposta continua de onde estava. Do mesmo jeito que em enviar(), a fala passa pelo caderno e leva nome: se a confirmação se perder ou o rascunho não valer mais, ela vai do jeito comum, uma vez só. */
    internal fun firmar(c: ConversaAberta, r: Rascunho, ouviu: String, mesa: JsonObject?, perdeu: String = "", depois: (ConversaAberta, Exception?) -> Unit) {
        c.enviando = true; c.envios++; c.recado = null
        val x = Envio(Envio.nome(), c.id, "", c.texto, voz = true, ouviu = ouviu, perdeu = perdeu, boca = bocaRapida, mesa = mesa, em = System.currentTimeMillis(), indo = true); anotar(saindo + x); c.escrever("")
        escopo.launch {
            launch { noDisco() }; r.job?.join(); val run = r.run; var caiu: Exception? = null
            if (run != null) try {
                http.api("POST", "/api/hermes/execucoes/${run.id}/firmar", objeto("id" to x.id), envio = true)
                adotar(c, run); tirarDoCaderno(x.id); c.enviando = false; return@launch depois(c, null)
            } catch (e: CancellationException) { throw e } catch (e: ErroServidor) { if (e.status >= 500) caiu = e } catch (e: Exception) { caiu = e }
            run?.let(::fecharRun)
            val (d, erro) = caiu?.let { c.enviando = false; c to naoFoi(c, x.id, it) } ?: tentar(c, x.id) { id -> c.foiPara = id }
            if (envio(x.id) != null) insistir(x.id); depois(d, erro)
        }
    }
    private fun adotar(c: ConversaAberta, run: Execucao) {
        assentar(c); c.otimista = Turno("u-${run.desde}", "dono", if (temRami) RAMI else null, run.inicio, em = run.desde); c.turnos = c.turnos + c.otimista!!; porta.passou(c.id)
        if (c.titulo == "Nova conversa") titular(c, compacta(run.inicio).take(60))
        lista = lista?.let { l -> l.find { it.id == c.id }?.let { x -> listOf(x.copy(quando = run.desde, titulo = c.titulo)) + (l - x) } ?: l }
        c.execucao?.let { fecharRun(it) }; run.oculta = false; c.execucao = run; publicar(c, run); marcar(c)
        if (run.frase.isNotEmpty() && run.blocos.isEmpty()) porVoz?.avisou(c, run)
        run.guardado?.let { e -> run.guardado = null; run.ultimo = null; tratar(c, run, e) }
    }
    /** Ele continuou uma frase que já tinha ido. true = ela não tinha feito nada, e a troca sumiu; false = ela já agiu, e a resposta segue. */
    internal fun desfazer(c: ConversaAberta, run: Execucao, depois: (Boolean) -> Unit) = escopo.launch {
        val acabada = c.execucao !== run; val ok = try { http.api("POST", "/api/hermes/execucoes/${run.id}/largar", objeto()); true } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
        if (ok) { if (c.execucao === run) fechar(c) else fecharRun(run); c.viva = null; c.otimista = null; c.turnos = c.turnos.filter { it.id != "u-${run.desde}" }; c.fins++ /* leitura pedida antes ainda traz a troca */; marcar(c); if (acabada) carregar(c, true) }
        depois(ok)
    }
    /** A resposta que já parou de chegar vira parte da conversa. */
    private fun assentar(c: ConversaAberta) { if (c.execucao == null) c.viva?.let { c.turnos = c.turnos + it.copy(viva = false); c.viva = null } }

    fun tirarDaFila(c: ConversaAberta, x: NaFila) {
        if (x.saindo) return
        c.fila = c.fila.map { if (it.run == x.run) it.copy(saindo = true) else it }
        escopo.launch {
            try {
                http.api("POST", "/api/hermes/execucoes/${x.run}/parar", objeto())
                c.fila = c.fila.filter { it.run != x.run }
                if (c.texto.isEmpty()) c.escrever(semMarcadores(x.texto)) // devolve o que foi escrito
                c.recado = Recado("Mensagem tirada da fila.", false)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { c.fila = c.fila.map { if (it.run == x.run) it.copy(saindo = false) else it }; c.recado = Recado(e.message ?: "Não consegui tirar da fila.") }
        }
    }
    /** Tira da fila e entrega agora, no meio da resposta em andamento. Se ela acabou nesse instante, sai como mensagem comum. */
    fun mandarJa(c: ConversaAberta, x: NaFila) {
        val run = c.execucao; if (x.saindo || run == null || run.parando) return
        if (c.enviando || c.saindo != null) { c.recado = Recado("Espere a mensagem de antes sair."); return }
        c.fila = c.fila.map { if (it.run == x.run) it.copy(saindo = true) else it }
        escopo.launch {
            try {
                val texto = semMarcadores(x.texto)
                val r = try { http.api("POST", "/api/hermes/execucoes/${x.run}/ja", objeto("para" to run.id)) } catch (e: ErroServidor) { if (e.status == 404) null else throw e }
                c.fila = c.fila.filter { it.run != x.run }
                when (r?.txt("como")) {
                    "meio" -> { run.blocos = run.blocos + BlocoConversa.Voce(texto); publicar(c, run) }
                    "fila" -> conferir(c)
                    // o servidor de antes não faz as duas coisas num pedido só: tira da fila aqui, e do caderno ela vai para o meio da resposta
                    else -> { http.api("POST", "/api/hermes/execucoes/${x.run}/parar", objeto()); enviar(c, solto = texto, meio = run.id) }
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { c.fila = c.fila.map { if (it.run == x.run) it.copy(saindo = false) else it }; c.recado = Recado(e.message ?: "Não consegui mandar agora.") }
        }
    }
    fun parar(c: ConversaAberta) {
        val run = c.execucao ?: return; if (run.parando) return
        run.parando = true
        escopo.launch { try { http.api("POST", "/api/hermes/execucoes/${run.id}/parar", objeto()) } catch (e: CancellationException) { throw e } catch (e: Exception) { run.parando = false; c.recado = Recado(e.message ?: "Não consegui interromper a execução.") } }
    }
    fun pararTrabalho(c: ConversaAberta, id: String) {
        escopo.launch {
            try { http.api("POST", "/api/hermes/trabalhos/$id/parar", objeto()); c.trabalhos[id]?.let { c.trabalhos = c.trabalhos + (id to it.com("estado" to "parado", "fim" to System.currentTimeMillis(), "aprovar" to false)) }; marcar(c) }
            catch (e: CancellationException) { throw e } catch (e: Exception) { c.recado = Recado(e.message ?: "Não consegui parar o trabalho.") }
        }
    }
    /** Responde daqui ao pedido de aprovação de um agente. */
    fun responderAgente(c: ConversaAberta, id: String, run: String, pedido: String, sim: Boolean) = agentes.responder(id, run, pedido, sim) { c.recado = Recado(it) }

    /* ---------- aprovação ---------- */
    private fun mudarPedido(c: ConversaAberta, id: String, f: (BlocoConversa.Aprovar) -> BlocoConversa.Aprovar) {
        fun muda(l: List<BlocoConversa>) = l.map { if (it is BlocoConversa.Aprovar && it.id == id) f(it) else it }
        c.execucao?.let { it.blocos = muda(it.blocos); publicar(c, it) } ?: run { c.turnos = c.turnos.map { it.copy(blocos = muda(it.blocos)) } }
    }
    fun responder(c: ConversaAberta, p: BlocoConversa.Aprovar, sim: Boolean) {
        if (p.ocupado || p.estado != BlocoConversa.PENDENTE) return
        mudarPedido(c, p.id) { it.copy(ocupado = true, erro = "") }
        escopo.launch {
            try {
                http.api("POST", "/api/hermes/execucoes/${p.run}/aprovacao", objeto("request_id" to p.id, "escolha" to if (sim) "once" else "deny")); Avisos.limparPedido(app, p.id)
                mudarPedido(c, p.id) { it.copy(ocupado = false, estado = if (sim) BlocoConversa.APROVADO else BlocoConversa.NEGADO) }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { mudarPedido(c, p.id) { it.copy(ocupado = false, estado = if ((e as? ErroServidor)?.codigo == "approval_not_pending") BlocoConversa.FECHADO else it.estado, erro = e.message ?: "Não consegui enviar sua resposta.") } }
        }
    }
    private fun pedir(c: ConversaAberta, run: Execucao, id: String, bruto: String, porque: String) {
        val (comando, motivo) = pedidoLegivel(bruto, porque)
        if (run.blocos.any { it is BlocoConversa.Aprovar && it.id == id }) return
        run.blocos = run.blocos + BlocoConversa.Aprovar(id, run.id, comando, motivo); publicar(c, run)
    }
    /** Pedidos feitos com o app fechado, ou já respondidos em outro lugar. */
    private suspend fun atualizarPedidos(c: ConversaAberta, run: Execucao) {
        val e = http.api("GET", "/api/hermes/execucoes/${run.id}"); if (run.fechada) return
        val abertos = if (e.txt("status") == "waiting_for_approval") e["controles"].lista().orEmpty().mapNotNull { it.obj() } else emptyList()
        val ids = abertos.map { it.id }
        run.blocos = run.blocos.map { if (it is BlocoConversa.Aprovar && it.estado == BlocoConversa.PENDENTE && !it.ocupado && it.id !in ids && !(it.id.startsWith("req-") && ids.isNotEmpty())) it.copy(estado = BlocoConversa.FECHADO) else it }
        if (run.blocos.none { it is BlocoConversa.Aprovar && it.estado == BlocoConversa.PENDENTE && it.id.startsWith("req-") }) for (x in abertos) pedir(c, run, x.id, x.txt("comando"), x.txt("motivo"))
        publicar(c, run)
    }

    /* ---------- ao vivo ---------- */
    private fun comecar(c: ConversaAberta, run: Execucao) {
        c.execucao?.let { fecharRun(it) }
        c.execucao = run; publicar(c, run); acompanhar(c, run, false)
        if (run.com == RAMI && !una && !run.interno) prazoDaRami(c, run)
        if (System.currentTimeMillis() - run.desde > 3000) detalhar(c, run, 0) // reaberto no meio: o que já aconteceu vem do histórico
    }
    private fun publicar(c: ConversaAberta, run: Execucao) {
        if (run.oculta) { run.publicar?.cancel(); run.publicar = null; porVoz?.adiantou(c, run); return }
        if (c.execucao !== run) return
        run.publicar?.cancel(); run.publicar = null
        c.viva = Turno("run-" + run.id, "hermes", if (temRami) run.com else null, textoDosBlocos(run.blocos), blocos = run.blocos, em = run.desde, viva = true, quem = run.quem)
        porVoz?.mudou(c, run)
    }
    /** O texto chega aos pedaços: no máximo um desenho a cada 70 ms. */
    private fun publicarLogo(c: ConversaAberta, run: Execucao) { if (run.publicar == null) run.publicar = escopo.launch { delay(70); run.publicar = null; publicar(c, run) } }
    private fun fecharRun(run: Execucao) { run.fechada = true; run.publicar?.cancel(); run.buscar?.cancel(); run.prazo?.cancel(); run.job?.cancel() }
    private fun fechar(c: ConversaAberta) { c.execucao?.let { fecharRun(it) }; c.execucao = null }

    /** Segue o fluxo de eventos. Se cair, espera cada vez mais, pergunta como está e continua do último evento, sem repetir texto. */
    private fun acompanhar(c: ConversaAberta, run: Execucao, conferirAntes: Boolean) {
        run.job?.cancel(); if (run.fechada || !visivel) return
        run.job = escopo.launch {
            var confere = conferirAntes
            while (!run.fechada) {
                try {
                    if (confere && acabou(c, run)) return@launch
                    ouvir(c, run)
                    if (run.fechada) return@launch
                } catch (e: CancellationException) { throw e } catch (_: SemSessao) { return@launch } catch (_: Exception) {}
                run.tentativas++; run.reconectando = true; confere = true
                delay(esperaDe(run.tentativas))
            }
        }
    }
    private suspend fun ouvir(c: ConversaAberta, run: Execucao): Unit = coroutineScope {
        val call = deuCurto.newCall(Request.Builder().url(http.url("/api/hermes/execucoes/${run.id}/eventos" + (run.ultimo?.let { "?desde=$it" } ?: ""))).build())
        val eventos = Channel<EventoVivo?>(Channel.UNLIMITED) // null = conectou
        launch(Dispatchers.IO) {
            try {
                call.esperar().use { r ->
                    if (!r.isSuccessful) throw ErroServidor(r.code, "http_${r.code}", "Não consegui acompanhar a execução.")
                    eventos.send(null)
                    val s = r.body.source(); val leitor = LeitorSse()
                    while (true) leitor.linha(s.readUtf8Line() ?: break)?.let { eventos.send(it) }
                }
                eventos.close()
            } catch (e: IOException) { eventos.close(SemRede(e)) } catch (e: ErroServidor) { eventos.close(e) }
        }
        try { for (e in eventos) { if (e == null) { run.reconectando = false; if (run.ultimo == null && run.id.startsWith("run_boca")) run.blocos = emptyList() /* os eventos do Sonnet não têm número: vêm todos de novo */ } else tratar(c, run, e); if (run.fechada) break } } finally { call.cancel() }
    }
    private fun tratar(c: ConversaAberta, run: Execucao, e: EventoVivo) {
        e.id?.let { n -> if (run.ultimo.let { it != null && n <= it }) return; run.ultimo = n } // repetido numa reconexão
        run.tentativas = 0; run.reconectando = false
        val d = runCatching { lerJson(e.dados).obj() }.getOrNull() ?: return
        if (run.oculta && d.txt("event").ifEmpty { e.nome }.startsWith("run.")) { run.guardado = e; run.job?.cancel(); return } // acabou antes de ele confirmar: vale quando confirmar
        when (val ev = d.txt("event").ifEmpty { e.nome }) {
            "message.delta", "message.interim", "reasoning.available", "tool.started", "tool.completed", "tool.failed" -> {
                val antes = run.blocos; run.blocos = aplicarEvento(antes, ev, d); d.txt("quem").let { if (it.isNotEmpty()) run.quem = it }
                if (ev.startsWith("tool.")) { detalhar(c, run, 400); if (run.voz && ev != "tool.started") escopo.launch { lerArquivos(c) } }
                if (run.blocos === antes) return
                if (ev == "message.delta") publicarLogo(c, run) else publicar(c, run)
            }
            "boca.frase" -> { run.frase = d.txt("texto"); if (!run.oculta) porVoz?.avisou(c, run) }
            "boca.passou" -> run.quem = d.txt("quem")
            "approval.request" -> pedir(c, run, idPedido(d).ifEmpty { "req-${run.blocos.count { it is BlocoConversa.Aprovar }}" }, d.txt("command").ifEmpty { d.txt("cmd") }, d.txt("description").ifEmpty { d.txt("desc") })
            "approval.resolved", "approval.expired", "approval.responded" -> mudarPedido(c, idPedido(d)) { if (it.estado != BlocoConversa.PENDENTE) it else it.copy(estado = when (d.txt("choice")) { "" -> BlocoConversa.FECHADO; "deny" -> BlocoConversa.NEGADO; else -> BlocoConversa.APROVADO }) }
            "run.completed" -> terminar(c, run, saida = d.txt("output"), completa = true)
            "run.failed" -> {
                val msg = d.txt("message").ifEmpty { (d["error"] as? JsonPrimitive)?.content ?: "" }.ifEmpty { "A resposta falhou no meio." }
                // a Rami falhou antes de dizer algo: o Hermes assume
                if (run.com == RAMI && !una && !run.interno && textoDosBlocos(run.blocos).isEmpty()) escopo.launch { if (!repassar(c, run)) terminar(c, run, erro = msg) } else terminar(c, run, erro = msg)
            }
            "run.cancelled" -> terminar(c, run, aviso = "Resposta interrompida.")
            "run.interrupted" -> terminar(c, run, erro = d.txt("message").ifEmpty { "O computador reiniciou no meio da resposta." })
        }
    }
    private fun idPedido(d: JsonObject) = d.txt("request_id").ifEmpty { d.txt("prompt_id") }.ifEmpty { d.txt("id") }

    /** Pergunta ao servidor como está. true = terminou (e já fechou a resposta). */
    private suspend fun acabou(c: ConversaAberta, run: Execucao): Boolean {
        val s = try { http.api("GET", "/api/hermes/execucoes/${run.id}") } catch (e: ErroServidor) { if (e.status != 404) throw e; terminar(c, run, recarregar = true); return true }
        if (run.fechada) return true
        when (s.txt("status").lowercase()) {
            "completed", "done", "succeeded" -> terminar(c, run, saida = s.txt("saida"), completa = true, semFluxo = true)
            "failed", "error" -> terminar(c, run, erro = "A resposta falhou no meio.")
            "cancelled", "canceled" -> terminar(c, run, aviso = "Resposta interrompida.")
            "interrupted", "expired" -> terminar(c, run, erro = "O computador reiniciou no meio da resposta.")
            else -> return false
        }
        return true
    }
    /** Resultado das ferramentas, lista de tarefas, subagentes e raciocínio não vêm no fluxo: o Hermes grava no histórico. */
    private fun detalhar(c: ConversaAberta, run: Execucao, atraso: Long) {
        if (run.buscar?.isActive == true || run.fechada) return
        run.buscar = escopo.launch {
            delay(atraso)
            try {
                val r = http.api("GET", "/api/hermes/execucoes/${run.id}/passos"); if (run.fechada) return@launch
                val gravados = r["mensagens"].lista().orEmpty().mapNotNull { it.obj() }.mapIndexed { i, m -> mensagemDe(m, i) }.fold(emptyList<BlocoConversa>()) { b, m -> blocosDeMensagem(b, m) }
                run.blocos = fundir(gravados, run.blocos); publicar(c, run)
            } catch (e: CancellationException) { throw e } catch (_: Exception) { /* chega na próxima etapa ou no fim */ }
        }
    }
    private fun terminar(c: ConversaAberta, run: Execucao, completa: Boolean = false, saida: String = "", erro: String = "", aviso: String = "", recarregar: Boolean = false, /** o fim foi descoberto perguntando: o texto que faltou só vem no histórico */ semFluxo: Boolean = false) {
        if (run.fechada) return
        // a notícia de um agente não saiu: o servidor tenta de novo ou escreve no lugar dela. Não é erro do dono, nem há o que repetir
        if (run.noticia && !completa && !recarregar && textoDosBlocos(run.blocos).isBlank()) { fechar(c); c.viva = null; marcar(c); porVoz?.acabou(c, run, null, ""); escopo.launch { carregar(c, true); conferir(c) }; return }
        var b = run.blocos
        if (saida.isNotEmpty() && textoDosBlocos(b).isEmpty()) b = b + BlocoConversa.Texto(saida)
        b = b.map { if (it is BlocoConversa.Etapa && it.fim == 0L) it.copy(fim = System.currentTimeMillis()) else if (it is BlocoConversa.Aprovar && it.estado == BlocoConversa.PENDENTE) it.copy(estado = BlocoConversa.FECHADO) else it }
        run.blocos = b; publicar(c, run); fechar(c)
        c.viva = c.viva?.copy(viva = false, erro = erro, aviso = aviso, podeRepetir = erro.isNotEmpty())
        c.viva?.let { v -> if (erro.isNotEmpty() || aviso.isNotEmpty() || b.any { it is BlocoConversa.Aprovar }) { c.vistas += run to v; if (c.vistas.size > 40) c.vistas.removeAt(0) } }
        c.otimista = null; c.fins++; marcar(c)
        if (!semFluxo && !recarregar) porVoz?.acabou(c, run, if (completa) textoDosBlocos(b) else null, erro)
        if (erro.isNotEmpty()) avisarFora(app, c.titulo, "A resposta falhou.", "RAMI|conversa:${c.id}") // a que termina bem avisa com o texto dela (avisos/)
        if ((completa || erro.isNotEmpty()) && c !in aVista) mv.avisar((if (erro.isEmpty()) "Resposta pronta: " else "A resposta falhou: ") + c.titulo, "Abrir") { abrirNaTela(c.id) }
        escopo.launch {
            if (!completa && !recarregar) { assentar(c); delay(800); conferir(c); return@launch }
            carregar(c, true) // a tela fica igual ao que o Hermes gravou
            if (semFluxo || recarregar) porVoz?.acabou(c, run, c.turnos.lastOrNull()?.takeIf { !it.dono }?.texto, "")
            if (completa) launch { depois(c, run) }
            conferir(c) // a próxima da fila já começou no Hermes
        }
    }
    /** Com várias conversas à vista: não corta a leitura de outra, nem fala por cima do microfone. */
    private suspend fun lerNaVez(c: ConversaAberta, t: Turno) {
        var espera = 0; while ((leitor.lendo != null || microfoneAberto) && espera++ < 600) delay(500)
        if (visivel && c in aVista && leitor.lendo == null && !microfoneAberto) leitor.ler(t.id, t.texto)
    }
    private suspend fun depois(c: ConversaAberta, run: Execucao) {
        val ult = c.turnos.lastOrNull { !it.dono && !outraVoz(it.com, run.com) }
        if (run.voz) { carregarLista(); if (lerAuto && visivel && porVoz == null && c in aVista && ult != null) { if (NO_COMPUTADOR) escopo.launch { lerNaVez(c, ult) } else leitor.ler(ult.id, ult.texto) } }
        try {
            val m = http.api("GET", "/api/hermes/alteracoes?desde=${run.desde}")["mudancas"].lista().orEmpty().mapNotNull { it.obj() }
            if (m.isEmpty() || ult == null) return
            c.mudancas[ult.id] = m.map(::fraseMudanca); c.turnos = c.turnos.map { if (it.id == ult.id) it.copy(mudancas = c.mudancas[ult.id]!!) else it }
            mv.sincronizarLogo(0); if (m.any { it.txt("modulo") == "gcal" }) mv.google.atualizar(true)
        } catch (e: CancellationException) { throw e } catch (_: Exception) {}
    }
    private fun abrirNaTela(id: String) = app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("destino", "RAMI|conversa:$id"))

    /** A Rami tem 15 segundos para dizer a primeira palavra; depois disso a mensagem vai ao Hermes. */
    private fun prazoDaRami(c: ConversaAberta, run: Execucao, minimo: Long = 0) { run.prazo?.cancel(); run.prazo = escopo.launch { delay(maxOf(minimo, 15_000 - (System.currentTimeMillis() - run.desde))); if (!run.fechada && run.blocos.isEmpty() && !run.parando) repassar(c, run) } }
    private suspend fun repassar(c: ConversaAberta, run: Execucao): Boolean = try {
        val id = http.api("POST", "/api/hermes/execucoes/${run.id}/repassar", objeto()).txt("run_id")
        // em outra corrotina: comecar() encerra a execução antiga, e esta função pode estar rodando dentro dela
        if (!run.fechada) escopo.launch { comecar(c, Execucao(id, HERMES, run.desde, run.inicio, false, false, false)); c.recado = Recado("A Rami não respondeu. Mandei para o Hermes.", false) }
        true
    } catch (e: CancellationException) { throw e } catch (_: Exception) { false } // já respondida, ou sem conexão: segue como estava

    /* ---------- arquivos da conversa ---------- */
    /** Um arquivo citado que ainda não está na lista: busca de novo, no máximo a cada 3 s. */
    suspend fun lerArquivos(c: ConversaAberta) {
        if (c.id.isEmpty() || System.currentTimeMillis() - c.arquivosEm < 3000) return
        c.arquivosEm = System.currentTimeMillis()
        try { c.arquivos = http.api("GET", "/api/hermes/conversas/${c.id}/arquivos")["arquivos"].lista().orEmpty().mapNotNull { it.obj() }.map(::arquivoDe).associateBy { it.id } } catch (e: CancellationException) { throw e } catch (_: Exception) {}
    }

    // no fim de propósito: na linha da tela, a limpeza de quem está sem conta roda na hora, e antes daqui os campos de baixo ainda não existem
    init {
        aoEntrarESair(app, ::voltou, ::saiu)
        aoVoltarARede(app) { escopo.launch { acorda.tryEmit(Unit); if (visivel) for (c in abertas.values) c.execucao?.takeIf { it.reconectando }?.let { acompanhar(c, it, true) } } }
        escopo.launch { mv.logado.collect { if (it) retomarEnvios() else esquecer() } }
    }

    companion object {
        @Volatile private var unica: Conversas? = null
        /** Uma por processo. Chame na thread da tela. */
        fun de(ctx: Context): Conversas = unica ?: Conversas(ctx.applicationContext as App).also { unica = it }
    }
}
