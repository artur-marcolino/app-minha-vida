package app.minhavida.novo

import android.Manifest
import android.app.*
import app.minhavida.App
import app.minhavida.BuildConfig
import app.minhavida.avisos.Avisos
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Lembrete, compromisso que só existe no app e VR chegam pelo push como { aviso: ... } (src/avisos-app.js). Só o app novo os mostra; o atual se registra na versão 2 e nem os recebe. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [29, 36], application = App::class)
class AvisosDoNovoTest {
    private val app = RuntimeEnvironment.getApplication() as App; private val nm = app.getSystemService(NotificationManager::class.java)
    private val postos get() = nm.activeNotifications.associate { it.tag to it.notification }
    private fun chega(corpo: String) { if (android.os.Build.VERSION.SDK_INT >= 33) shadowOf(app as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS); Avisos.canais(app); Avisos.mostrar(app, corpo) }
    private fun Notification.dizem() = extras.getCharSequence(Notification.EXTRA_TITLE).toString() to extras.getCharSequence(Notification.EXTRA_TEXT).toString()
    private fun Notification.leva() = shadowOf(contentIntent).savedIntent.getStringExtra("destino")

    @Test fun oRegistroPedeAVersao3() = assertEquals(3, BuildConfig.AVISOS)
    @Test fun oVrLevaAoVr() {
        chega("""{"aviso":{"id":"vr-2026-12","titulo":"VR","texto":"Neste ritmo, acaba no dia 20.","abrir":"vr"}}""")
        val n = postos.getValue("app-vr-2026-12"); assertEquals("VR" to "Neste ritmo, acaba no dia 20.", n.dizem()); assertEquals("FINANCAS|vr", n.leva()); assertEquals("app", n.channelId)
        assertEquals("a tela bloqueada não mostra valores", "Aviso novo.", n.publicVersion.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
    }
    @Test fun oLembreteLevaAoDia() { chega("""{"aviso":{"id":"lem-1-2027-01-12T09:00","titulo":"Lembrete","texto":"Pagar o boleto","abrir":"dia:2027-01-12"}}"""); assertEquals("AGENDA|dia:2027-01-12", postos.values.single().leva()) }
    @Test fun oMesmoIdTrocaOAnteriorEOutroNao() {
        for (t in listOf("a", "b")) chega("""{"aviso":{"id":"x","titulo":"T","texto":"$t","abrir":"vr"}}"""); assertEquals("b", postos.values.single().dizem().second)
        chega("""{"aviso":{"id":"y","titulo":"T","texto":"c","abrir":"vr"}}"""); assertEquals(setOf("app-x", "app-y"), postos.keys)
    }
    @Test fun enderecoEstranhoSoAbreOApp() { chega("""{"aviso":{"id":"x","titulo":"","texto":"oi","abrir":"dia:../../RAMI|conversa:abc"}}"""); val n = postos.values.single(); assertEquals("", n.leva()); assertEquals("Minha Vida", n.dizem().first) }
    @Test fun semIdNaoVira() { chega("""{"aviso":{"titulo":"T","texto":"oi","abrir":"vr"}}"""); assertTrue(postos.isEmpty()) }
    @Test fun aRespostaDaRamiContinuaIgual() { chega("""{"conversa":"conversa_1","titulo":"Gastos","texto":"Terminou."}"""); val n = postos.getValue("conv-conversa_1"); assertEquals("RAMI|conversa:conversa_1", n.leva()); assertEquals("rami", n.channelId) }
}
