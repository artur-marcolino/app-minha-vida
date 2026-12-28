package app.minhavida.novo.financas

import androidx.compose.runtime.*
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.LayoutDirection
import app.minhavida.novo.base.LocalCalmo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Molas em grupo: muitos valores, um quadro só (os da coluna, os do futuro). Cada valor guarda a velocidade quando o destino muda no meio.
 * Cada valor avisa só quem o lê: mexer no teto não redesenha as linhas. Leia no desenho ou na colocação; no corpo, a função se refaria a cada quadro.
 */
@Stable internal class Molas(private val rigidez: Double, private val amortece: Double, private val escopo: CoroutineScope, private val calmo: Boolean) {
    private class V(var x: Double, var a: Double, val folga: Double) { var v = 0.0; val visto = mutableDoubleStateOf(x); fun mostra() { visto.doubleValue = x } }
    private val m = LinkedHashMap<String, V>(); private var nasceu by mutableIntStateOf(0); private var quantos = 0; private var job: Job? = null
    /** Quando tudo pousa. */ var aoPousar: (() -> Unit)? = null
    fun tem(k: String) = k in m
    operator fun get(k: String): Double { val v = m[k]; if (v == null) { nasceu; return 0.0 }; return v.visto.doubleValue }
    fun destino(k: String): Double = m[k]?.a ?: 0.0
    val andando get() = job?.isActive == true
    /** folga: a distância em que o valor já pousou. */
    private fun de(k: String, x: Double, folga: Double) = m[k] ?: V(x, x, folga).also { m[k] = it; nasceu = ++quantos }
    /** Vai de onde está até o novo destino. Valor que ainda não existe já nasce lá. */
    fun vai(k: String, a: Double, folga: Double = .05) { val v = de(k, a, folga); if (v.a == a && v.x == a) return; v.a = a; if (calmo) { v.x = a; v.v = 0.0; v.mostra() } else liga() }
    /** Já está lá: é o dedo quem manda. */
    fun poe(k: String, x: Double, folga: Double = .05) { val v = de(k, x, folga); v.x = x; v.a = x; v.v = 0.0; v.mostra() }
    /** Começa em outro ponto, sem mudar o destino. Só anda depois de solta(). */
    fun parte(k: String, x: Double) { m[k]?.let { it.x = x; it.v = 0.0; it.mostra() } }
    fun solta() = liga()
    private fun liga() { if (job?.isActive == true) return
        job = escopo.launch { val escala = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
            if (escala == 0f) { for (v in m.values) { v.x = v.a; v.v = 0.0; v.mostra() } } else { var t0 = 0L; var vivo = true
                while (vivo) withFrameNanos { t -> vivo = passo(if (t0 == 0L) 1 / 120.0 else ((t - t0) / 1e9 / escala).coerceAtMost(.064)); t0 = t } }
            aoPousar?.invoke() } }
    private fun passo(dt0: Double): Boolean { var dt = dt0; val c = 2 * amortece * sqrt(rigidez); var vivo = false
        while (dt > 1e-9) { val h = minOf(dt, 1 / 240.0); for (v in m.values) if (v.x != v.a || v.v != 0.0) { v.v += (-rigidez * (v.x - v.a) - c * v.v) * h; v.x += v.v * h }; dt -= h }
        for (v in m.values) if (v.x != v.a || v.v != 0.0) { if (abs(v.x - v.a) < v.folga && abs(v.v) < v.folga * 14) { v.x = v.a; v.v = 0.0 } else vivo = true; v.mostra() }
        return vivo }
}
@Composable internal fun rememberMolas(rigidez: Double, amortece: Double = 1.0): Molas { val e = rememberCoroutineScope(); val calmo = LocalCalmo.current; return remember(calmo) { Molas(rigidez, amortece, e, calmo) } }

/** Números desenhados algarismo a algarismo, medidos uma vez: mudam a cada quadro sem medir texto nem refazer a tela. O que não é algarismo (" mil") é medido inteiro e guardado. */
@Stable internal class Algarismos(private val mede: TextMeasurer, val estilo: TextStyle) {
    private val g = HashMap<String, TextLayoutResult>()
    private fun de(s: String) = g.getOrPut(s) { mede.measure(s, estilo, maxLines = 1, softWrap = false) }
    private fun largo(r: TextLayoutResult, s: String) = r.getHorizontalPosition(s.length, true)
    private inline fun partes(t: String, f: (String) -> Unit) { var i = 0; while (i < t.length) { val c = t[i]; if (c in '0'..'9' || c == '.' || c == ',' || c == '-') { f(LETRAS[c.code]); i++ } else { var j = i + 1; while (j < t.length && t[j] !in '0'..'9' && t[j] != '.' && t[j] != ',') j++; f(t.substring(i, j)); i = j } } }
    fun largura(t: String): Float { var w = 0f; partes(t) { w += largo(de(it), it) }; return w }
    val altura: Float get() = de("0").size.height.toFloat()
    fun DrawScope.escreve(t: String, x: Float, y: Float, cor: Color, alpha: Float = 1f) { var px = x; partes(t) { val r = de(it); drawText(r, cor, Offset(px, y), alpha); px += largo(r, it) } }
    /** Terminando em x. */
    fun DrawScope.escreveAte(t: String, x: Float, y: Float, cor: Color, alpha: Float = 1f) = escreve(t, x - largura(t), y, cor, alpha)
    private companion object { val LETRAS = Array(128) { it.toChar().toString() } }
}
@Composable internal fun rememberAlgarismos(estilo: TextStyle): Algarismos { val d = LocalDensity.current; val f = LocalFontFamilyResolver.current; return remember(d.density, d.fontScale, f, estilo) { Algarismos(TextMeasurer(f, d, LayoutDirection.Ltr, 0), estilo) } }
