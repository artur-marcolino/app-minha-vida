package app.minhavida

import android.app.*
import android.os.Build
import android.os.Looper
import app.minhavida.avisos.Avisos
import com.sun.net.httpserver.HttpServer
import org.junit.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.net.*
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

/**
 * Os botões do pedido de aprovação, tocados de verdade, com o aparelho em cada estado: o que chega ao servidor e o que a notificação passa a dizer.
 * O servidor daqui responde no lugar do verdadeiro. O emulador prova o mesmo na tela de bloqueio: ferramentas/roteiros/trancado.py.
 */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [29, 30, 31, 36], application = App::class)
class RespostaTest {
    companion object {
        private val chegou = CopyOnWriteArrayList<String>(); private lateinit var servidor: HttpServer; private var antes: ProxySelector? = null
        @BeforeClass @JvmStatic fun ligar() {
            servidor = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply { createContext("/") { c -> val b = c.requestBody.readBytes().decodeToString(); if (c.requestURI.path.endsWith("/aprovacao")) chegou += c.requestURI.path + " " + b; c.sendResponseHeaders(200, 2); c.responseBody.use { it.write("{}".encodeToByteArray()) } }; start() }
            antes = ProxySelector.getDefault()
            ProxySelector.setDefault(object : ProxySelector() { override fun select(u: URI) = listOf(Proxy(Proxy.Type.HTTP, servidor.address)); override fun connectFailed(u: URI, a: SocketAddress, e: java.io.IOException) {} })
        }
        @AfterClass @JvmStatic fun desligar() { ProxySelector.setDefault(antes); servidor.stop(0) }
    }
    private val app = RuntimeEnvironment.getApplication() as App; private val nm = app.getSystemService(NotificationManager::class.java); private val trava = shadowOf(app.getSystemService(KeyguardManager::class.java))
    private val texto get() = nm.activeNotifications.singleOrNull()?.notification?.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
    private fun ate(s: Long = 8, f: () -> Boolean): Boolean { val fim = agora() + s * 1000; while (agora() < fim) { shadowOf(Looper.getMainLooper()).idleFor(20, TimeUnit.MILLISECONDS); if (f()) return true; Thread.sleep(20) }; return false }
    private fun pedir(id: String) {
        if (Build.VERSION.SDK_INT >= 33) shadowOf(app as Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        Avisos.canais(app); chegou.clear(); Avisos.mostrar(app, """{"conversa":"conversa_1","titulo":"Agenda","pedido":{"id":"$id","run":"run_abc12345","quem":"Publicar","motivo":"Apagar arquivo","comando":"rm a.txt"}}""")
    }
    private fun tocar(botao: String) = nm.activeNotifications.single().notification.actions.single { it.title == botao }.actionIntent.send()
    private fun resposta(id: String, escolha: String) = listOf("/api/hermes/execucoes/run_abc12345/aprovacao {\"request_id\":\"$id\",\"escolha\":\"$escolha\"}")
    private val versao get() = Build.VERSION.SDK_INT
    private fun agora() = System.nanoTime() / 1_000_000 // o relógio de parede dos testes fica parado (fotos/relogio.c)

    @Test fun bloqueadoAprovarNaoVale() {
        val id = "b$versao"; pedir(id); trava.setIsDeviceLocked(true); tocar("Aprovar")
        ate { chegou.isNotEmpty() || "Desbloqueie" in texto }; Thread.sleep(300)
        assertEquals("nada pode chegar ao servidor", emptyList<String>(), chegou.toList()); assertEquals("Desbloqueie o celular e toque em Aprovar de novo.", texto)
        // o mesmo botão continua valendo depois
        trava.setIsDeviceLocked(false); tocar("Aprovar"); assertTrue(ate { chegou.isNotEmpty() }); Thread.sleep(300); assertEquals(resposta(id, "once"), chegou.toList())
    }
    @Test fun bloqueadoRecusarVale() { val id = "r$versao"; pedir(id); trava.setIsDeviceLocked(true); tocar("Recusar"); assertTrue(ate { chegou.isNotEmpty() }); assertEquals(resposta(id, "deny"), chegou.toList()) }
    @Test fun desbloqueadoAprovaNaHora() { val id = "d$versao"; pedir(id); trava.setIsDeviceLocked(false); val t = agora(); tocar("Aprovar"); assertTrue(ate { chegou.isNotEmpty() }); assertTrue("sem espera", agora() - t < 1500); assertEquals(resposta(id, "once"), chegou.toList()) }
    /** Sem PIN, senha nem desenho o Android nunca se diz bloqueado, mesmo com a tela de bloqueio à vista: não há o que pedir. */
    @Test fun semPinAprova() { val id = "s$versao"; pedir(id); trava.setKeyguardLocked(true); trava.setIsDeviceSecure(false); trava.setIsDeviceLocked(false); tocar("Aprovar"); assertTrue(ate { chegou.isNotEmpty() }); assertEquals(resposta(id, "once"), chegou.toList()) }
    /** Do Android 12 em diante quem pede o PIN é o Android, e o toque chega um instante antes de ele se dar por desbloqueado. */
    @Test @Config(sdk = [31, 36]) fun recemDesbloqueadoAprova() { val id = "n$versao"; pedir(id); trava.setIsDeviceLocked(true); tocar("Aprovar"); Thread { Thread.sleep(700); trava.setIsDeviceLocked(false) }.start(); assertTrue(ate { chegou.isNotEmpty() }); assertEquals(resposta(id, "once"), chegou.toList()) }
}
