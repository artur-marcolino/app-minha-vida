package app.minhavida

import android.app.*
import android.content.Context
import android.os.Build
import androidx.work.*
import androidx.work.testing.WorkManagerTestInitHelper
import app.minhavida.avisos.Avisos
import app.minhavida.dados.enviarDepois
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/**
 * O que o app entrega ao Android em cada aviso e em cada trabalho em segundo plano: canal, textos, o que aparece com a tela bloqueada, botões e para onde vão.
 * Compara com src/test/avisos-<versão do Android>.txt, da mais antiga que o app aceita à mais nova que este teste tem. Mudou de propósito? Confira a diferença e grave com -Pmv.fotos=gravar.
 */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [29, 33, 36], application = App::class)
class AvisosTest {
    private val app = RuntimeEnvironment.getApplication() as App; private val nm = app.getSystemService(NotificationManager::class.java)

    private fun destino(p: PendingIntent?): String = p?.let { shadowOf(it) }?.let { s -> val i = s.savedIntent
        "${if (s.isActivityIntent) "tela" else if (s.isBroadcastIntent) "receptor" else "outro"} ${i.component?.className} ação=${i.action} dado=${i.data} extras=${i.extras?.keySet()?.sorted()?.associateWith { k -> i.getStringExtra(k)?.take(60) }} marcas=${i.flags} pedido=${s.requestCode} fixo=${fixo(p)}" } ?: "nada"
    private fun fixo(p: PendingIntent) = if (Build.VERSION.SDK_INT >= 31) p.isImmutable else shadowOf(p).flags and PendingIntent.FLAG_IMMUTABLE != 0
    @Suppress("DEPRECATION") private fun conta(n: Notification): String {
        fun t(x: Notification, k: String) = x.extras.getCharSequence(k)
        return buildString {
            appendLine("  canal=${n.channelId} categoria=${n.category} grupo=${n.group} prioridade=${n.priority} visibilidade=${n.visibility} fica=${n.flags and Notification.FLAG_ONGOING_EVENT != 0} sai ao tocar=${n.flags and Notification.FLAG_AUTO_CANCEL != 0} some em=${n.timeoutAfter} grupo avisa=${n.groupAlertBehavior}")
            appendLine("  título=${t(n, Notification.EXTRA_TITLE)}\n  texto=${t(n, Notification.EXTRA_TEXT)}\n  inteiro=${t(n, Notification.EXTRA_BIG_TEXT).toString().replace("\n", " / ")}")
            appendLine("  tocar: ${destino(n.contentIntent)}")
            appendLine("  tela bloqueada: ${n.publicVersion?.let { "${t(it, Notification.EXTRA_TITLE)}: ${t(it, Notification.EXTRA_TEXT)}, ${it.actions?.size ?: 0} botões" }}")
            for (a in n.actions.orEmpty()) appendLine("  botão ${a.title}: pede desbloqueio=${if (Build.VERSION.SDK_INT >= 31) a.isAuthenticationRequired else "não existe"} ${destino(a.actionIntent)}")
        }
    }
    @Test fun oQueVaiParaOAndroid() {
        if (Build.VERSION.SDK_INT >= 33) shadowOf(app as Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        WorkManagerTestInitHelper.initializeTestWorkManager(app); Avisos.canais(app)
        val r = StringBuilder(); for (c in nm.notificationChannels.sortedBy { it.id }) r.appendLine("canal ${c.id}: ${c.name}, importância ${c.importance}, bloqueada=${c.lockscreenVisibility}, vibra=${c.shouldVibrate()}, bolinha=${c.canShowBadge()}")
        val pedido = """{"conversa":"conversa_1","titulo":"Agenda","pedido":{"id":"p1","run":"run_abc12345","quem":"Publicar","motivo":"Apagar arquivo","comando":"rm a.txt"}}"""
        fun passo(nome: String, corpo: String) { Avisos.mostrar(app, corpo); r.appendLine("\n$nome"); for (s in nm.activeNotifications.sortedBy { it.tag }) r.append(" ${s.tag} ${s.id}\n${conta(s.notification)}"); if (nm.activeNotifications.isEmpty()) r.appendLine("  nenhum aviso") }
        passo("mensagem", """{"conversa":"conversa_1","titulo":"Gastos\nde dezembro","texto":"Terminou.\nSão R$ 10,00."}""")
        passo("mensagem sem texto, na mesma conversa", """{"conversa":"conversa_1"}""")
        nm.cancelAll(); passo("pedido", pedido); passo("outro pedido", pedido.replace("p1", "p2").replace("conversa_1", "conversa_2")); passo("p1 respondido em outro aparelho", """{"fora":"p1"}"""); nm.cancelAll()
        passo("conversa inválida", """{"conversa":"../x","texto":"oi"}"""); passo("lixo", "nada")
        app.mv.naTela = "conversa:conversa_1"; passo("mensagem da conversa que está na tela", """{"conversa":"conversa_1","texto":"oi"}"""); passo("pedido da conversa que está na tela", pedido); nm.cancelAll(); app.mv.naTela = ""
        Avisos.mostrar(app, pedido); Avisos.mostrar(app, """{"conversa":"conversa_1","texto":"oi"}"""); Avisos.limpar(app, "conversa_1"); r.appendLine("\nabrir a conversa deixa: ${nm.activeNotifications.map { it.tag }}"); Avisos.limparPedido(app, "p1"); r.appendLine("responder o pedido deixa: ${nm.activeNotifications.map { it.tag }}")
        enviarDepois(app); enviarDepois(app)
        for (w in WorkManager.getInstance(app).getWorkInfosForUniqueWork("enviar").get()) r.appendLine("\nenviar depois: ${w.state} rede=${w.constraints.requiredNetworkType} carregando=${w.constraints.requiresCharging()} parado=${w.constraints.requiresDeviceIdle()} bateria=${w.constraints.requiresBatteryNotLow()} espera=${w.initialDelayMillis}")
        val f = File("src/test/avisos-${Build.VERSION.SDK_INT}.txt"); if (System.getProperty("roborazzi.test.record") == "true") f.writeText(r.toString())
        assertEquals("o que vai para o Android mudou: confira e grave de novo", f.readText(), r.toString())
    }
}
