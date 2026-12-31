package app.minhavida.dados

import android.app.Activity
import android.app.Application
import android.os.Bundle
import coil3.ImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import okhttp3.OkHttpClient
import android.content.ActivityNotFoundException
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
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

<<<<<<< ours
/** O app saiu da frente com mudanças por enviar: o Android termina mesmo com ele fechado. Não desiste enquanto houver o que mandar: a espera dobra a cada falha até 5 horas, e desistir deixaria a mudança presa até ele abrir o app. garantia = o envio posto na lista já na primeira tentativa que falha, com o app na tela. Tem nome próprio porque ao sair do app o outro é trocado por um novo, para tentar na hora, e o app morto no meio da troca ficava sem nenhum. */
fun enviarDepois(app: App, garantia: Boolean = false) {
    WorkManager.getInstance(app).enqueueUniqueWork(if (garantia) "enviar-garantia" else "enviar", if (garantia) ExistingWorkPolicy.KEEP else ExistingWorkPolicy.REPLACE,
=======
/** So na copia descartavel: o roteiro liga a falha por fora, com setprop debug.mv.<nome> 1. */
fun forca(k: String): Boolean = runCatching { ProcessBuilder("getprop", "debug.mv.$k").start().inputStream.bufferedReader().readText().trim() == "1" }.getOrDefault(false)
/** O app saiu da frente com mudanças por enviar: o Android termina mesmo com ele fechado. Não desiste enquanto houver o que mandar: a espera dobra a cada falha até 5 horas, e desistir deixaria a mudança presa até ele abrir o app. seFaltar = só se ainda não há um envio na lista: ao sair do app ele recomeça, para tentar na hora. */
fun enviarDepois(app: App, seFaltar: Boolean = false) {
    WorkManager.getInstance(app).enqueueUniqueWork("enviar", if (seFaltar) ExistingWorkPolicy.KEEP else ExistingWorkPolicy.REPLACE,
>>>>>>> theirs
        OneTimeWorkRequestBuilder<Enviar>().setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED)).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, java.time.Duration.ofSeconds(30)).build())
}
class Enviar(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val mv = (applicationContext as App).mv
        fun diz(q: String) = android.util.Log.i("WM-MVD", "$q tentativa=$runAttemptCount conta=${mv.sessao.token != null} pendentes=${mv.sincronia.pendentes.value} situacao=${mv.sincronia.situacao.value}")
        diz("comecou"); try { val r = fazer(); diz("resultado=$r"); return r } catch (e: Throwable) { diz("saiu com $e"); throw e }
    }
    suspend fun fazer(): Result = if ((applicationContext as App).mv.rodarSincronia()) Result.success() else Result.retry()
}

/** Aviso do sistema com o app fora da frente. No Android quem avisa é o push do servidor (avisos/Avisos.kt), que chega até com o app fechado. */
fun avisarFora(app: App, titulo: String, texto: String, destino: String) {}

/** Abre o login do Google no navegador; a volta chega por MainActivity (app.minhavida:/entrar). false = não há navegador. */
fun abrirLogin(c: Context, mv: Mv): Boolean = try { CustomTabsIntent.Builder().setShareState(CustomTabsIntent.SHARE_STATE_OFF).build().launchUrl(c, Uri.parse(mv.enderecoLogin())); true } catch (e: ActivityNotFoundException) { false }

/** Barra de rolagem só existe com mouse. */
@Composable fun BarraRolagem(estado: Any, modifier: Modifier) {}

/** Diálogo que ocupa a tela toda, por baixo das barras do sistema. */
fun telaToda() = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)

/** Diálogo pequeno. */
fun caixa() = DialogProperties()
/** No Android o Voltar já fecha o diálogo. */
@Composable fun FecharComEsc(fechar: () -> Unit) {}

/** Dentro de um diálogo de tela toda: sem escurecer o fundo e com os ícones do sistema claros. */
@Composable fun BarrasEscuras() {
    val v = LocalView.current; val janela = (v.parent as? DialogWindowProvider)?.window
    SideEffect { janela?.let { it.setDimAmount(0f); it.setWindowAnimations(0); WindowCompat.getInsetsController(it, v).run { isAppearanceLightStatusBars = false; isAppearanceLightNavigationBars = false } } }
}

/** Enquanto ele dita, a tela não apaga: apagada, o Android fecha o microfone. */
@Composable fun TelaAcesa() { val v = LocalView.current; androidx.compose.runtime.DisposableEffect(v) { v.keepScreenOn = true; onDispose { v.keepScreenOn = false } } }

/** O app saiu da tela ou voltou para ela. Quem chama já está com o app aberto. */
fun aoEntrarESair(app: App, entrou: () -> Unit, saiu: () -> Unit) {
    var telas = 1
    app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
        override fun onActivityStarted(a: Activity) { if (++telas == 1) entrou() }
        override fun onActivityStopped(a: Activity) { if (--telas == 0) saiu() }
        override fun onActivityCreated(a: Activity, b: Bundle?) {}
        override fun onActivityResumed(a: Activity) {}
        override fun onActivityPaused(a: Activity) {}
        override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
        override fun onActivityDestroyed(a: Activity) {}
    })
}

/** Imagens das conversas, com a sessão do app e cópia em disco. */
fun leitorDeImagens(app: App, cliente: () -> OkHttpClient): ImageLoader = ImageLoader.Builder(app).components { add(OkHttpNetworkFetcherFactory(callFactory = cliente)) }.build()
