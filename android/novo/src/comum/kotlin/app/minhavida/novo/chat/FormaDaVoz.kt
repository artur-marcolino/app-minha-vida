package app.minhavida.novo.chat

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import app.minhavida.novo.base.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay
import kotlin.math.*

/** A forma feita das letras do retrato (ESPEC.md, A forma da voz). Cada estado é um conjunto de números; trocar de estado leva um ao outro por mola, então nada corta. */
internal enum class EstadoDaForma(vararg val n: Float) {
    //        raio  oco  onda  sentido gira chato falha luz  cor
    OUVINDO(.66f, 0f, .55f, -1f, 0f, 0f, 0f, .8f, 0f), PENSANDO(.6f, .55f, .3f, 0f, 1f, 0f, 0f, .9f, .6f), FALANDO(.74f, 0f, .95f, 1f, 0f, 0f, 0f, 1f, 1f), PAUSADA(.7f, 0f, 0f, 0f, 0f, .95f, 0f, .5f, 0f),
    SEM_REDE(.62f, .5f, .1f, 0f, 0f, 0f, 1f, .55f, 0f), ERRO(.62f, .5f, 0f, 0f, 0f, .35f, .7f, .5f, 0f), PEDE(.5f, .4f, .25f, 0f, .25f, 0f, 0f, .9f, 1f),
    /** Parada na Mesa: à vista, sem se mexer. */
    QUIETA(.64f, .2f, .2f, 0f, 0f, 0f, 0f, .95f, 0f);
    val viva get() = n[3] != 0f || n[4] != 0f
}
@Stable internal class FormaDaVoz(val nx: Int = 44, val ny: Int = 33, /** 30 por segundo, dormindo entre um desenho e outro, em vez de acordar a cada quadro da tela */ private val compassada: Boolean = false) {
    companion object { private const val RAMPA = " `.,-_~\">^/*Lsaw%@"; private const val R = 0; private const val OCO = 1; private const val ONDA = 2; private const val DIR = 3; private const val GIRA = 4; private const val CHATO = 5; private const val FALHA = 6; private const val LUZ = 7; private const val COR = 8 }
    val letras = CharArray(nx * ny) { ' ' }
    private val p = EstadoDaForma.PAUSADA.n.copyOf().also { it[R] = .12f }; private val v = FloatArray(9); private var vv = 0f; private var ff = 0f; private var gi = 0f
    var alvo by mutableStateOf(EstadoDaForma.PAUSADA); var volume by mutableFloatStateOf(0f)
    /** Sobe a cada desenho novo: só quem desenha lê. */
    var quadro by mutableIntStateOf(0); private set
    val cor get() = p[COR].coerceIn(0f, 1f)

    /** 30 desenhos por segundo; em pausa, sem conexão e erro, dorme de verdade. */
    suspend fun andar(calmo: Boolean) {
        if (calmo) { snapshotFlow { alvo }.collect { a -> a.n.copyInto(p); vv = if (a.viva) .35f else 0f; ff = 1.2f; gi = .6f; pinta() }; return }
        while (true) {
            var u = 0L; var ul = 0L
            while (true) { val fim = if (compassada) { delay(32); passo(.032f); pinta(); parou() } else withFrameNanos { t -> val dt = if (u == 0L) 1 / 60f else ((t - u) / 1e9f).coerceAtMost(.1f); u = t; passo(dt); if (t - ul >= 31_000_000L) { ul = t; pinta() }; parou() }; if (fim) break }
            alvo.n.copyInto(p); v.fill(0f); pinta(); val era = alvo; snapshotFlow { alvo != era || volume > 0f }.first { it }
        }
    }
    private fun parou(): Boolean { if (alvo.viva || volume > 0f || vv > .01f) return false; for (i in p.indices) if (abs(p[i] - alvo.n[i]) > .004f || abs(v[i]) > .01f) return false; return true }
    private fun passo(dt: Float) {
        val k = 90f; val c = 2 * sqrt(k); var d = dt; val a = alvo.n
        while (d > 0) { val h = min(d, 1 / 120f); for (i in p.indices) { v[i] += (-k * (p[i] - a[i]) - c * v[i]) * h; p[i] += v[i] * h }; d -= h }
        vv += (volume - vv) * min(1f, dt * 12); ff += dt * p[DIR] * (3.2f + vv * 3.4f); gi += dt * p[GIRA] * 2.3f
    }
    private fun pinta() {
        val raio = p[R] + vv * .17f * (if (p[DIR] < 0) 1f else .7f); val n = RAMPA.length - 1; val chato = 1 - min(.97f, p[CHATO])
        for (j in 0 until ny) for (i in 0 until nx) {
            val x = (i + .5f) / nx * 2 - 1; val y = ((j + .5f) / ny * 2 - 1) / chato; val d = sqrt(x * x + y * y); var g = 0
            if (d < raio + .3f) { val a = atan2(y, x); val bor = raio + (.035f + vv * .07f) * sin(a * 3 + ff * .7f + gi) * (1 - p[CHATO]) + .03f * vv * sin(a * 7 - ff * 1.3f); var e = min(1f, (bor - d) / .2f)
                if (e > 0) {
                    if (p[OCO] > .01f) { val f = (d - bor * p[OCO] * 1.05f) / .16f; e *= 1 - min(1f, p[OCO] * 2) * (1 - f.coerceIn(0f, 1f)) }
                    var q = .66f + .22f * (1 - d / bor); q += p[ONDA] * (.24f + .26f * vv) * sin(d * 17 - ff * 3.1f); if (p[GIRA] > .01f) q += p[GIRA] * .5f * cos(a - gi * 1.6f - d * 2.2f) - p[GIRA] * .12f
                    if (p[FALHA] > .01f) { val l = abs(atan2(sin(a + .7f), cos(a + .7f))); q *= 1 - p[FALHA] * (if (l < .62f) 1f else if (l < .85f) .6f else 0f) }
                    g = (q * e * p[LUZ]).coerceIn(0f, 1f).times(n).roundToInt()
                } }
            letras[j * nx + i] = RAMPA[g]
        }
        quadro++
    }
}
@Composable internal fun DesenhoDaForma(f: FormaDaVoz, lado: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current; val l = remember { LetrasNaTela(ctx) }; val calmo = LocalCalmo.current; val tx = Cor.tx; val ac = Cor.ac; LaunchedEffect(f, calmo) { f.andar(calmo) }
    Spacer(modifier.size(lado).clearAndSetSemantics { }.drawBehind { f.quadro; val cw = size.width / f.nx; val ch = size.height / f.ny; with(l) { escrever(f.letras, f.nx, f.ny, cw, ch, lerp(tx, ac, f.cor)) } })
}
