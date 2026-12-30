package app.minhavida.novo.base

import androidx.compose.foundation.background
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import app.minhavida.R

/** As cores de um tema. O papel de cada uma está em chat-direto/KIT.md; nenhuma tela inventa cor. */
@Immutable class Cores(val escuro: Boolean, val bg: Color, val sf: Color, val bu: Color, val tx: Color, val t2: Color, val ln: Color, val ac: Color, val on: Color, val pl: Color, val tr: Color, val veu: Color, val sombra: Color)
val CoresClaras = Cores(false, Color(0xFFFBF6F8), Color(0xFFFFFFFF), Color(0xFFF3E8ED), Color(0xFF2B1A25), Color(0xFF6F5B67), Color(0xFFECE0E6), Color(0xFFD4176A), Color(0xFFFFFFFF), Color(0xFF6E4C60), Color(0xFFEBDDE4), Color(0x572B1A25), Color(0xFF461430))
val CoresEscuras = Cores(true, Color(0xFF272424), Color(0xFF302D2D), Color(0xFF3A3636), Color(0xFFF6F2F2), Color(0xFFBDB3B4), Color(0xFF3C3837), Color(0xFFFF86B6), Color(0xFF35101F), Color(0xFFD3BDC6), Color(0xFF4A4344), Color(0x850E0C0C), Color(0xFF000000))
val LocalCores = staticCompositionLocalOf { CoresClaras }
/** A cor do texto e do ícone em volta: quem muda o fundo (aviso, botão principal) muda ela junto. */
val LocalTinta = compositionLocalOf { CoresClaras.tx }

object Cor {
    /** Fundo da tela, um só em tudo. */
    val bg @Composable @ReadOnlyComposable get() = LocalCores.current.bg
    /** Superfície solta: caixa, botão redondo, cartão que pede resposta, folha. */
    val sf @Composable @ReadOnlyComposable get() = LocalCores.current.sf
    /** Balão dele, botão neutro, círculo de ícone, escolha não marcada. */
    val bu @Composable @ReadOnlyComposable get() = LocalCores.current.bu
    val tx @Composable @ReadOnlyComposable get() = LocalCores.current.tx
    /** Texto de apoio. */
    val t2 @Composable @ReadOnlyComposable get() = LocalCores.current.t2
    val ln @Composable @ReadOnlyComposable get() = LocalCores.current.ln
    /** Ação, o rosa da Rami: no máximo dois pontos por tela. */
    val ac @Composable @ReadOnlyComposable get() = LocalCores.current.ac
    val on @Composable @ReadOnlyComposable get() = LocalCores.current.on
    /** Dado: barra, pizza, item feito, ícone de categoria. Não é ação. */
    val pl @Composable @ReadOnlyComposable get() = LocalCores.current.pl
    val tr @Composable @ReadOnlyComposable get() = LocalCores.current.tr
    val veu @Composable @ReadOnlyComposable get() = LocalCores.current.veu
    val escuro @Composable @ReadOnlyComposable get() = LocalCores.current.escuro
    /** f de a por cima de b, como o color-mix do protótipo: mistura(Cor.pl, Cor.bg, .17f) é 17% de ameixa no fundo. */
    fun mistura(a: Color, b: Color, f: Float) = Color(b.red + (a.red - b.red) * f, b.green + (a.green - b.green) * f, b.blue + (a.blue - b.blue) * f, 1f)
}

