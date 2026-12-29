package app.minhavida.novo.base

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject

/** Os estados da Rami em pixel, os mesmos do app de sempre. */
enum class Humor { NEUTRA, FELIZ, PENSANDO, DORMINDO, COMEMORANDO, CONFUSA }
private object Artes {
    private val prontas = HashMap<Humor, ImageBitmap>(); private var bruto: JsonObject? = null; private val TRACO = Regex("M(\\d+) (\\d+)h(\\d+)v1h-\\d+z")
    /** 32 x 26 pontos, começando na linha 3 do desenho. */
    @Synchronized fun de(c: Context, h: Humor): ImageBitmap = prontas.getOrPut(h) {
        val o = bruto ?: lerJson(c.assets.open("novo/bichinho.json").use { it.readBytes().decodeToString() }).obj()!!.also { bruto = it }; val img = ImageBitmap(32, 26); val k = Canvas(img); val p = Paint().apply { isAntiAlias = false }
        for (x in o[h.name.lowercase()].lista().orEmpty().mapNotNull { it.obj() }) { p.color = Color(0xFF000000 or x.txt("f").removePrefix("#").toLong(16)); for (m in TRACO.findAll(x.txt("d"))) { val (a, y, n) = m.destructured; k.drawRect(a.toFloat(), y.toFloat() - 3, a.toFloat() + n.toInt(), y.toFloat() - 2, p) } }
        img
    }
}
/** A Rami em pixel, parada. É o único pixel da tela: no máximo uma, com 48 de largura. */
@Composable fun Bichinho(humor: Humor = Humor.NEUTRA, largura: Dp = 48.dp, modifier: Modifier = Modifier) {
    val c = LocalContext.current; val img = remember(humor) { Artes.de(c, humor) }
    Spacer(modifier.size(largura, largura * 26 / 32).clearAndSetSemantics { }.drawBehind { drawImage(img, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.None) })
}

/** Ela espia por trás da caixa, com um balão que some sozinho em 5 s. Quem chama é Casca.espia. */
@Composable internal fun BoxScope.Bichinhos(c: Casca, pe: Dp, sobe: () -> Float) {
    var e by remember { mutableStateOf(c.espiando) }; val quer = c.espiando?.takeIf { it.chave == c.topo.chave && c.barraCaixa && c.topo.cx != null && c.topo.cx?.linha == null }
    if (quer != null) e = quer
    val x by animateFloatAsState(if (quer != null) 1f else 0f, if (quer != null) Mola.viva() else muda(), label = "espia"); var falando by remember(e) { mutableStateOf(false) }
    LaunchedEffect(quer) { if (quer != null) { delay(400); falando = quer.fala != null; if (quer.fala != null) { delay(5000); falando = false; if (!quer.fica) { delay(400); if (c.espiando === quer) c.semBichinho() } } } }
    val f by animateFloatAsState(if (falando && quer != null) 1f else 0f, some(Tempo.T3), label = "fala")
    val quem = e ?: return; if (x == 0f && quer == null) return
    val caixaAlta = c.caixaPx
    Box(Modifier.align(Alignment.BottomEnd).padding(end = 44.dp, bottom = pe).graphicsLayer { translationY = -caixaAlta + 6 * density + (1 - x) * 34 * density - sobe(); alpha = x.coerceIn(0f, 1f) }) { Bichinho(quem.humor) }
    if (quem.fala != null) { val sf = Cor.sf; Box(Modifier.align(Alignment.BottomEnd).padding(end = 104.dp, bottom = pe).graphicsLayer { translationY = -caixaAlta - 6 * density - sobe(); translationX = (1 - f) * 6 * density; alpha = f; val s = .94f + .06f * f; scaleX = s; scaleY = s; transformOrigin = TransformOrigin(1f, .8f) }
        .solta(RoundedCornerShape(20.dp)).drawBehind { val l = 12.dp.toPx(); val o = Offset(size.width - l + 4.dp.toPx(), size.height - 12.dp.toPx() - l); rotate(45f, o + Offset(l / 2, l / 2)) { drawRect(sf, o, Size(l, l)) } }.padding(start = 15.dp, end = 15.dp, top = 9.dp, bottom = 10.dp)) { S(quem.fala, cor = Cor.tx, linhas = 1) } }
}
