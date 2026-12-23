package app.minhavida.ui.kobo

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.*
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
import app.minhavida.nucleo.*
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Ícones em pixel, grade 16 × 16 (assets/kobo/icones.json, os mesmos do app web). */
enum class Icone { home, cal, check, note, coin, bars, cards, pad, search, plus, menu, x, left, eye, sync, pin, trash, voice, bolt, tune, disk, import, exit, fire, dots, star, lock }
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

/** O bichinho da Rami. Larguras múltiplas de 32 ficam nítidas. Respira, pisca e, pensando, a auréola pisca rápido. */
@Composable fun Rami(humor: Humor = Humor.neutra, largura: Dp = 32.dp, modifier: Modifier = Modifier) {
    val partes = Artes.rami(LocalContext.current, humor.name)
    val t = if (comMovimento()) rememberInfiniteTransition(label = "rami").animateFloat(0f, 1f, infiniteRepeatable(tween(24_000, easing = LinearEasing)), label = "t") else null
    Canvas(modifier.size(largura, largura * 26f / 32f).semantics { contentDescription = "Rami, ${humor.texto}" }) {
        val ms = ((t?.value ?: 0f) * 24_000).toInt()
        val e = size.width / 32f
        val sobe = t != null && ms % 1600 >= 800
        val pisca = t != null && ms % 4800 > 4500
        val aureola = if (humor == Humor.pensando) (if (t != null && ms % 400 >= 200) .25f else 1f) else if (sobe) .55f else 1f
        scale(e, e, androidx.compose.ui.geometry.Offset.Zero) {
            translate(0f, -3f + if (sobe) -1f else 0f) {
                for (p in partes) when (p.classe) {
                    "blk" -> if (pisca) drawPath(p.caminho, p.cor)
                    "halo" -> drawPath(p.caminho, p.cor, aureola)
                    "spk" -> if (t == null || ms % 500 < 250) drawPath(p.caminho, p.cor)
                    else -> drawPath(p.caminho, p.cor)
                }
            }
        }
    }
}
