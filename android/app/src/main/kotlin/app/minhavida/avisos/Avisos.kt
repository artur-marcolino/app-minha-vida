package app.minhavida.avisos

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import app.minhavida.App
import app.minhavida.MainActivity
import app.minhavida.R
import app.minhavida.nucleo.*
import kotlinx.coroutines.launch
import org.unifiedpush.android.connector.FailedReason
import org.unifiedpush.android.connector.PushService
import org.unifiedpush.android.connector.UnifiedPush
import org.unifiedpush.android.connector.data.PushEndpoint
import org.unifiedpush.android.connector.data.PushMessage

/**
 * Avisos da Rami e dos trabalhos. O servidor manda Web Push cifrado (src/push.js), como fazia com o navegador;
 * aqui chega pelo Google Play Services, sem Firebase e sem ninguém no caminho conseguir ler.
 */
object Avisos {
    private const val CANAL_RAMI = "rami"; private const val CANAL_TRABALHOS = "trabalhos"
    private val CONVERSA = Regex("^[A-Za-z0-9_-]{6,80}$")

    fun permitido(c: Context) = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun canais(c: Context) = c.getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(
        NotificationChannel(CANAL_RAMI, "Respostas da Rami", NotificationManager.IMPORTANCE_HIGH),
        NotificationChannel(CANAL_TRABALHOS, "Agentes", NotificationManager.IMPORTANCE_HIGH)))

    /** Chamado ao abrir o app: refaz o registro (o endereço pode mudar) se os avisos estão ligados. */
    suspend fun registrar(app: App): String? {
        val mv = app.mv
        if (mv.sessao.token == null || !mv.prefs.getBoolean("avisos", true) || !permitido(app)) return null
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
        val conversa = o.txt("conversa").takeIf { CONVERSA.matches(it) } ?: return
        val titulo = o.txt("titulo").replace(Regex("\\p{Cntrl}+"), " ").trim().take(60)
        val trab = o["trabalho"].obj()?.takeIf { CONVERSA.matches(it.txt("id")) }
        app.mv.chegouResposta(conversa)
        if (trab == null && app.mv.naTela == "conversa:$conversa") return // já está vendo
        if (!permitido(app)) return
        val falhou = trab?.txt("estado") == "falhou"; val pede = trab?.txt("estado") == "aprovar"
        val marca = if (trab != null) "trab-${trab.txt("id")}" else "conv-$conversa"
        val abrir = PendingIntent.getActivity(app, marca.hashCode(), Intent(app, MainActivity::class.java).setAction(marca).putExtra("destino", "RAMI|conversa:$conversa").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(app, if (trab != null) CANAL_TRABALHOS else CANAL_RAMI).setSmallIcon(R.drawable.ic_selo).setColor(app.getColor(R.color.rosa)).setContentIntent(abrir).setAutoCancel(true)
            .setContentTitle(if (trab != null) (if (pede) "Precisa do seu OK: " else if (falhou) "Agente falhou: " else "Agente terminou: ") + titulo.ifEmpty { "sem nome" } else titulo.ifEmpty { "Rami" })
            .setContentText(if (trab != null) (if (pede) "Toque para aprovar ou negar." else if (falhou) "Toque para ver o que aconteceu." else "Toque para ver o resultado.") else "Resposta pronta. Toque para abrir.")
            .setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_MESSAGE).build()
        app.getSystemService(NotificationManager::class.java).notify(marca, 1, n)
    }
    /** A conversa foi aberta: o aviso dela sai da barra. */
    fun limpar(c: Context, conversa: String) = c.getSystemService(NotificationManager::class.java).cancel("conv-$conversa", 1)
    /** O agente foi visto, respondido ou parado: o aviso dele também sai. */
    fun limparAgente(c: Context, agente: String) = c.getSystemService(NotificationManager::class.java).cancel("trab-$agente", 1)
}

class Recebedor : PushService() {
    private val app get() = application as App
    override fun onNewEndpoint(endpoint: PushEndpoint, instance: String) {
        val k = endpoint.pubKeySet ?: return
        app.mv.escopo.launch {
            try {
                app.mv.http.api("PUT", "/api/hermes/push", objeto("endpoint" to endpoint.url, "keys" to objeto("p256dh" to k.pubKey, "auth" to k.auth)))
                app.mv.prefs.edit { putString("avisos.endereco", endpoint.url) }
            } catch (e: Exception) { Log.w("Avisos", "registro não chegou ao servidor: ${e.message}") } // tenta de novo na próxima abertura
        }
    }
    override fun onMessage(message: PushMessage, instance: String) { if (message.decrypted) Avisos.mostrar(app, message.content.decodeToString()) }
    override fun onRegistrationFailed(reason: FailedReason, instance: String) { Log.w("Avisos", "registro recusado: $reason") }
    override fun onUnregistered(instance: String) { app.mv.prefs.edit { remove("avisos.endereco") } }
}
