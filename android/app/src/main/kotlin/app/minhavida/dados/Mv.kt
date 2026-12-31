package app.minhavida.dados

import android.content.Context
import androidx.core.content.edit
import app.minhavida.App
import app.minhavida.BuildConfig
import app.minhavida.avisos.Avisos
import app.minhavida.nucleo.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.time.LocalDate

/** Tudo o que as telas usam: dados, rede, sessão e preferências deste aparelho. Uma instância só, em App.mv. */
class Mv(private val app: App) {
    /** Para a busca do app novo, que pergunta às áreas sem ter tela nem contexto. */
    val contexto: Context get() = app
    companion object { @Volatile var vivo: Mv? = null; private set }
    init { vivo = this }

    val escopo = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val sessao = Sessao(app)
    val http = Http(BuildConfig.SERVIDOR, sessao, SERVIDOR_PERTO)
    val prefs = app.getSharedPreferences("prefs", Context.MODE_PRIVATE)
    private val armazem = ArmazemArquivos(File(app.filesDir, "docs"))
    val sincronia = Sincronia(http, armazem)
    val google by lazy { AgendaGoogle(http, File(app.filesDir, "google.json")) { hoje.value } }

    private val _logado = MutableStateFlow(sessao.token != null)
    val logado: StateFlow<Boolean> = _logado.asStateFlow()
    /** Muda à meia-noite e quando o app volta: as telas que dependem de "hoje" usam isto, nunca LocalDate.now() guardado. */
    private val _hoje = MutableStateFlow(LocalDate.now())
    val hoje: StateFlow<LocalDate> = _hoje.asStateFlow()
    private val _avisos = MutableStateFlow<Aviso?>(null)
    val aviso: StateFlow<Aviso?> = _avisos.asStateFlow()
    /** Resposta de /api/me: name, email, calendar, bank, zzz, hermes. Fica guardada para abrir sem internet. */
    private val _eu = MutableStateFlow(prefs.getString("eu", null)?.let { runCatching { lerJson(it).obj() }.getOrNull() })
    val eu: StateFlow<JsonObject?> = _eu.asStateFlow()
    private suspend fun lerEu() { runCatching { http.api("GET", "/api/me") }.onSuccess { _eu.value = it; prefs.edit { putString("eu", it.toString()) } } }

    /** Olho de Finanças: esconde os valores no app inteiro. */
    private val _oculto = MutableStateFlow(prefs.getBoolean("ocultar", false))
    val oculto: StateFlow<Boolean> = _oculto.asStateFlow()
    fun ocultar(v: Boolean) { _oculto.value = v; prefs.edit { putBoolean("ocultar", v) } }

    /** Recado curto do login (erro). */
    val recadoLogin = MutableStateFlow<String?>(null)

