package app.minhavida.novo.pc

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.*

/** A entrada Painéis: um toque abre a página do notebook no navegador; sem resposta, um aviso, e nenhuma aba. */
@OptIn(ExperimentalTestApi::class)
class PaineisTest : ProvaDoNovoPc() {
    private val saiu = CopyOnWriteArrayList<String>()
    @BeforeTest fun liga() { android.content.Context.aoAbrirFora = { saiu += it } }
    @AfterTest fun tira() { android.content.Context.aoAbrirFora = null; paineisRespondem = ::responde }

    @Test fun `um clique no menu abre os paineis no navegador, com o endereco certo`() { cena(); paineisRespondem = { true }
        janela { clica("Painéis"); ate("abriu") { saiu.isNotEmpty() }; anda(); assertEquals(listOf("http://painel.local:8800"), saiu.toList()); assertTrue(ha("Painéis abertos no navegador")) } }

    @Test fun `sem resposta, avisa em linguagem simples e nao abre aba, e Tentar procura de novo`() { cena(); val vezes = AtomicInteger(); paineisRespondem = { vezes.incrementAndGet() > 1 }
        janela { clica("Painéis"); ate("avisou") { ha("Os painéis não responderam") }; anda(); foto("paineis-sem-resposta"); assertTrue(saiu.isEmpty(), "abriu uma aba morta: $saiu"); clica("Tentar"); ate("abriu na segunda") { saiu.size == 1 } } }

    @Test fun `demorou, diz que esta procurando, e o segundo clique nao abre duas abas`() { cena(); val solta = CountDownLatch(1); val vezes = AtomicInteger(); paineisRespondem = { vezes.incrementAndGet(); solta.await(20, TimeUnit.SECONDS); true }
        janela { clica("Painéis"); clica("Painéis"); ate("diz que procura") { ha("Procurando os painéis") }; solta.countDown(); ate("abriu") { saiu.isNotEmpty() }; anda(); assertEquals(1, saiu.size); assertEquals(1, vezes.get()); assertFalse(ha("Procurando os painéis")) } }

    @Test fun `a busca tambem leva aos paineis`() { cena(); paineisRespondem = { true }
        janela { tecla(Key.K, ctrl = true); anda(); onNode(isFocused()).performTextInput("paine"); anda(); foto("paineis-busca"); tecla(Key.Enter); ate("abriu") { saiu.size == 1 } } }

    @Test fun `responde so diz sim para pagina de verdade`() { val s = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0); s.createContext("/") { it.sendResponseHeaders(if (it.requestURI.path == "/erro") 500 else 200, -1); it.close() }; s.start(); val b = "http://127.0.0.1:${s.address.port}"
        try { assertTrue(responde(b)); assertFalse(responde("$b/erro")) } finally { s.stop(0) }; assertFalse(responde(b), "porta fechada"); assertFalse(responde("http://nao-existe.invalid:8800")) }
}
