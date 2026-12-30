package app.minhavida.avisos

import android.content.Context
import app.minhavida.App
import app.minhavida.BuildConfig
import app.minhavida.dados.*
import app.minhavida.nucleo.*
import app.minhavida.pc.Sistema
import kotlinx.coroutines.*
import java.util.concurrent.ConcurrentHashMap

/** Onde as notificações aparecem. chave: a mesma troca a anterior. acao: "abrir" (tocou nela), "sim" ou "nao". */
interface Mural {
    fun por(chave: String, titulo: String, texto: String, botoes: Boolean, aoTocar: (String) -> Unit)
    fun tirar(chave: String)
    /** O programa vai fechar: um botão que ninguém escuta não pode ficar na tela. */
    fun fechar()
}

/**
 * Avisos do sistema enquanto o programa está aberto ou minimizado. Não há push num programa de computador: ele pergunta ao servidor a cada 8 s
 * (GET /api/hermes/avisos), que devolve as mensagens novas da Rami e os pedidos de aprovação abertos.
 */
object Avisos {
    private const val PASSO = 8000L; private const val FOLGA = 120_000L // o texto de uma resposta pode ficar pronto um pouco depois do fim dela
    private val doSistema: Mural by lazy { (if (Sistema.WINDOWS) MuralWindows else MuralLinux).also { m -> Runtime.getRuntime().addShutdownHook(Thread { m.fechar() }) } }
    internal var deProva: Mural? = null; private val mural get() = deProva ?: doSistema
    private var ronda: Job? = null
    private val vistos = mutableSetOf<String>(); private val pedidos = ConcurrentHashMap<String, PedidoNoAviso>(); private var desde = 0L

    /** O app novo nasce calado: ao lado do de sempre, cada resposta avisaria duas vezes. */
    val DE_FABRICA = !BuildConfig.AO_LADO
    fun permitido(c: Context) = true
    fun canais(c: Context) {}
    suspend fun registrar(app: App): String? {
        if (ronda?.isActive != true) ronda = app.mv.escopo.launch {
            var falhas = 0
            while (true) {
                if (app.mv.logadoAgora && app.mv.prefs.getBoolean("avisos", DE_FABRICA)) try { olhar(app); falhas = 0 } catch (e: CancellationException) { throw e } catch (e: Exception) { if (falhas++ == 0) System.err.println("W/Avisos: não consegui perguntar ao servidor ($e)") }
                delay(if (falhas == 0) PASSO else minOf(60_000L, PASSO * (1L shl minOf(falhas, 3))))
            }
        }
        return null
    }
    suspend fun desligar(app: App) { ronda?.cancel(); ronda = null; desde = 0; vistos.clear(); for (id in pedidos.keys) mural.tirar("ok-$id"); pedidos.clear() }
    fun limpar(c: Context, conversa: String) = mural.tirar("conv-$conversa")
    fun limparPedido(c: Context, pedido: String) { if (pedidos.remove(pedido) != null) mural.tirar("ok-$pedido") }
    fun mostrar(chave: String, titulo: String, texto: String, aoTocar: () -> Unit = {}) = mural.por(chave, titulo, texto, false) { java.awt.EventQueue.invokeLater { aoTocar() } }

    internal fun vendo(app: App, conversa: String) = janelaNaFrente && Conversas.de(app).aVista.any { it.id == conversa }
    private fun ir(conversa: String) = abre("RAMI|conversa:$conversa")
    private fun abre(destino: String) = java.awt.EventQueue.invokeLater { trazerParaFrente?.invoke(); if (destino.isNotEmpty()) Context.aoIr?.invoke(destino) }

