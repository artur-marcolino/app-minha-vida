package app.minhavida.ui.kobo

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp

/**
 * O retrato da Rami em letras, o mesmo do app web (src/client/k98): 100 x 44 letras, ou 160 x 70 com detalhe. Cada letra ocupa
 * 0,6 x 1,2 do corpo; o corpo sai da largura pedida, por isso o tamanho da letra do aparelho não muda o desenho.
 */
@Composable fun RetratoRami(largura: Dp, modifier: Modifier = Modifier, detalhado: Boolean = false) {
    val c = LocalContext.current; val colunas = if (detalhado) 160 else 100
    val linhas = remember(detalhado) { c.assets.open("kobo/rami_$colunas.txt").use { it.readBytes().decodeToString() }.replace("\r", "").trimEnd('\n').split('\n') }
    val corpo = largura / (colunas * .6f)
    val estilo = with(LocalDensity.current) {
        TextStyle(fontFamily = Letra.plex, fontSize = corpo.toSp(), lineHeight = (corpo * 1.2f).toSp(), color = Cor.rosa, shadow = Shadow(Cor.rosa.copy(alpha = .55f), Offset.Zero, (corpo * .4f).toPx()),
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))
    }
    BasicText(remember(linhas) { linhas.joinToString("\n") }, modifier.width(largura).height(corpo * 1.2f * linhas.size).clearAndSetSemantics { contentDescription = "Retrato da Rami"; role = Role.Image }, estilo, softWrap = false, overflow = TextOverflow.Clip)
}
