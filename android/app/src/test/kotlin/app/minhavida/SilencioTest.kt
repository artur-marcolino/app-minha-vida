package app.minhavida

import android.app.*
import app.minhavida.avisos.Avisos
import app.minhavida.nucleo.Silencio
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Em silêncio a mensagem não chega ao Android e o pedido de aprovação chega com os botões (regra em nucleo/Silencio.kt). */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [29, 36], application = App::class)
class SilencioTest {
    private val app = RuntimeEnvironment.getApplication() as App; private val nm = app.getSystemService(NotificationManager::class.java)
    private fun mensagem(em: Long? = null) = Avisos.mostrar(app, """{"conversa":"conversa_1","titulo":"Gastos","texto":"Terminou."${if (em != null) ",\"em\":$em" else ""}}""")
    /** O silêncio como se tivesse começado há tantos minutos: o relógio do teste é o de verdade. */
    @Suppress("UNCHECKED_CAST") private fun comecouHa(min: Long) = Silencio.umaHora(System.currentTimeMillis() - min * 60_000).also { (app.mv.javaClass.getDeclaredField("_silencio").apply { isAccessible = true }.get(app.mv) as MutableStateFlow<Silencio>).value = it }
    private fun marcas() = nm.activeNotifications.map { it.tag }.sorted()

    @Test fun calaAMensagemENaoOPedido() {
        shadowOf(app as Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS); Avisos.canais(app)
        app.mv.silenciar(true); val s = app.mv.silencio.value; val p = app.mv.prefs
        assertEquals("guardado neste aparelho", s, Silencio(p.getLong("silencio.de", 0), p.getLong("silencio.ate", 0)))
        mensagem(); mensagem(System.currentTimeMillis()); comecouHa(59); mensagem(); assertEquals(emptyList<String>(), marcas())
        Avisos.mostrar(app, """{"conversa":"conversa_1","titulo":"Agenda","pedido":{"id":"p1","run":"run_abc12345","quem":"Publicar","motivo":"Apagar arquivo","comando":"rm a.txt"}}""")
        assertEquals(listOf("ok-p1"), marcas()); assertEquals(listOf("Aprovar", "Recusar"), nm.activeNotifications.single().notification.actions.map { it.title.toString() }); nm.cancelAll()
        val fim = comecouHa(61); mensagem(fim.ate - 1); assertEquals("ficou pronta no silêncio e só foi entregue depois", emptyList<String>(), marcas()); mensagem(); assertEquals("acabou sozinho", listOf("conv-conversa_1"), marcas()); nm.cancelAll()
        val s2 = comecouHa(10); app.mv.silenciar(false); mensagem(s2.de + 60_000); assertEquals("nem depois de voltar a avisar", emptyList<String>(), marcas())
        mensagem(System.currentTimeMillis()); assertEquals(listOf("conv-conversa_1"), marcas()); nm.cancelAll(); mensagem(); assertEquals("servidor que ainda não manda a hora", listOf("conv-conversa_1"), marcas())
    }
}
