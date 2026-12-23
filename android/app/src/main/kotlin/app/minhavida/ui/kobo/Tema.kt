package app.minhavida.ui.kobo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.minhavida.App
import app.minhavida.R
import app.minhavida.dados.Mv

/** Cores do KŌBŌ 98 (docs/redesign/DESIGN.md). Cada uma tem um papel fixo; rosa é só da Rami e não existe verde. */
object Cor {
    val fundo = Color(0xFF0B0B0F); val pontilhado = Color(0xFF17132E)
    val janela = Color(0xFFE7E7FF); val texto = Color(0xFF000000); val apagado = Color(0xFF5A5A80)
    val azul = Color(0xFF2B2DFF); val azulFundo = Color(0xFF1E20C8); val azulClaro = Color(0xFF8F8CFF); val lilas = Color(0xFFB9B5FF); val lilasClaro = Color(0xFFD2D2F0)
    val ciano = Color(0xFF00F5FF); val rosa = Color(0xFFFF2E88); val ambar = Color(0xFFFFD84A); val ambarEscuro = Color(0xFFC89600)
    val campo = Color(0xFFFFFFFF); val tela = Color(0xFF07070B); val claro = Color(0xFFFFFFFF); val escuro = Color(0xFF5A5A80); val sombra = Color(0xFF000000)
}

object Letra {
    val dot = FontFamily(Font(R.font.dotgothic16)); val vt = FontFamily(Font(R.font.vt323))
    val plex = FontFamily(Font(R.font.plexmono), Font(R.font.plexmono_medio, FontWeight.Medium))
    val barra = TextStyle(fontFamily = dot, fontSize = 15.sp, lineHeight = 18.sp)
    val titulo = TextStyle(fontFamily = dot, fontSize = 24.sp, lineHeight = 31.sp)
    val numero = TextStyle(fontFamily = dot, fontSize = 34.sp, lineHeight = 36.sp)
    val rotulo = TextStyle(fontFamily = dot, fontSize = 13.sp, lineHeight = 17.sp)
    val secao = TextStyle(fontFamily = dot, fontSize = 13.sp, lineHeight = 16.sp, letterSpacing = .08.em)
    val corpo = TextStyle(fontFamily = plex, fontSize = 14.sp, lineHeight = 21.sp)
    val leitura = TextStyle(fontFamily = plex, fontSize = 15.sp, lineHeight = 25.sp)
    val miudo = TextStyle(fontFamily = plex, fontSize = 12.sp, lineHeight = 18.sp)
    val terminal = TextStyle(fontFamily = vt, fontSize = 20.sp, lineHeight = 25.sp)
}

val LocalMv = staticCompositionLocalOf<Mv> { error("sem Mv") }
val LocalCor = compositionLocalOf { Color.Black }

@Composable fun Kobo(conteudo: @Composable () -> Unit) {
    val mv = (LocalContext.current.applicationContext as App).mv
    MaterialTheme(colorScheme = darkColorScheme(primary = Cor.azul, background = Cor.fundo, surface = Cor.janela, onSurface = Cor.texto)) {
        CompositionLocalProvider(LocalMv provides mv, LocalCor provides Cor.texto, content = conteudo)
    }
}

/** Fundo preto com o xadrez de 4 dp. */
fun Modifier.pontilhado(cor: Color = Cor.pontilhado, fundo: Color = Cor.fundo): Modifier = drawWithCache {
    val c = 2.dp.toPx().toInt().coerceAtLeast(1)
    val img = ImageBitmap(c * 2, c * 2)
    Canvas(img).apply {
        drawRect(0f, 0f, c * 2f, c * 2f, Paint().apply { color = fundo })
        val p = Paint().apply { color = cor }
        drawRect(c.toFloat(), 0f, c * 2f, c.toFloat(), p); drawRect(0f, c.toFloat(), c.toFloat(), c * 2f, p)
    }
    val b = ShaderBrush(ImageShader(img, TileMode.Repeated, TileMode.Repeated))
    onDrawBehind { drawRect(b) }
}

/** Relevo de 2 dp: claro em cima e à esquerda, escuro embaixo e à direita. afundado inverte. */
fun Modifier.relevo(afundado: Boolean = false, claro: Color = Cor.claro, escuro: Color = Cor.escuro): Modifier = drawBehind {
    val b = 2.dp.toPx(); val a = if (afundado) escuro else claro; val z = if (afundado) claro else escuro
    val l = size.width; val h = size.height
    drawPath(Path().apply { moveTo(0f, h); lineTo(0f, 0f); lineTo(l, 0f); lineTo(l - b, b); lineTo(b, b); lineTo(b, h - b); close() }, a)
    drawPath(Path().apply { moveTo(l, 0f); lineTo(l, h); lineTo(0f, h); lineTo(b, h - b); lineTo(l - b, h - b); lineTo(l - b, b); close() }, z)
}
fun Modifier.sombraDura(d: Dp = 5.dp, cor: Color = Cor.sombra): Modifier = drawBehind { drawRect(cor, Offset(d.toPx(), d.toPx()), size) }
/** Linha pontilhada embaixo, entre as linhas de uma lista. */
fun Modifier.pontosEmbaixo(cor: Color = Cor.apagado, grossura: Dp = 1.dp): Modifier = drawBehind {
    val g = grossura.toPx()
    drawLine(cor, Offset(0f, size.height - g / 2), Offset(size.width, size.height - g / 2), g, pathEffect = PathEffect.dashPathEffect(floatArrayOf(g, g * 2)))
}
/** Tela de terminal: quase preta, com linhas de varredura. */
fun Modifier.telaTerminal(): Modifier = background(Cor.tela).drawBehind {
    val p = 3.dp.toPx(); val g = 1.dp.toPx(); var y = 0f
    while (y < size.height) { drawRect(Color(0x0BFFFFFF), Offset(0f, y), Size(size.width, g)); y += p }
}
fun brilho(cor: Color) = Shadow(cor.copy(alpha = .55f), blurRadius = 12f)