    /** Tela de dentro aberta agora ("conversa:abc"), vazio quando o app não está à vista. Quem avisa é a casca. */
    @Volatile var naTela: String = ""
    private val _respostas = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 16)
    /** Conversas que acabaram de ganhar resposta, para a tela aberta se atualizar. */
    val respostas = _respostas.asSharedFlow()
    fun chegouResposta(conversa: String) { _respostas.tryEmit(conversa); sincronizarLogo(0) }

    private var envio: Job? = null
    private var visivel = false

    init {
        sincronia.carregar()
        Avisos.canais(app)
        aoVoltarARede(app) { escopo.launch { sincronizarLogo(300) } }
        escopo.launch {
            while (true) {
                delay(20_000)
                if (LocalDate.now() != _hoje.value) _hoje.value = LocalDate.now()
            }
        }
        escopo.launch { while (true) { delay(90_000); if (visivel) { novaChance(); sincronizarLogo(0); if (_logado.value) google.atualizar() } } }
    }

    /* ---------- dados ---------- */
    /** Muda a lista de um módulo. Aparece na tela na hora, fica no aparelho e sobe sozinho. */
    fun mudarItens(mod: String, f: (List<JsonObject>) -> List<JsonObject>) { sincronia.mudarItens(mod, f); sincronizarLogo() }
    fun mudarDoc(mod: String, f: (JsonObject) -> JsonObject) { sincronia.mudar(mod, f); sincronizarLogo() }
    fun criar(mod: String, item: JsonObject) = mudarItens(mod) { it + item }
    /** Troca só este item, com a versão dele no momento da gravação (não a que a tela tinha). */
    fun editar(mod: String, id: String, f: (JsonObject) -> JsonObject) = mudarItens(mod) { l -> l.map { if (it.id == id) f(it) else it } }
    /** Apaga e oferece Desfazer, que devolve o item no mesmo lugar sem mexer no resto. */
    fun apagar(mod: String, id: String, texto: String) {
        var antes: JsonObject? = null; var onde = 0
        mudarItens(mod) { l -> onde = l.indexOfFirst { it.id == id }; antes = l.getOrNull(onde); l.filter { it.id != id } }
        val item = antes ?: return
        avisar(texto, "Desfazer") { mudarItens(mod) { l -> if (l.any { it.id == id }) l else l.toMutableList().apply { add(onde.coerceIn(0, size), item) } } }
    }
    /** O app pode ser mais novo que o servidor: o que ele não conhecia (lembrete, VR) espera aqui e tenta de novo, em vez de ficar preso até alguém tocar em "tentar de novo". */
    private fun novaChance() { for ((mod, r) in sincronia.recusas()) if (r.startsWith("Módulo desconhecido")) sincronia.esquecerRecusa(mod) }
    fun sincronizarLogo(espera: Long = 700) {
        if (!_logado.value) return
        envio?.cancel()
        // O pedido em si não é cancelado por outra mudança: só a espera.
        envio = escopo.launch { delay(espera); escopo.launch(Dispatchers.IO) { rodarSincronia() } }
    }
    /** O app começou sem conseguir ler a conta guardada (Sessao.ilegivel). A tela de entrar aparece, mas sai sozinha assim que ela abrir. */
    @Volatile private var semLer = sessao.ilegivel
    private suspend fun achouAConta() = withContext(Dispatchers.Main) { if (semLer && sessao.token != null) { semLer = false; recadoLogin.value = null; _logado.value = true } }
    private var procura: Job? = null
    private fun procurarAConta() {
        if (!semLer || procura?.isActive == true) return
        recadoLogin.value = CONTA_FECHADA
        procura = escopo.launch { for (s in listOf(1L, 2L, 5L, 10L, 30L)) { delay(s * 1000); if (withContext(Dispatchers.IO) { sessao.token } != null) { achouAConta(); sincronizarLogo(0); lerEu(); break } } }
    }
    suspend fun rodarSincronia(): Boolean {
        if (sessao.token == null) return !sessao.ilegivel && sincronia.pendentes.value == 0 // com algo por mandar, "não terminei": o trabalho agendado fica na lista e tenta depois
        if (semLer) achouAConta()
        val ok = sincronia.sincronizar()
        if (!ok && sincronia.pendentes.value > 0) enviarDepois(app, garantia = true) // já com o app na tela: o Android só avisa que ele saiu cerca de um segundo depois, e morto antes disso nada ficava na lista
        withContext(Dispatchers.Main) { if (!ok) tentarDeNovo() else if (falhas > 0) { falhas = 0; escopo.launch { google.atualizar() } } } // a Agenda também parou de receber: volta junto
        if (sincronia.situacao.value == Situacao.SEM_SESSAO) withContext(Dispatchers.Main) { _logado.value = false; recadoLogin.value = "Sua sessão terminou. O que você mudou está guardado aqui e sobe depois que entrar." }
        return ok
    }

    /** Servidor fora ou rede ruim com o app aberto: tenta em 5, 15, 30 e depois a cada 60 s. Mesmo sem nada por enviar: as telas dizem "Sem conexão" até uma dar certo. */
    private var falhas = 0; private var nova: Job? = null
    private fun tentarDeNovo() {
        if (nova?.isActive == true || !visivel && sincronia.pendentes.value == 0 || sincronia.situacao.value == Situacao.SEM_SESSAO) return
        val espera = listOf(5L, 15L, 30L).getOrElse(falhas++) { 60L } * 1000
        nova = escopo.launch { delay(espera); nova = null; if (visivel) sincronizarLogo(0) }
    }

    val logadoAgora get() = _logado.value
    /** Fora da conta porque ele saiu, e não porque a sessão venceu ou não abriu. Só aí as áreas apagam o que é deste aparelho. */
    @Volatile var saiu = false; private set

    /* ---------- avisos (faixa no pé da tela) ---------- */
    fun avisar(texto: String, acao: String? = null, aoTocar: (() -> Unit)? = null) { _avisos.value = Aviso(texto, acao, aoTocar) }
    fun fecharAviso(a: Aviso) { if (_avisos.value === a) _avisos.value = null }

    /* ---------- conta ---------- */
    fun enderecoLogin() = http.url("/auth/login?desafio=" + sessao.novoDesafio() + if (BuildConfig.APP.isEmpty()) "" else "&app=" + BuildConfig.APP) // app: para qual dos dois o navegador volta
    suspend fun entrarComCodigo(codigo: String) {
        val v = sessao.usarVerificador() ?: run { recadoLogin.value = "O login não começou neste app. Tente de novo."; return }
        recadoLogin.value = null
        try { entrou(http.api("POST", "/auth/app/trocar", objeto("codigo" to codigo, "verificador" to v)).txt("sessao")) }
        catch (e: CancellationException) { throw e }
        catch (e: SemSessao) { recadoLogin.value = "O login venceu. Tente entrar de novo." }
        catch (e: Exception) { recadoLogin.value = e.message }
    }
    /** Só na versão de teste, com o servidor local (DEV_LOGIN=1). */
    suspend fun entrarNoTeste() = withContext(Dispatchers.IO) {
        try {
            http.cliente.newBuilder().followRedirects(false).build().newCall(okhttp3.Request.Builder().url(http.url("/auth/dev")).build()).esperar().use { r ->
                val t = r.headers("set-cookie").firstOrNull { it.startsWith("mv_s=") }?.substringAfter("mv_s=")?.substringBefore(';')
                withContext(Dispatchers.Main) { if (t != null) entrou(t) else recadoLogin.value = "O servidor de teste não aceitou (${r.code})." }
            }
        } catch (e: java.io.IOException) { recadoLogin.value = "O servidor de teste não respondeu." }
    }
    private fun entrou(token: String) {
        if (token.isEmpty()) { recadoLogin.value = "O servidor não devolveu a sessão."; return }
        sessao.token = token; saiu = false; semLer = false; recadoLogin.value = null; _logado.value = true; sincronizarLogo(0); escopo.launch { lerEu(); google.atualizar(true); Avisos.registrar(app) }
    }
    /** Sai e apaga os dados deste aparelho. Quem chama já confirmou, inclusive se há algo sem enviar. */
    suspend fun sair(todos: Boolean = false) {
        Avisos.desligar(app)
        runCatching { http.api("POST", if (todos) "/auth/logout-all" else "/auth/logout") }
        envio?.cancel(); saiu = true; sessao.token = null; sincronia.limpar(); google.limpar(); prefs.edit { clear() }; _oculto.value = false; _eu.value = null; _logado.value = false
    }

    /* ---------- vida do app ---------- */
    fun apareceu() { visivel = true; _hoje.value = LocalDate.now(); procurarAConta(); novaChance(); sincronizarLogo(0); if (_logado.value) escopo.launch { lerEu(); google.atualizar(); Avisos.registrar(app) } }
    fun sumiu() {
        visivel = false
        armazem.descarregar()
        if (sincronia.pendentes.value > 0) enviarDepois(app)
    }
}

/** Depois de umas tentativas ele pode entrar de novo pelo botão: o que falta mandar continua. */
internal const val CONTA_FECHADA = "Não consegui abrir a sua conta agora. Vou tentar de novo. Se demorar, entre outra vez: o que você mudou está guardado aqui."

class Aviso(val texto: String, val acao: String?, val aoTocar: (() -> Unit)?)

/** O que o servidor manda em ?erro= quando o login não termina. */
fun mensagemLogin(erro: String) = when (erro) { "cancelado" -> "Login cancelado."; "acesso" -> "Esta conta não é a dona do app."; "conta" -> "O Google não confirmou o e-mail desta conta."; else -> "O login não terminou. Tente de novo." }