object Letra {
    val hanken = FontFamily(Font(R.font.hanken_400), Font(R.font.hanken_500, FontWeight.Medium), Font(R.font.hanken_600, FontWeight.SemiBold))
    val kaisei = FontFamily(Font(R.font.kaisei_500))
    private val linha = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
    private fun mk(f: FontFamily, corpo: Int, alto: Int, peso: FontWeight = FontWeight.Normal, em: Float = 0f, titulo: Boolean = false) =
        TextStyle(fontFamily = f, fontSize = corpo.sp, lineHeight = alto.sp, fontWeight = peso, letterSpacing = if (em == 0f) TextUnit.Unspecified else em.em, lineHeightStyle = linha, lineBreak = if (titulo) LineBreak.Heading else LineBreak.Simple)
    /** A coisa grande da tela, uma por tela. */
    val h = mk(kaisei, 36, 43, em = -.012f, titulo = true)
    /** O título da área, na linha do botão do alto. */
    val al = mk(kaisei, 28, 36, em = -.012f, titulo = true)
    /** Número grande: de 56 a 76, com .copy(fontSize = ...). */
    val numero = mk(kaisei, 56, 62, em = -.03f)
    /** A segunda coisa: pergunta do cartão, conclusão da resposta, título de bloco. */
    val t1 = mk(hanken, 20, 27, FontWeight.SemiBold, -.005f, true)
    val texto = mk(hanken, 17, 26)
    /** Destaque no mesmo tamanho do texto. */
    val forte = mk(hanken, 17, 26, FontWeight.SemiBold)
    val botao = mk(hanken, 17, 22, FontWeight.SemiBold)
    /** Apoio: o menor tamanho que existe. */
    val s = mk(hanken, 15, 21)
    val sForte = mk(hanken, 15, 21, FontWeight.SemiBold)
    /** Algarismos da mesma largura, para coluna de números: Letra.texto.coluna(). */
    fun TextStyle.coluna() = copy(fontFeatureSettings = "tnum")
}

object Forma {
    val cartao = RoundedCornerShape(28.dp); val balao = RoundedCornerShape(24.dp); val linha = RoundedCornerShape(20.dp)
    val folha = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp); val pilula = CircleShape
}

/** Texto comum. A cor é a do lugar, a não ser que se diga outra. */
@Composable fun T(texto: String, modifier: Modifier = Modifier, estilo: TextStyle = Letra.texto, cor: Color = Color.Unspecified, linhas: Int = Int.MAX_VALUE, alinhar: TextAlign = TextAlign.Unspecified) {
    val c = cor.takeOrElse { LocalTinta.current }
    BasicText(texto, modifier, if (alinhar == TextAlign.Unspecified) estilo else estilo.copy(textAlign = alinhar), overflow = TextOverflow.Ellipsis, maxLines = linhas, color = { c })
}
@Composable fun T(texto: AnnotatedString, modifier: Modifier = Modifier, estilo: TextStyle = Letra.texto, cor: Color = Color.Unspecified, linhas: Int = Int.MAX_VALUE, alinhar: TextAlign = TextAlign.Unspecified) {
    val c = cor.takeOrElse { LocalTinta.current }
    BasicText(texto, modifier, if (alinhar == TextAlign.Unspecified) estilo else estilo.copy(textAlign = alinhar), overflow = TextOverflow.Ellipsis, maxLines = linhas, color = { c })
}
/** Texto de apoio: menor e recuado. */
@Composable fun S(texto: String, modifier: Modifier = Modifier, cor: Color = Color.Unspecified, linhas: Int = Int.MAX_VALUE, estilo: TextStyle = Letra.s, alinhar: TextAlign = TextAlign.Unspecified) = T(texto, modifier, estilo, cor.takeOrElse { Cor.t2 }, linhas, alinhar)

/** Superfície solta: sombra baixa e larga, sem borda. A sombra é a do Android, que não custa quadro quando a peça muda de tamanho. */
@Composable fun Modifier.solta(forma: Shape = Forma.cartao, cor: Color = Cor.sf, altura: Dp = 9.dp): Modifier {
    val c = LocalCores.current
    return shadow(altura, forma, clip = false, ambientColor = c.sombra.copy(alpha = if (c.escuro) .5f else .32f), spotColor = c.sombra.copy(alpha = if (c.escuro) .55f else .34f)).background(cor, forma)
}

/** Ajuste de tema em Ajustes. APARELHO segue o Android. */
enum class TemaEscolhido(val nome: String) { APARELHO("Igual ao aparelho"), CLARO("Claro"), ESCURO("Escuro") }

/** Cores, tinta e letra para tudo o que está dentro. letra: o ajuste "Tamanho da letra" do app, que soma ao do Android. */
@Composable fun Tema(escuro: Boolean, letra: Float = 1f, conteudo: @Composable () -> Unit) {
    val c = if (escuro) CoresEscuras else CoresClaras; val d = LocalDensity.current
    val sel = remember(c) { TextSelectionColors(c.ac, c.ac.copy(alpha = .24f)) }
    CompositionLocalProvider(LocalCores provides c, LocalTinta provides c.tx, LocalTextSelectionColors provides sel, LocalDensity provides if (letra == 1f) d else Density(d.density, d.fontScale * letra), content = conteudo)
}
