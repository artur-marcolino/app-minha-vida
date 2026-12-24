package app.minhavida

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.os.Build
import app.minhavida.avisos.Avisos
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import androidx.core.content.edit
import app.minhavida.dados.Mv

/** Em silêncio a mensagem da Rami não vira aviso, nem depois; o pedido de aprovação vira, com os botões. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [29, 36], application = App::class)
class SilencioTest {
    private val app = RuntimeEnvironment.getApplication() as App; private val nm = app.getSystemService(NotificationManager::class.java)
    private val avisos get() = nm.activeNotifications.map { it.tag }.sorted()
    private fun mensagem(n: Int, em: Long = 0, saiu: Long = 0) = """{"conversa":"conversa_$n","titulo":"Gastos","texto":"Terminou.","em":$em,"saiu":$saiu}"""
    private val pedido = """{"conversa":"conversa_9","titulo":"Agenda","pedido":{"id":"p1","run":"run_abc12345","quem":"Publicar","motivo":"Apagar arquivo","comando":"rm a.txt"}}"""

    @Test fun mensagemCaladaEPedidoComBotoes() {
        if (Build.VERSION.SDK_INT >= 33) shadowOf(app as Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        Avisos.receber(app, mensagem(1)); assertEquals(listOf("conv-conversa_1"), avisos); nm.cancelAll()
        app.mv.silenciar(); val s = app.mv.silencio.value; assertEquals("o app reaberto lê o mesmo silêncio", s, Mv(app).silencio.value)
        Avisos.receber(app, mensagem(1)); Avisos.receber(app, pedido); assertEquals(listOf("ok-p1"), avisos)
        val n: Notification = nm.activeNotifications.single().notification; assertEquals(listOf("Aprovar", "Recusar"), n.actions.map { "${it.title}" }); nm.cancelAll()
        // acabou há 10 s: a que terminou antes disso e chega agora segue sem aviso; a de depois avisa
        val agora = System.currentTimeMillis(); app.mv.prefs.edit(commit = true) { putLong("silencio.de", agora - 3_610_000); putLong("silencio.ate", agora - 10_000) }
        val mv = Mv(app); App::class.java.declaredFields.firstOrNull { it.type == Mv::class.java }?.apply { isAccessible = true }?.set(app, mv)
        Avisos.receber(app, mensagem(2, em = agora - 12_000, saiu = agora)); assertEquals(emptyList<String>(), avisos)
        Avisos.receber(app, mensagem(3, em = agora - 5_000, saiu = agora)); assertEquals(listOf("conv-conversa_3"), avisos)
    }
    @Test fun voltarAAvisar() {
        if (Build.VERSION.SDK_INT >= 33) shadowOf(app as Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        app.mv.silenciar(); app.mv.voltarAAvisar(); Avisos.receber(app, mensagem(1)); assertEquals(listOf("conv-conversa_1"), avisos)
    }
}
