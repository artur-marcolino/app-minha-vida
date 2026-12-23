package app.minhavida.ui.kobo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

/** SUBSTITUTO só desta oficina: na junção vale o Markdown.kt de hábitos e notas, com esta mesma assinatura. */
@Suppress("UNUSED_PARAMETER")
@Composable fun Markdown(texto: String, modifier: Modifier = Modifier, cor: Color = LocalCor.current, aoMarcar: ((indice: Int, marcado: Boolean) -> Unit)? = null, aoTocarLink: ((String) -> Unit)? = null) =
    SelectionContainer(modifier) {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            texto.split("```").forEachIndexed { i, p ->
                if (i % 2 == 1) BasicText(p.substringAfter('\n').trimEnd(), Modifier.fillMaxWidth().background(Cor.pontilhado).padding(8.dp), Letra.corpo.copy(color = Cor.janela))
                else if (p.isNotBlank()) BasicText(buildAnnotatedString { p.trim('\n').split("**").forEachIndexed { k, s -> if (k % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.Medium)) { append(s) } else append(s) } }, style = Letra.leitura.copy(color = cor))
            }
        }
    }
