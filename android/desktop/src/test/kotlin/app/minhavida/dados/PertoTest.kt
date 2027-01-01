package app.minhavida.dados

import app.minhavida.App
import app.minhavida.nucleo.*
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.*

/** O programa na mesma máquina do servidor fala direto com ele; sem ele por perto, vai pelo endereço público, e nada se perde na troca. */
class PertoTest {
    private class Sv(val nome: String, val saude: String = "{}") {
        val vistos = CopyOnWriteArrayList<String>()
        val s: HttpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { x ->
                val corpo = x.requestBody.readBytes().decodeToString(); val h = x.requestHeaders
                if (x.requestURI.path != "/saude") vistos += "${x.requestMethod} ${x.requestURI} ${h.getFirst("Origin")} ${h.getFirst("Cookie")} ${h.getFirst("User-Agent")} $corpo"
                val b = (if (x.requestURI.path == "/saude") saude else "{\"de\":\"$nome\"}").toByteArray(); x.sendResponseHeaders(200, b.size.toLong()); x.responseBody.use { it.write(b) }
            }; start()
        }
        val base = "http://127.0.0.1:${s.address.port}"
    }
    private val publico = Sv("publico"); private val casa = Sv("casa", """{"ok":true,"versao":"3e945536eb"}""")
    private val caminho = object : Perto { override var endereco: String? = null; override var aoCair = {}; var quedas = 0; override fun caiu() { endereco = null; quedas++; aoCair() }; override fun atende() = endereco?.let { Casa.atende(it) } == true }
    private val http = Http(publico.base, Sessao(App()).also { it.token = "abc" }, caminho)
    private fun de(m: String = "GET", c: String = "/api/me?x=1") = runBlocking { http.api(m, c, if (m == "GET") null else objeto("a" to 1)).txt("de") }
    @AfterTest fun fecha() { publico.s.stop(0); runCatching { casa.s.stop(0) } }

    @Test fun `com o servidor por perto nada passa pelo endereco publico, e a origem e a dele`() {
        caminho.endereco = casa.base; assertEquals("casa", de()); assertEquals("casa", de("POST", "/api/docs/tasks"))
        assertEquals(emptyList(), publico.vistos.toList())
        assertEquals("GET /api/me?x=1 ${casa.base} mv_s=abc $QUEM_PEDE ", casa.vistos[0]); assertTrue(casa.vistos[1].endsWith("$QUEM_PEDE {\"a\":1}"))
        assertTrue(Regex("^minha-vida/[0-9.]+ \\((linux|windows)\\)$").matches(QUEM_PEDE), QUEM_PEDE)
    }
    @Test fun `sem ele por perto vai pelo publico, como sempre`() {
        assertEquals("publico", de()); assertEquals("GET /api/me?x=1 ${publico.base} mv_s=abc $QUEM_PEDE ", publico.vistos.single())
    }
    @Test fun `o servidor de perto nao esta la, e o pedido segue pelo publico na mesma hora, uma vez`() {
        caminho.endereco = casa.base; casa.s.stop(0)
        assertEquals("publico", de("POST", "/api/docs/tasks")); assertEquals(1, publico.vistos.size); assertEquals(1, caminho.quedas); assertEquals("publico", de()); assertEquals(1, caminho.quedas)
    }
    /** Ele caiu com a conversa aberta: não dá para saber se o que muda dado chegou. Leitura segue pelo público; escrita falha como falta de rede, e quem a mandou confere e repete, como já faz. */
    @Test fun `caiu no meio, a leitura troca de caminho sozinha e a escrita nao se repete`() {
        caminho.endereco = casa.base; assertEquals("casa", de()); casa.s.stop(0)
        assertFailsWith<SemRede> { de("POST", "/api/docs/tasks") }; assertEquals(0, publico.vistos.size); assertEquals("publico", de("POST", "/api/docs/tasks")); assertEquals(1, publico.vistos.size)
    }
    @Test fun `caiu no meio, a leitura segue`() { caminho.endereco = casa.base; assertEquals("casa", de()); casa.s.stop(0); assertEquals("publico", de()) }
    @Test fun `a sessao nao vai a outro endereco`() {
        caminho.endereco = casa.base; val outro = Sv("outro")
        try { http.cliente.newCall(okhttp3.Request.Builder().url(outro.base + "/x").build()).execute().close(); assertTrue(" null null " in outro.vistos.single(), outro.vistos.single()) } finally { outro.s.stop(0) }
    }

    /* ---------- a porta do PC, que aceita a ligação mesmo sem ninguém do outro lado ---------- */
    internal enum class Modo { PASSA, FECHA, MUDA }
    /** O que o ssh faz no PC: aceita sempre. Passa adiante, fecha na cara ou fica muda. */
    internal class Ponte(val para: Int) {
        @Volatile var modo = Modo.PASSA; set(v) { field = v; if (v == Modo.FECHA) abertas.forEach { runCatching { it.close() } } } // o servidor reiniciou: as ligações abertas também caem
        val porta = java.net.ServerSocket(0, 50, java.net.InetAddress.getByName("127.0.0.1")); val base = "http://127.0.0.1:${porta.localPort}"; val chegaram = java.util.concurrent.atomic.AtomicInteger(); private val abertas = CopyOnWriteArrayList<java.net.Socket>()
        init { fio { while (true) { val s = porta.accept(); chegaram.incrementAndGet(); abertas += s; if (modo == Modo.FECHA) { s.close(); continue }; if (modo == Modo.MUDA) continue
            val d = java.net.Socket("127.0.0.1", para); abertas += d; fio { leva(s, d) }; fio { leva(d, s) } } } }
        private fun leva(a: java.net.Socket, b: java.net.Socket) { val x = ByteArray(8192); while (true) { val n = a.getInputStream().read(x); if (n < 0) break; while (modo == Modo.MUDA) Thread.sleep(50); b.getOutputStream().write(x, 0, n); b.getOutputStream().flush() }; b.close() }
        private fun fio(f: () -> Unit) = Thread { runCatching(f) }.apply { isDaemon = true; start() }
        fun fecha() { porta.close(); abertas.forEach { runCatching { it.close() } } }
    }
    private fun comPonte(f: (Ponte, CaminhoDeCasa, Http) -> Unit) { val p = Ponte(casa.s.address.port); val k = CaminhoDeCasa(p.base, 300, 600); val h = Http(publico.base, Sessao(App()).also { it.token = "abc" }, k); val v = k.vigiar(); try { ate("achou a casa") { k.endereco != null }; f(p, k, h) } finally { v.interrupt(); p.fecha() } }
    private fun ate(o: String, s: Int = 15, f: () -> Boolean) { val fim = System.nanoTime() + s * 1_000_000_000L; while (!f()) { assertTrue(System.nanoTime() < fim, o); Thread.sleep(40) } }
    private fun <T> em(s: Int, o: String, f: suspend () -> T): T { val t = System.nanoTime(); return runBlocking { kotlinx.coroutines.withTimeoutOrNull(s * 1000L) { runCatching { f() } } ?: fail("$o: ainda preso depois de $s s") }.also { println("$o: ${(System.nanoTime() - t) / 1_000_000} ms") }.getOrThrow() }
    private suspend fun Http.de(m: String) = api(m, "/api/x", if (m == "GET") null else objeto("a" to 1)).txt("de")

    @Test fun `a porta aceita e fecha, a leitura segue pelo publico`() = comPonte { p, _, h -> assertEquals("casa", em(5, "antes") { h.de("GET") }); p.modo = Modo.FECHA; repeat(3) { assertEquals("publico", em(5, "fecha, leitura") { h.de("GET") }) } }
    @Test fun `a porta aceita e fica muda, a leitura segue pelo publico em segundos`() = comPonte { p, _, h -> assertEquals("casa", em(5, "antes") { h.de("GET") }); p.modo = Modo.MUDA; assertEquals("publico", em(12, "muda, leitura") { h.de("GET") }); assertEquals("publico", em(3, "muda, a seguinte") { h.de("GET") }) }
    @Test fun `o que muda dado nao se repete quando pode ter chegado, e o proximo vai pelo publico`() { for (modo in listOf(Modo.FECHA, Modo.MUDA)) comPonte { p, k, h ->
        p.modo = modo; if (modo == Modo.FECHA) k.endereco = p.base; val era = publico.vistos.size; assertFailsWith<SemRede> { em(12, "$modo, escrita") { h.de("POST") } }; assertEquals(era, publico.vistos.size, "$modo"); assertEquals("publico", em(3, "$modo, a seguinte") { h.de("POST") }); assertEquals(era + 1, publico.vistos.size) } }
    @Test fun `a conversa ao vivo presa e solta, e recomeca pelo publico`() {
        casa.s.stop(0); val s = HttpServer.create(InetSocketAddress("127.0.0.1", casa.s.address.port), 0); s.executor = java.util.concurrent.Executors.newCachedThreadPool { Thread(it).apply { isDaemon = true } }
        s.createContext("/saude") { x -> val b = casa.saude.toByteArray(); x.sendResponseHeaders(200, b.size.toLong()); x.responseBody.use { it.write(b) } }; s.createContext("/vivo") { x -> x.sendResponseHeaders(200, 0); x.responseBody.write("data: um\n\n".toByteArray()); x.responseBody.flush(); Thread.sleep(60_000) }; s.start()
        try { comPonte { p, _, h -> val r = h.aoVivo.newCall(okhttp3.Request.Builder().url(h.url("/vivo")).build()).execute(); assertEquals("data: um", r.body.source().readUtf8Line())
            p.modo = Modo.MUDA; val solta = java.util.concurrent.CompletableFuture<Throwable?>(); val t0 = System.nanoTime(); Thread { solta.complete(runCatching { repeat(3) { r.body.source().readUtf8Line() } }.exceptionOrNull()) }.apply { isDaemon = true; start() }
            assertTrue(runCatching { solta.get(12, java.util.concurrent.TimeUnit.SECONDS) }.getOrElse { fail("ao vivo: ainda presa depois de 12 s") } is java.io.IOException); println("ao vivo: ${(System.nanoTime() - t0) / 1_000_000} ms")
            h.aoVivo.newCall(okhttp3.Request.Builder().url(h.url("/vivo")).build()).execute().use { assertTrue("publico" in it.body.string()) } } } finally { s.stop(0) }
    }
    @Test fun `o caminho voltou a responder, e ele volta a usar`() = comPonte { p, k, h -> p.modo = Modo.FECHA; ate("largou") { k.endereco == null }; assertEquals("publico", em(3, "fora") { h.de("GET") }); p.modo = Modo.PASSA; ate("voltou") { k.endereco != null }; assertEquals("casa", em(5, "de volta") { h.de("GET") }) }
    @Test fun `resposta demorada com o caminho bom nao troca nada nem se repete`() {
        casa.s.stop(0); val n = java.util.concurrent.atomic.AtomicInteger(); val s = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0); s.executor = java.util.concurrent.Executors.newCachedThreadPool { Thread(it).apply { isDaemon = true } }
        s.createContext("/") { x -> val lento = x.requestURI.path != "/saude"; if (lento) { n.incrementAndGet(); Thread.sleep(3_000) }; val b = (if (lento) "{\"de\":\"casa\"}" else casa.saude).toByteArray(); x.sendResponseHeaders(200, b.size.toLong()); x.responseBody.use { it.write(b) } }; s.start()
        val k = CaminhoDeCasa("http://127.0.0.1:${s.address.port}", 200, 400); val h = Http(publico.base, Sessao(App()).also { it.token = "abc" }, k); val v = k.vigiar()
        try { ate("achou") { k.endereco != null }; assertEquals("casa", em(10, "demorada") { h.de("GET") }); assertEquals(1, n.get()); assertNotNull(k.endereco); assertEquals(0, publico.vistos.size) } finally { v.interrupt(); s.stop(0) }
    }
    @Test fun `quem desistiu do pedido nao derruba o caminho`() = comPonte { p, k, h -> casa.s.stop(0); val c = h.cliente.newCall(okhttp3.Request.Builder().url(h.url("/api/x")).build()); c.cancel(); assertFailsWith<java.io.IOException> { c.execute() }; assertEquals(0, publico.vistos.size) }
    @Test fun `so vale quem responde como o nosso servidor`() {
        assertTrue(Casa.atende(casa.base)); assertFalse(Casa.atende(publico.base)); val b = casa.base; casa.s.stop(0); assertFalse(Casa.atende(b))
        assertNull(Casa.endereco, "prova nenhuma acha o servidor do dono")
    }
}
