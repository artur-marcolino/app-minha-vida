package app.minhavida

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.*

/** A espera das provas do computador: até o app terminar o que está fazendo, e nem um pouco além. */
class SossegaTest {
    private fun ms(f: () -> Unit): Long { val t = System.nanoTime(); f(); return (System.nanoTime() - t) / 1_000_000 }

    /** A conversa ao vivo fica com a conexão aberta, à espera do servidor. O Java diz que essa linha trabalha, e cada foto custava 15 s: 13 minutos numa rodada só. */
    @Test fun conexaoAbertaSemNadaChegandoNaoSegura() {
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { s -> val c = Socket(s.inetAddress, s.localPort); val o = s.accept(); val lendo = AtomicBoolean()
            CoroutineScope(Dispatchers.IO).launch { lendo.set(true); runCatching { c.getInputStream().read() } }
            while (!lendo.get()) Thread.sleep(5); Thread.sleep(200); val t = ms { sossega() }; o.close(); c.close(); assertTrue(t < 1000, "esperou $t ms por uma conexão parada") }
    }
    @Test fun esperaAContaQueOAppEstaFazendo() {
        val fim = AtomicBoolean(); val foi = AtomicBoolean()
        CoroutineScope(Dispatchers.Default).launch { foi.set(true); val ate = System.nanoTime() + 700_000_000; var x = 0L; while (System.nanoTime() < ate) x++; fim.set(x > 0) }
        while (!foi.get()) Thread.sleep(1); sossega(); assertTrue(fim.get(), "voltou antes de a conta acabar")
    }
    @Test fun esperaARespostaQueJaVem() {
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { s -> val c = Socket(s.inetAddress, s.localPort); val o = s.accept(); val chegou = AtomicBoolean(); val lendo = AtomicBoolean()
            CoroutineScope(Dispatchers.IO).launch { lendo.set(true); c.getInputStream().read(); chegou.set(true) }
            while (!lendo.get()) Thread.sleep(1); Thread { Thread.sleep(40); o.getOutputStream().apply { write(1); flush() } }.start(); sossega(); o.close(); c.close(); assertTrue(chegou.get(), "voltou antes de a resposta chegar") }
    }
}