    internal suspend fun olhar(app: App) {
        val primeira = desde == 0L; if (primeira) desde = System.currentTimeMillis() - FOLGA
        val r = try { app.mv.http.api("GET", "/api/hermes/avisos?desde=$desde") } catch (e: Exception) { if (primeira) desde = 0; throw e }
        for (m in r["mensagens"].lista().orEmpty().mapNotNull { it.obj() }) {
            val conversa = m.txt("conversa"); if (!vistos.add(m.txt("id")) || primeira) continue
            app.mv.chegouResposta(conversa)
            if (!vendo(app, conversa)) mural.por("conv-$conversa", m.txt("titulo").ifEmpty { "Rami" }, m.txt("texto").ifEmpty { "Resposta pronta." }, false) { ir(conversa) }
        }
        // lembrete, compromisso que só existe aqui e VR: só as telas novas sabem abrir. Os de antes de o programa abrir já passaram
        if (BuildConfig.NOVO) for (a in r["avisos"].lista().orEmpty().mapNotNull { it.obj() }.mapNotNull { AvisoDoApp.de(it) }) if (vistos.add("app-" + a.id) && !primeira) mural.por("app-" + a.id, a.titulo, a.texto, false) { abre(a.destino) }
        desde = r.longo("agora") - FOLGA
        val abertos = r["pedidos"].lista().orEmpty().mapNotNull { it.obj() }.mapNotNull { PedidoNoAviso.de(it, it) }
        // respondido em outro aparelho, vencido ou agente parado
        for (id in pedidos.keys - abertos.map { it.id }.toSet()) { pedidos.remove(id); mural.tirar("ok-$id") }
        for (p in abertos) if (!pedidos.containsKey(p.id) && !Pedidos.respondido(p.id) && !vendo(app, p.conversa)) { pedidos[p.id] = p; app.mv.chegouResposta(p.conversa); pedir(app, p) }
    }
    private fun pedir(app: App, p: PedidoNoAviso, recado: String = "") {
        mural.por("ok-${p.id}", p.nome, listOf(recado, p.tudo).filter { it.isNotEmpty() }.joinToString("\n"), true) { acao ->
            if (acao == "abrir") ir(p.conversa)
            else if (acao == "sim" || acao == "nao") app.mv.escopo.launch {
                val (como, texto) = Pedidos.responder(app.mv, p, acao == "sim")
                when (como) {
                    Volta.FOI -> { mural.tirar("ok-${p.id}"); System.err.println("I/Avisos: resposta enviada pelo aviso (${if (acao == "sim") "aprovar" else "recusar"})") }
                    Volta.ACABOU -> mural.por("ok-${p.id}", p.nome, texto, false) { ir(p.conversa) }
                    Volta.NAO_FOI -> pedir(app, p, texto)
                    Volta.REPETIDO -> {}
                }
            }
        }
    }

    /* No Windows o toque chega como a abertura de um endereço, que qualquer página também pode chamar: só vale com o segredo daquele aviso. */
    fun ehToque(t: String) = t.startsWith(MuralWindows.ESQUEMA + ":")
    fun tocado(app: App, t: String) { if (!MuralWindows.tocado(t)) { trazerParaFrente?.invoke(); app.mv.avisar("Esse aviso já não vale. Responda pela conversa.") } }
}

/** O sistema lê a imagem de um arquivo; a do app está dentro do programa. */
internal val iconeDoAviso: java.io.File by lazy { java.io.File.createTempFile("minha-vida-", ".png").apply { deleteOnExit() }.also { f -> Avisos::class.java.classLoader.getResourceAsStream("icone.png")!!.use { e -> f.outputStream().use { e.copyTo(it) } } } }

/** GNOME: um ajudante só, em resources/linux/avisos.js. Sem o gjs (outro ambiente), o aviso sai pelo notify-send, sem botões. */
object MuralLinux : Mural {
    private val toques = ConcurrentHashMap<String, (String) -> Unit>(); private var ajudante: Process? = null
    @Synchronized private fun mandar(linha: String): Boolean = runCatching {
        val p = ajudante?.takeIf { it.isAlive } ?: ProcessBuilder("gjs", "-c", MuralLinux::class.java.classLoader.getResource("linux/avisos.js")!!.readText(), iconeDoAviso.path).redirectError(ProcessBuilder.Redirect.INHERIT).start().also { n -> ajudante = n
            Thread { runCatching { n.inputStream.bufferedReader().forEachLine { l -> lerJson(l).obj()?.let { o -> toques[o.txt("chave")]?.invoke(o.txt("acao")) } } } }.apply { isDaemon = true }.start() }
        p.outputStream.apply { write((linha + "\n").encodeToByteArray()); flush() }
    }.onFailure { System.err.println("W/Avisos: sem o ajudante do GNOME ($it)") }.isSuccess
    override fun por(chave: String, titulo: String, texto: String, botoes: Boolean, aoTocar: (String) -> Unit) {
        toques[chave] = aoTocar
        if (!mandar(objeto("chave" to chave, "titulo" to titulo, "texto" to texto, "botoes" to botoes).toString()))
            runCatching { ProcessBuilder("notify-send", "-a", "Minha Vida", "-i", iconeDoAviso.path, "--", titulo, texto).start() }
    }
    override fun tirar(chave: String) { if (toques.remove(chave) != null) mandar(objeto("tirar" to chave).toString()) }
    override fun fechar() { runCatching { ajudante?.outputStream?.close() } }
}
