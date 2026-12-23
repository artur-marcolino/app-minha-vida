package app.minhavida.dados

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.work.*
import app.minhavida.App

/* O que muda de um sistema para o outro. A versão de computador tem o par em desktop/.../AparelhoPc.kt. */

const val NO_COMPUTADOR = false

/** Chama f sempre que a internet volta. */
fun aoVoltarARede(ctx: Context, f: () -> Unit) = ctx.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() { override fun onAvailable(network: Network) = f() })

/** O app saiu da frente com mudanças por enviar: o Android termina mesmo com ele fechado. */
fun enviarDepois(app: App) {
    WorkManager.getInstance(app).enqueueUniqueWork("enviar", ExistingWorkPolicy.REPLACE,
        OneTimeWorkRequestBuilder<Enviar>().setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED)).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, java.time.Duration.ofSeconds(30)).build())
}
class Enviar(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result = if ((applicationContext as App).mv.rodarSincronia()) Result.success() else if (runAttemptCount < 8) Result.retry() else Result.failure()
}

/** Diálogo que ocupa a tela toda, por baixo das barras do sistema. */
fun telaToda() = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)

/** Dentro de um diálogo de tela toda: sem escurecer o fundo e com os ícones do sistema claros. */
@Composable fun BarrasEscuras() {
    val v = LocalView.current; val janela = (v.parent as? DialogWindowProvider)?.window
    SideEffect { janela?.let { it.setDimAmount(0f); it.setWindowAnimations(0); WindowCompat.getInsetsController(it, v).run { isAppearanceLightStatusBars = false; isAppearanceLightNavigationBars = false } } }
}
