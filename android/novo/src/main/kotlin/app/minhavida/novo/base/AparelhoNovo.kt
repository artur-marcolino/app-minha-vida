package app.minhavida.novo.base

import android.app.Activity
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import kotlinx.coroutines.CancellationException

/* O que muda de um sistema para o outro nas peças novas. O par do computador: desktop/.../novo/base/AparelhoNovoPc.kt. */

/** O gesto de voltar, com prévia. andando(quanto de 0 a 1, lado: +1 da esquerda, -1 da direita); com os três botões do Android, vai direto para voltou. */
@Composable fun GestoDeVoltar(ligado: Boolean, andando: (Float, Float) -> Unit, desistiu: () -> Unit, voltou: () -> Unit) {
    val a = rememberUpdatedState(andando); val d = rememberUpdatedState(desistiu); val v = rememberUpdatedState(voltou)
    PredictiveBackHandler(ligado) { eventos ->
        try { eventos.collect { a.value(it.progress, if (it.swipeEdge == BackEventCompat.EDGE_LEFT) 1f else -1f) }; v.value() } catch (e: CancellationException) { d.value(); throw e }
    }
}
/** Um carregador de letras só para desenhar fora da tela: no computador, o da interface não aguenta duas linhas de execução e troca a fonte de quem está na tela. */
fun letrasAParte(c: Context): androidx.compose.ui.text.font.FontFamily.Resolver = androidx.compose.ui.text.font.createFontFamilyResolver(c)
/** Com leitor de tela, as barras não se escondem. */
@Composable fun leitorDeTelaLigado(): Boolean {
    val m = LocalContext.current.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager ?: return false; var v by remember { mutableStateOf(m.isTouchExplorationEnabled) }
    DisposableEffect(m) { val o = AccessibilityManager.TouchExplorationStateChangeListener { v = it }; m.addTouchExplorationStateChangeListener(o); onDispose { m.removeTouchExplorationStateChangeListener(o) } }
    return v
}
/** "Remover animações" ligado no Android. */
@Composable fun menosMovimento(): Boolean { val c = LocalContext.current; return remember { Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f } }
/** Relógio e bateria escuros no tema claro, e o contrário. */
@Composable fun BarrasDoSistema(escuro: Boolean) { val v = LocalView.current; val a = LocalContext.current as? Activity ?: return; SideEffect { WindowCompat.getInsetsController(a.window, v).run { isAppearanceLightStatusBars = !escuro; isAppearanceLightNavigationBars = !escuro } } }
/** A tela de abertura do Android segue o tema escolhido no app (Android 12 em diante). */
fun avisarTemaAoSistema(c: Context, t: TemaEscolhido) { if (android.os.Build.VERSION.SDK_INT >= 31) c.getSystemService(android.app.UiModeManager::class.java).setApplicationNightMode(when (t) { TemaEscolhido.APARELHO -> android.app.UiModeManager.MODE_NIGHT_AUTO; TemaEscolhido.CLARO -> android.app.UiModeManager.MODE_NIGHT_NO; TemaEscolhido.ESCURO -> android.app.UiModeManager.MODE_NIGHT_YES }) }
/** A altura que o teclado vai ter quando acabar de abrir ou de fechar, em pixels: dá para se mexer uma vez só, em vez de a cada quadro. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable fun alvoDoTeclado(): Int = WindowInsets.imeAnimationTarget.getBottom(androidx.compose.ui.platform.LocalDensity.current)
/** A página do app nos ajustes do Android: é lá que uma permissão negada se libera. */
fun abrirAjustesDoApp(c: Context) { runCatching { c.startActivity(android.content.Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", c.packageName, null)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } }
