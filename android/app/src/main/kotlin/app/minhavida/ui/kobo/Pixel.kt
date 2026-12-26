package app.minhavida.ui.kobo

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.minhavida.nucleo.*
import kotlinx.coroutines.delay
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Ícones em pixel, grade 16 × 16 (assets/kobo/icones.json, os mesmos do app web). */
enum class Icone { home, cal, check, note, coin, bars, cards, pad, search, plus, menu, x, left, eye, sync, pin, trash, voice, bolt, tune, disk, import, exit, fire, dots, star, lock, fone }
enum class Giro(val graus: Float) { NENHUM(0f), DIREITA(180f), BAIXO(-90f), CIMA(90f) }

private object Artes {
    private var icones: Map<String, Path>? = null
    private var rami: Map<String, List<Parte>>? = null
    class Parte(val classe: String, val cor: Color, val caminho: Path)
    private fun ler(ctx: Context, n: String) = lerJson(ctx.assets.open("kobo/$n").use { it.readBytes().decodeToString() }).jsonObject
    private fun caminho(ds: List<String>) = Path().apply { fillType = PathFillType.EvenOdd; ds.forEach { addPath(PathParser().parsePathString(it).toPath()) } }
    // cada <path> é evenodd por si; somar as partes exige um Path por parte, por isso a união
    fun icone(ctx: Context, n: String): Path = (icones ?: ler(ctx, "icones.json").mapValues { (_, v) ->
        v.jsonArray.map { caminho(listOf(it.jsonPrimitive.content)) }.reduce { a, b -> Path.combine(androidx.compose.ui.graphics.PathOperation.Union, a, b) }
    }.also { icones = it }).getValue(n)
    fun rami(ctx: Context, e: String): List<Parte> = (rami ?: ler(ctx, "rami.json").mapValues { (_, v) ->
        v.jsonArray.map { it.jsonObject }.map { Parte(it.txt("c"), Color(android.graphics.Color.parseColor(it.txt("f"))), caminho(listOf(it.txt("d")))) }
    }.also { rami = it }).getValue(e)
}

/** descricao = null quando o texto ao lado já diz o que é. */
@Composable fun Pixel(icone: Icone, tamanho: Dp = 16.dp, cor: Color = LocalCor.current, giro: Giro = Giro.NENHUM, descricao: String? = null, modifier: Modifier = Modifier) {
    val p = Artes.icone(LocalContext.current, icone.name)
    Canvas(modifier.size(tamanho).then(if (descricao != null) Modifier.semantics { contentDescription = descricao } else Modifier)) {
        drawContext.transform.rotate(giro.graus, center)
        scale(size.width / 16f, size.height / 16f, androidx.compose.ui.geometry.Offset.Zero) { drawPath(p, cor) }
    }
}

enum class Humor(val texto: String) { neutra("ouvindo"), feliz("feliz"), pensando("pensando"), dormindo("dormindo"), comemorando("comemorando"), confusa("confusa") }

/** Animações ligadas? Respeita "remover animações" do Android. */
@Composable fun comMovimento(): Boolean {
    val c = LocalContext.current
    return remember { Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f }
}

private data class Pose(val sobe: Boolean = false, val pisca: Boolean = false, val apagada: Boolean = false, val faisca: Boolean = true)

/** O bichinho da Rami. Larguras múltiplas de 32 ficam nítidas. Respira, pisca e, pensando, a auréola pisca rápido. */
@Composable fun Rami(humor: Humor = Humor.neutra, largura: Dp = 32.dp, modifier: Modifier = Modifier) {
    val partes = Artes.rami(LocalContext.current, humor.name)
    val pose = remember(humor) { mutableStateOf(Pose()) }
    val dono = LocalLifecycleOwner.current
    // Só acorda quando a pose muda. Uma animação contínua redesenharia a tela inteira a cada quadro, gastando bateria à toa.
    if (comMovimento()) LaunchedEffect(humor, dono) {
        val brilha = partes.any { it.classe == "spk" }
        dono.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val ms = (SystemClock.uptimeMillis() % 24_000).toInt()
                pose.value = Pose(ms % 1600 >= 800, ms % 4800 >= 4500, humor == Humor.pensando && ms % 400 >= 200, !brilha || ms % 500 < 250)
                val piscada = ms % 4800
                delay(minOf(800 - ms % 800, if (piscada < 4500) 4500 - piscada else 4800 - piscada, if (humor == Humor.pensando) 200 - ms % 200 else 800, if (brilha) 250 - ms % 250 else 800).toLong())
            }
        }
    }
    Canvas(modifier.size(largura, largura * 26f / 32f).semantics { contentDescription = "Rami, ${humor.texto}" }) {
        val (sobe, pisca, apagada, faisca) = pose.value
        val e = size.width / 32f
        val aureola = if (humor == Humor.pensando) (if (apagada) .25f else 1f) else if (sobe) .55f else 1f
        scale(e, e, androidx.compose.ui.geometry.Offset.Zero) {
            translate(0f, -3f + if (sobe) -1f else 0f) {
                for (p in partes) when (p.classe) {
                    "blk" -> if (pisca) drawPath(p.caminho, p.cor)
                    "halo" -> drawPath(p.caminho, p.cor, aureola)
                    "spk" -> if (faisca) drawPath(p.caminho, p.cor)
                    else -> drawPath(p.caminho, p.cor)
                }
            }
        }
    }
}
