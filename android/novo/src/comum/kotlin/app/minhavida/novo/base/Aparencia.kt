package app.minhavida.novo.base

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.max

/** O que ele escolheu para a aparência, guardado neste aparelho. */
@Stable class Aparencia(private val c: Context, private val prefs: SharedPreferences) {
    var tema by mutableStateOf(prefs.getString("novo.tema", null)?.let { n -> TemaEscolhido.entries.find { it.name == n } } ?: TemaEscolhido.APARELHO); private set
    /** 1 é o tamanho do Android; vai até 1,3. */
    var letra by mutableFloatStateOf(prefs.getFloat("novo.letra", 1f)); private set
    var bichinho by mutableStateOf(prefs.getBoolean("novo.bichinho", true)); private set
    fun mudarLetra(v: Float) { letra = v; prefs.edit().putFloat("novo.letra", v).apply() }
    fun mudarBichinho(v: Boolean) { bichinho = v; prefs.edit().putBoolean("novo.bichinho", v).apply() }
    internal var revelar: ((Offset, () -> Unit) -> Unit)? = null
    /** O tema novo abre em círculo a partir do dedo (posição na janela), em 420 ms. */
    fun mudarTema(v: TemaEscolhido, dedo: Offset? = null) { if (v == tema) return; val f = { tema = v; prefs.edit().putString("novo.tema", v.name).apply(); avisarTemaAoSistema(c, v) }; val r = revelar; if (r != null && dedo != null) r(dedo, f) else f() }
}
val LocalAparencia = staticCompositionLocalOf<Aparencia> { error("sem Aparencia") }

/** Tema, letra e a troca em círculo. Tudo do app novo mora aqui dentro. */
@Composable fun ComAparencia(a: Aparencia, conteudo: @Composable () -> Unit) {
    val escuro = when (a.tema) { TemaEscolhido.APARELHO -> isSystemInDarkTheme(); TemaEscolhido.CLARO -> false; TemaEscolhido.ESCURO -> true }
    val calmo = menosMovimento(); val e = rememberCoroutineScope(); val camada = rememberGraphicsLayer(); var gravando by remember { mutableStateOf(false) }; var foto by remember { mutableStateOf<ImageBitmap?>(null) }; var centro by remember { mutableStateOf(Offset.Zero) }; val abre = remember { Animatable(0f) }
    SideEffect { a.revelar = if (calmo) null else { p, troca -> if (foto == null) e.launch { gravando = true; repeat(2) { withFrameNanos { } }; foto = runCatching { camada.toImageBitmap() }.getOrNull(); gravando = false; centro = p; abre.snapTo(0f); troca(); repeat(2) { withFrameNanos { } }; abre.animateTo(1f, muda(420)); foto = null } } }
    CompositionLocalProvider(LocalAparencia provides a, LocalCalmo provides calmo) { Tema(escuro, a.letra) {
        BarrasDoSistema(escuro)
        Box(Modifier.fillMaxSize().drawWithContent { if (gravando) { camada.record { this@drawWithContent.drawContent() }; drawLayer(camada) } else drawContent() }) { conteudo() }
        // a foto do tema velho, com um buraco redondo que cresce
        foto?.let { f -> Spacer(Modifier.fillMaxSize().drawBehind { val r = abre.value * hypot(max(centro.x, size.width - centro.x), max(centro.y, size.height - centro.y)); clipPath(Path().apply { addOval(Rect(centro, r)) }, ClipOp.Difference) { drawImage(f) } }) }
    } }
}
