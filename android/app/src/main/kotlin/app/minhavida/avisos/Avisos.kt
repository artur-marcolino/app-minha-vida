package app.minhavida.avisos

import android.Manifest
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import app.minhavida.BuildConfig
import app.minhavida.App
import app.minhavida.MainActivity
import app.minhavida.R
import app.minhavida.nucleo.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.unifiedpush.android.connector.FailedReason
import org.unifiedpush.android.connector.PushService
import org.unifiedpush.android.connector.UnifiedPush
import org.unifiedpush.android.connector.data.PushEndpoint
import org.unifiedpush.android.connector.data.PushMessage

/**
 * Avisos da Rami: as mensagens dela e os pedidos de aprovação, com botões. O servidor manda Web Push cifrado (src/push.js), como fazia com o navegador;
 * aqui chega pelo Google Play Services, sem Firebase e sem ninguém no caminho conseguir ler.
 */
object Avisos {
    private const val CANAL_RAMI = "rami"; private const val CANAL_PEDIDOS = "trabalhos"; private const val CANAL_APP = "app"
    /** Só o app novo mostra lembrete, compromisso e VR: é a versão 3 do registro, e o servidor não manda isso a quem se registra na 2. */
    private val DO_APP = BuildConfig.AVISOS >= 3
    private const val PRAZO = 9000L; private const val ESPERA = 3000 // o Android dá 10 s a quem responde a um botão com o app fechado: a espera pelo desbloqueio sai do mesmo prazo
    private val CONVERSA = Regex("^[A-Za-z0-9_-]{6,80}$")

    /** O app novo, instalado ao lado do atual, nasce com os avisos desligados: senão cada resposta avisaria duas vezes. */
    val DE_FABRICA = BuildConfig.APP.isEmpty()
    fun permitido(c: Context) = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun canais(c: Context) = c.getSystemService(NotificationManager::class.java).createNotificationChannels(listOfNotNull(
        NotificationChannel(CANAL_RAMI, "Respostas da Rami", NotificationManager.IMPORTANCE_HIGH),
        NotificationChannel(CANAL_PEDIDOS, "Pedidos de aprovação", NotificationManager.IMPORTANCE_HIGH),
        if (DO_APP) NotificationChannel(CANAL_APP, "Lembretes, agenda e VR", NotificationManager.IMPORTANCE_HIGH) else null))

    /** Chamado ao abrir o app: refaz o registro (o endereço pode mudar) se os avisos estão ligados. */
    suspend fun registrar(app: App): String? {
        val mv = app.mv
        if (mv.sessao.token == null || !mv.prefs.getBoolean("avisos", DE_FABRICA) || !permitido(app)) return null
        return try {
            val chave = mv.http.api("GET", "/api/hermes/push").txt("chave").trimEnd('=')
            if (chave.isEmpty()) return "O servidor ainda não tem a chave dos avisos."
            val d = UnifiedPush.getSavedDistributor(app) ?: UnifiedPush.getDistributors(app).let { l -> l.firstOrNull { it == app.packageName } ?: l.firstOrNull() } ?: return "Este aparelho não tem os serviços do Google para receber avisos."
            UnifiedPush.saveDistributor(app, d)
            UnifiedPush.register(app, vapid = chave)
            null
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { e.message }
    }
    suspend fun desligar(app: App) {
        val fim = app.mv.prefs.getString("avisos.endereco", null)
        if (fim != null) runCatching { app.mv.http.api("DELETE", "/api/hermes/push", objeto("endpoint" to fim)) }.onFailure { Log.w("Avisos", "servidor não soube do desligamento") }
        UnifiedPush.unregister(app); app.mv.prefs.edit { remove("avisos.endereco") }
    }

    fun mostrar(app: App, corpo: String) {
        val o = runCatching { lerJson(corpo).obj() }.getOrNull() ?: return
        o.txt("fora").takeIf { it.isNotEmpty() }?.let { limparPedido(app, it); return } // respondido em outro aparelho, ou vencido
        o["aviso"].obj()?.let { a -> if (DO_APP) AvisoDoApp.de(a)?.let { doApp(app, it) }; return }
        val conversa = o.txt("conversa").takeIf { CONVERSA.matches(it) } ?: return
        app.mv.chegouResposta(conversa)
        // com a conversa na tela o pedido chega sem som, mas chega: ele pode sair do app sem responder
        if (o["pedido"].obj() != null) { PedidoNoAviso.de(o)?.let { if (!Pedidos.respondido(it.id)) pedido(app, it, corpo, quieto = app.mv.naTela == "conversa:$conversa") }; return }
        if (app.mv.naTela == "conversa:$conversa" || !permitido(app)) return // já está vendo
        val texto = PedidoNoAviso.limpar(o.txt("texto"), 700).ifEmpty { "Resposta pronta. Toque para abrir." }
        por(app, "conv-$conversa", base(app, CANAL_RAMI, "conv-$conversa", "RAMI|conversa:$conversa").setContentTitle(PedidoNoAviso.limpar(o.txt("titulo").replace('\n', ' '), 60).ifEmpty { "Rami" })
            .setContentText(texto.replace('\n', ' ')).setStyle(NotificationCompat.BigTextStyle().bigText(texto)).setCategory(NotificationCompat.CATEGORY_MESSAGE))
    }

    /** Um mesmo id troca o anterior: a hora do lembrete mudou, ou o ritmo do VR foi refeito. */
    private fun doApp(app: App, a: AvisoDoApp) {
        if (!permitido(app)) return
        por(app, "app-${a.id}", base(app, CANAL_APP, "app-${a.id}", a.destino).setContentTitle(a.titulo).setContentText(a.texto.replace('\n', ' ')).setStyle(NotificationCompat.BigTextStyle().bigText(a.texto)).setCategory(NotificationCompat.CATEGORY_REMINDER))
    }

    private fun base(app: App, canal: String, marca: String, destino: String): NotificationCompat.Builder {
        val abrir = PendingIntent.getActivity(app, marca.hashCode(), Intent(app, MainActivity::class.java).setAction(marca).putExtra("destino", destino).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(app, canal).setSmallIcon(R.drawable.ic_selo).setColor(app.getColor(R.color.rosa)).setContentIntent(abrir).setAutoCancel(true).setPriority(NotificationCompat.PRIORITY_HIGH)
            // com a tela bloqueada e o conteúdo escondido nas configurações do Android, só isto aparece
            .setPublicVersion(NotificationCompat.Builder(app, canal).setSmallIcon(R.drawable.ic_selo).setColor(app.getColor(R.color.rosa)).setContentTitle(if (canal == CANAL_APP) "Minha Vida" else "Rami").setContentText(when (canal) { CANAL_PEDIDOS -> "Precisa do seu OK."; CANAL_APP -> "Aviso novo."; else -> "Mensagem nova." }).build())
    }
    private fun por(app: App, marca: String, n: NotificationCompat.Builder) = app.getSystemService(NotificationManager::class.java).notify(marca, 1, n.build())

    /** recado: o que houve com a resposta. botoes = false: já não há o que responder. corpo volta inteiro no botão, para o app fechado saber responder. */
    private fun pedido(app: App, p: PedidoNoAviso, corpo: String, recado: String = "", botoes: Boolean = true, quieto: Boolean = false, some: Long = 0) {
        if (!permitido(app)) return
        val marca = "ok-${p.id}"; val texto = listOf(recado, p.tudo).filter { it.isNotEmpty() }.joinToString("\n")
        val n = base(app, CANAL_PEDIDOS, marca, "RAMI|conversa:${p.conversa}").setContentTitle(p.nome).setContentText(recado.ifEmpty { p.resumo }).setStyle(NotificationCompat.BigTextStyle().bigText(texto)).setSilent(quieto)
            // aberto, fica até ser respondido: o Android junta os avisos do app num grupo, e tocar no grupo limparia este junto
            .setOngoing(botoes).setAutoCancel(!botoes).setGroup(if (botoes) marca else null)
        if (some > 0) n.setTimeoutAfter(some)
        if (botoes) for (sim in listOf(true, false)) {
            val i = Intent(app, Resposta::class.java).setAction(if (sim) Resposta.SIM else Resposta.NAO).putExtra("corpo", corpo).setData(android.net.Uri.fromParts("pedido", p.id, null)) // cada pedido tem o seu botão
            val a = NotificationCompat.Action.Builder(0, if (sim) "Aprovar" else "Recusar", PendingIntent.getBroadcast(app, if (sim) 1 else 2, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            n.addAction(a.setAuthenticationRequired(sim).build()) // o Android que sabe pede o desbloqueio e só então entrega o toque; quem garante é liberado()
        }
        por(app, marca, n)
    }
    /**
     * Com o celular bloqueado (PIN, senha ou desenho), aprovar espera o dono. A conferência fica aqui, por onde todo toque passa, e não só no botão.
     * Recusar não autoriza nada e vale sempre; sem PIN configurado o Android nunca se diz bloqueado, e aprovar vale direto.
     */
    private suspend fun liberado(c: Context): Boolean {
        val trava = c.getSystemService(KeyguardManager::class.java)
        // do 12 em diante o toque chega logo depois do PIN, um instante antes de o Android se dar por desbloqueado (até 1,5 s no 17, medido em 10 vezes no emulador)
        if (Build.VERSION.SDK_INT >= 31) repeat(ESPERA / 100) { if (!trava.isDeviceLocked) return true; delay(100) }
        return !trava.isDeviceLocked
    }
    suspend fun responder(app: App, corpo: String, sim: Boolean) {
        val p = runCatching { lerJson(corpo).obj() }.getOrNull()?.let { PedidoNoAviso.de(it) } ?: return
        if (Pedidos.respondido(p.id)) return
        val t = SystemClock.elapsedRealtime()
        if (sim && !liberado(app)) return pedido(app, p, corpo, "Desbloqueie o celular e toque em Aprovar de novo.", quieto = true)
        pedido(app, p, corpo, "Enviando sua resposta.", botoes = false, quieto = true)
        val (como, texto) = Pedidos.responder(app.mv, p, sim, prazo = PRAZO - (SystemClock.elapsedRealtime() - t))
        when (como) {
            Volta.FOI -> pedido(app, p, corpo, texto, botoes = false, quieto = true, some = 4000)
            Volta.ACABOU -> pedido(app, p, corpo, texto, botoes = false)
            Volta.NAO_FOI -> pedido(app, p, corpo, texto)
            Volta.REPETIDO -> {}
        }
    }
    /** A conversa foi aberta: o aviso dela sai da barra. */
    fun limpar(c: Context, conversa: String) = c.getSystemService(NotificationManager::class.java).cancel("conv-$conversa", 1)
    /** O pedido foi respondido: o aviso dele também sai. */
    fun limparPedido(c: Context, pedido: String) = c.getSystemService(NotificationManager::class.java).cancel("ok-$pedido", 1)
}

/** Os botões da notificação, inclusive com o app fechado. Só este app consegue chamar (exported=false). */
class Resposta : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val app = c.applicationContext as App; val corpo = i.getStringExtra("corpo") ?: return; val sim = when (i.action) { SIM -> true; NAO -> false; else -> return }
        val fim = goAsync()
        app.mv.escopo.launch { try { Avisos.responder(app, corpo, sim) } finally { fim.finish() } }
    }
    companion object { const val SIM = "app.minhavida.APROVAR"; const val NAO = "app.minhavida.RECUSAR" }
}

class Recebedor : PushService() {
    private val app get() = application as App
    override fun onNewEndpoint(endpoint: PushEndpoint, instance: String) {
        val k = endpoint.pubKeySet ?: return
        app.mv.escopo.launch {
            try {
                app.mv.http.api("PUT", "/api/hermes/push", objeto("endpoint" to endpoint.url, "keys" to objeto("p256dh" to k.pubKey, "auth" to k.auth), "versao" to BuildConfig.AVISOS))
                app.mv.prefs.edit { putString("avisos.endereco", endpoint.url) }
            } catch (e: Exception) { Log.w("Avisos", "registro não chegou ao servidor: ${e.message}") } // tenta de novo na próxima abertura
        }
    }
    override fun onMessage(message: PushMessage, instance: String) { if (message.decrypted) Avisos.mostrar(app, message.content.decodeToString()) }
    override fun onRegistrationFailed(reason: FailedReason, instance: String) { Log.w("Avisos", "registro recusado: $reason") }
    override fun onUnregistered(instance: String) { app.mv.prefs.edit { remove("avisos.endereco") } }
}
