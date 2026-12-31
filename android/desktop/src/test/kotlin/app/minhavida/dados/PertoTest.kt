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
    private val caminho = object : Perto { override var endereco: String? = null; var quedas = 0; override fun caiu() { endereco = null; quedas++ } }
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
    @Test fun `so vale quem responde como o nosso servidor`() {
        assertTrue(Casa.atende(casa.base)); assertFalse(Casa.atende(publico.base)); val b = casa.base; casa.s.stop(0); assertFalse(Casa.atende(b))
        assertNull(Casa.endereco, "prova nenhuma acha o servidor do dono")
    }
}
