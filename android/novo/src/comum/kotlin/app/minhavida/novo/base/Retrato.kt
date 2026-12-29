package app.minhavida.novo.base

import android.content.Context
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.*
import app.minhavida.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * O retrato original da Rami: as 160 x 70 letras de rami_160.txt, todas, na ordem, numa cor só (KIT.md, "Retrato da Rami"). Só no menu do celular e no pé do menu do PC.
 * São 11 mil letras: desenhar todas a cada quadro pesaria no menu. Aqui elas viram imagem uma vez, fora da tela, e o menu só move a imagem.
 */
@Composable fun Retrato(largura: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current; val dens = LocalDensity.current; val px = with(dens) { largura.roundToPx() }; val cor = Cor.tx
    val img by produceState(Retratos.pronto(px), px) { if (value == null) value = withContext(Dispatchers.Default) { val fontes = letrasAParte(ctx); Retratos.fazer(ctx, px) { m, e -> TextMeasurer(fontes, Density(1f), LayoutDirection.Ltr, m).measure(e.first, e.second, softWrap = false) } } }
    Spacer(modifier.size(largura, largura * .875f).semantics { contentDescription = "Retrato da Rami"; role = Role.Image }.drawBehind { img?.let { drawImage(it, colorFilter = ColorFilter.tint(cor)) } })
}
internal object Retratos {
    private val prontos = HashMap<Int, ImageBitmap>(); private val plex = FontFamily(Font(R.font.plexmono_700, FontWeight.Bold))
    @Synchronized fun pronto(px: Int) = prontos[px]
    fun letras(c: Context) = c.assets.open("novo/rami_160.txt").use { it.readBytes().decodeToString() }.replace("\r", "").trimEnd('\n').split('\n')
    /** Branco com transparência; a cor do tema entra na hora de desenhar, e trocar de tema não refaz nada. */
    fun fazer(c: Context, px: Int, medir: (Int, Pair<String, TextStyle>) -> androidx.compose.ui.text.TextLayoutResult): ImageBitmap {
        pronto(px)?.let { return it }
        val l = letras(c); val corpo = px / 96f; val passo = px / 80f; val img = ImageBitmap(px, (px * .875f).toInt())
        fun estilo(borrao: Float) = TextStyle(Color.White, corpo.sp, FontWeight.Bold, fontFamily = plex, letterSpacing = 0.sp, textMotion = TextMotion.Animated, shadow = Shadow(Color.White, Offset.Zero, corpo * borrao))
        // a tinta é reforçada: duas cópias nítidas, uma sombra de 0,12 e outra de 0,3 do corpo, como no desenho aprovado
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(img), androidx.compose.ui.geometry.Size(img.width.toFloat(), img.height.toFloat())) {
            for (b in listOf(.3f, .12f)) { val e = estilo(b); l.forEachIndexed { i, s -> val r = medir(0, s to e); drawText(r, topLeft = Offset(0f, i * passo + (passo - r.size.height) / 2)) } }
        }
        synchronized(this) { if (prontos.size > 3) prontos.clear(); prontos[px] = img }; return img
    }
}
