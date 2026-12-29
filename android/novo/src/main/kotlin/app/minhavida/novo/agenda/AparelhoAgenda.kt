package app.minhavida.novo.agenda

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.work.*
import app.minhavida.App

/* O que muda de um sistema para o outro na Agenda. O par do computador: desktop/.../novo/agenda/AparelhoAgendaPc.kt. */

/** O app saiu da frente com mudanças na fila do Google: o Android manda mesmo com ele fechado, inclusive o que esperava o Desfazer. */
internal fun mandarTudoDepois(c: Context, naFila: Int) { if (naFila > 0) WorkManager.getInstance(c).enqueueUniqueWork("agenda", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<EnviarAgenda>().setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED)).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, java.time.Duration.ofSeconds(30)).build()) }
class EnviarAgenda(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result { val mv = (applicationContext as App).mv; return if (AgendaViva.de(mv, applicationContext).mandarTudo()) Result.success() else if (runAttemptCount < 8) Result.retry() else Result.failure() }
}
/** Abre fora do app. false = não há quem abra. */
internal fun abrirFora(c: Context, url: String): Boolean = runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
internal fun abrirMapa(c: Context, lugar: String): Boolean = abrirFora(c, "geo:0,0?q=" + Uri.encode(lugar)) || abrirFora(c, "https://www.google.com/maps/search/?api=1&query=" + Uri.encode(lugar))
internal enum class Seta { NORMAL, MAO, PEGOU, ALTURA, LADO, TEXTO }
internal fun seta(s: Seta): PointerIcon = when (s) { Seta.MAO, Seta.PEGOU -> PointerIcon.Hand; Seta.TEXTO -> PointerIcon.Text; else -> PointerIcon.Default }

/** No celular quem cuida disso é mandarTudoDepois. */
internal fun aoFecharOPrograma(f: () -> Unit) {}
