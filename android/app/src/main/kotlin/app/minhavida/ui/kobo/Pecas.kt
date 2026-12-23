package app.minhavida.ui.kobo

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Texto padrão: herda a cor da janela ou da barra onde está. */
@Composable fun T(s: String, modifier: Modifier = Modifier, estilo: TextStyle = Letra.corpo, cor: Color = LocalCor.current, linhas: Int = Int.MAX_VALUE, riscado: Boolean = false, alinhar: TextAlign? = null, sublinhado: Boolean = false) =
    BasicText(s, modifier, estilo.copy(color = cor, textDecoration = if (riscado) TextDecoration.LineThrough else if (sublinhado) TextDecoration.Underline else null, textAlign = alinhar ?: TextAlign.Unspecified), maxLines = linhas, overflow = TextOverflow.Ellipsis)

enum class Faixa(val fundo: Color, val letra: Color) { AZUL(Cor.azul, Color.White), RAMI(Cor.rosa, Cor.fundo), AVISO(Cor.ambar, Cor.fundo), INATIVA(Cor.apagado, Cor.janela) }

/** Janela: barra de título em MAIÚSCULAS com extensão ("TAREFAS.TXT"), relevo e sombra dura. acoes = botões à direita da barra. */
@Composable fun Janela(titulo: String, modifier: Modifier = Modifier, faixa: Faixa = Faixa.AZUL, recheio: Dp = 14.dp, espaco: Dp = 10.dp, acoes: @Composable RowScope.() -> Unit = {}, conteudo: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(end = 5.dp, bottom = 5.dp).sombraDura().background(Cor.janela).relevo().padding(2.dp)) {
        Row(Modifier.fillMaxWidth().background(faixa.fundo).heightIn(min = 34.dp).padding(start = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            CompositionLocalProvider(LocalCor provides faixa.letra) {
                T(titulo, Modifier.weight(1f).semantics { heading() }, Letra.barra, linhas = 1)
                acoes()
            }
        }
        CompositionLocalProvider(LocalCor provides Cor.texto) { Column(Modifier.fillMaxWidth().padding(recheio), Arrangement.spacedBy(espaco), content = conteudo) }
    }
}

enum class Tipo(val fundo: Color, val letra: Color) { NORMAL(Cor.janela, Cor.texto), PRINCIPAL(Cor.azul, Color.White), RAMI(Cor.rosa, Cor.fundo), PERIGO(Cor.ambar, Cor.fundo) }

/** Área de toque mínima de 48 dp, mesmo quando o desenho é menor. cheio = o desenho ocupa toda a largura que recebeu. */
@Composable fun Botao(texto: String?, onClick: () -> Unit, modifier: Modifier = Modifier, tipo: Tipo = Tipo.NORMAL, icone: Icone? = null, giro: Giro = Giro.NENHUM, descricao: String? = null, ligado: Boolean = true, apertado: Boolean = false, altura: Dp = 40.dp, cheio: Boolean = false) {
    val i = remember { MutableInteractionSource() }
    val p by i.collectIsPressedAsState(); val fundo = apertado || p
    Box(modifier.heightIn(min = 48.dp).widthIn(min = 48.dp)
        .clickable(i, null, enabled = ligado, role = Role.Button, onClick = onClick)
        .semantics { if (descricao != null) contentDescription = descricao; if (apertado) selected = true }, Alignment.Center) {
        val d = if (fundo) 1.dp else 0.dp
        Row((if (cheio) Modifier.fillMaxWidth() else Modifier).offset(d, d).then(if (fundo || !ligado) Modifier else Modifier.sombraDura(2.dp)).background(if (!ligado) Cor.lilasClaro else if (p && tipo == Tipo.PRINCIPAL) Cor.azulFundo else tipo.fundo).relevo(fundo).heightIn(min = altura).widthIn(min = altura).padding(horizontal = if (texto == null) 8.dp else 14.dp),
            Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            val c = if (ligado) tipo.letra else Cor.apagado
            if (icone != null) Pixel(icone, 16.dp, c, giro)
            if (texto != null) T(texto, estilo = Letra.barra, cor = c, linhas = 1)
        }
    }
}

/** Ícone sem moldura, para barras de título e linhas. */
@Composable fun BotaoIcone(icone: Icone, descricao: String, onClick: () -> Unit, modifier: Modifier = Modifier, giro: Giro = Giro.NENHUM, cor: Color = LocalCor.current, tamanho: Dp = 16.dp) =
    Box(modifier.size(48.dp).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = descricao }, Alignment.Center) { Pixel(icone, tamanho, cor, giro) }

@Composable fun Opcao(texto: String, escolhida: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, icone: Icone? = null) =
    Box(modifier.heightIn(min = 48.dp).selectable(escolhida, role = Role.RadioButton, onClick = onClick), Alignment.Center) {
        val c = if (escolhida) Color.White else Cor.texto
        Row(Modifier.background(if (escolhida) Cor.azul else Cor.janela).relevo(escolhida).heightIn(min = 34.dp).padding(horizontal = 11.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            if (icone != null) Pixel(icone, 14.dp, c)
            T(texto, estilo = Letra.rotulo, cor = c, linhas = 1)
        }
    }

/** Escolha única entre poucas opções, que quebra em linhas se não couber. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun <V> Opcoes(lista: List<Pair<V, String>>, valor: V, modifier: Modifier = Modifier, aoMudar: (V) -> Unit) =
    FlowRow(modifier.selectableGroup(), Arrangement.spacedBy(6.dp)) { for ((v, n) in lista) Opcao(n, v == valor, { aoMudar(v) }) }

/** No computador a folha já abre com o cursor no primeiro campo. No celular não: o teclado cobriria metade da tela. */
class PrimeiroCampo { var usado = false }
val LocalPrimeiroCampo = staticCompositionLocalOf<PrimeiroCampo?> { null }

/** Campo de texto afundado. rotulo aparece em cima; linhas > 1 cresce até esse tanto. */
@Composable fun Campo(valor: String, aoMudar: (String) -> Unit, modifier: Modifier = Modifier, rotulo: String? = null, dica: String = "", linhas: Int = 1, minLinhas: Int = 1, teclado: KeyboardOptions = KeyboardOptions.Default, acoes: KeyboardActions = KeyboardActions.Default, estilo: TextStyle = Letra.corpo, erro: String? = null, transformar: VisualTransformation = VisualTransformation.None) {
    Column(modifier, Arrangement.spacedBy(5.dp)) {
        val foco = remember { FocusRequester() }
        val primeiro = LocalPrimeiroCampo.current; LaunchedEffect(foco) { if (primeiro != null && !primeiro.usado) { primeiro.usado = true; kotlinx.coroutines.delay(60); runCatching { foco.requestFocus() } } }
        if (rotulo != null) T(rotulo, Modifier.pointerInput(Unit) { detectTapGestures { runCatching { foco.requestFocus() } } }, Letra.miudo, Cor.apagado)
        BasicTextField(valor, aoMudar, Modifier.fillMaxWidth().focusRequester(foco).semantics { if (rotulo != null || dica.isNotEmpty()) contentDescription = rotulo ?: dica; if (erro != null) error(erro) },
            textStyle = estilo.copy(color = Cor.texto), singleLine = linhas == 1, minLines = minLinhas, maxLines = linhas, keyboardOptions = teclado, keyboardActions = acoes, cursorBrush = SolidColor(Cor.azul), visualTransformation = transformar) { dentro ->
            Box(Modifier.background(Cor.campo).relevo(true).heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 12.dp), if (linhas == 1) Alignment.CenterStart else Alignment.TopStart) {
                if (valor.isEmpty() && dica.isNotEmpty()) T(dica, estilo = estilo, cor = Cor.apagado, linhas = if (linhas == 1) 1 else 3)
                dentro()
            }
        }
        if (erro != null) T(erro, Modifier.background(Cor.ambar).padding(horizontal = 6.dp, vertical = 2.dp), Letra.miudo)
    }
}

/** Quadrado de marcar, com alvo de 48 dp. alta = borda azul (prioridade alta). */
@Composable fun Marca(marcada: Boolean, descricao: String, aoMudar: (Boolean) -> Unit, modifier: Modifier = Modifier, alta: Boolean = false) =
    Box(modifier.size(48.dp).toggleable(marcada, role = Role.Checkbox, onValueChange = aoMudar).semantics { contentDescription = descricao }, Alignment.Center) {
        Box(Modifier.size(22.dp).background(Cor.campo).then(if (alta && !marcada) Modifier.border(3.dp, Cor.azul) else Modifier.relevo(true)).drawBehind { if (marcada) drawRect(Cor.azul, Offset(5.dp.toPx(), 5.dp.toPx()), Size(size.width - 10.dp.toPx(), size.height - 10.dp.toPx())) })
    }

/** Liga e desliga com o texto na mesma linha. */
@Composable fun Interruptor(texto: String, ligado: Boolean, aoMudar: (Boolean) -> Unit, modifier: Modifier = Modifier, detalhe: String? = null) =
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(ligado, role = Role.Switch, onValueChange = aoMudar), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { T(texto); if (detalhe != null) T(detalhe, estilo = Letra.miudo, cor = Cor.apagado) }
        Row(Modifier.size(46.dp, 24.dp).background(if (ligado) Cor.azul else Cor.campo).relevo(true).padding(3.dp), if (ligado) Arrangement.End else Arrangement.Start) { Box(Modifier.size(18.dp).background(Cor.janela).relevo()) }
    }

/** Título de grupo com a linha pontilhada. aviso = quadradinho âmbar (atrasadas). */
@Composable fun Secao(texto: String, modifier: Modifier = Modifier, aviso: Boolean = false, acao: String? = null, aoTocar: () -> Unit = {}) =
    Row(modifier.fillMaxWidth().heightIn(min = if (acao != null) 48.dp else 28.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (aviso) Box(Modifier.size(10.dp).background(Cor.ambar).border(1.dp, Color.Black))
        T(texto.uppercase(), Modifier.semantics { heading() }, Letra.secao, if (aviso) Cor.texto else Cor.azul, 1)
        Box(Modifier.weight(1f).height(2.dp).drawBehind { val g = 2.dp.toPx(); drawLine(Cor.apagado, Offset(0f, g / 2), Offset(size.width, g / 2), g, pathEffect = PathEffect.dashPathEffect(floatArrayOf(g, g * 2))) })
        if (acao != null) T(acao, Modifier.clickable(role = Role.Button, onClick = aoTocar).padding(vertical = 14.dp), Letra.rotulo, Cor.azul, 1)
    }

/** Linha de lista: no mínimo 48 dp e pontilhado embaixo. */
@Composable fun Linha(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, aoSegurar: (() -> Unit)? = null, ultima: Boolean = false, conteudo: @Composable RowScope.() -> Unit) =
    @OptIn(ExperimentalFoundationApi::class)
    Row(modifier.fillMaxWidth().then(if (ultima) Modifier else Modifier.pontosEmbaixo()).then(if (onClick != null) Modifier.combinedClickable(role = Role.Button, onLongClick = aoSegurar, onClick = onClick) else Modifier).heightIn(min = 48.dp).padding(horizontal = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically, content = conteudo)

@Composable fun Etiqueta(texto: String, modifier: Modifier = Modifier, fundo: Color = Color.Transparent, letra: Color = if (fundo == Cor.azul) Color.White else Cor.texto) =
    T(texto.uppercase(), modifier.background(fundo).border(1.dp, if (fundo == Cor.azul) Cor.azul else Color.Black).padding(horizontal = 5.dp, vertical = 2.dp), Letra.rotulo.copy(fontSize = Letra.miudo.fontSize, lineHeight = Letra.miudo.fontSize), letra, 1)

/** Barra de progresso em blocos. parte de 0 a 1. */
@Composable fun Barra(parte: Float, modifier: Modifier = Modifier, cor: Color = Cor.azul, descricao: String? = null) =
    Box(modifier.fillMaxWidth().height(14.dp).background(Cor.campo).relevo(true).padding(2.dp).semantics { progressBarRangeInfo = ProgressBarRangeInfo(parte.coerceIn(0f, 1f), 0f..1f); if (descricao != null) contentDescription = descricao }.drawBehind {
        val b = 6.dp.toPx(); val v = 2.dp.toPx(); val fim = size.width * parte.coerceIn(0f, 1f); var x = 0f
        while (x < fim) { drawRect(cor, Offset(x, 0f), Size(minOf(b, fim - x), size.height)); x += b + v }
    })

/** Quadro branco com um número grande e a legenda. */
@Composable fun Quadro(valor: String, legenda: String, modifier: Modifier = Modifier, cor: Color = Cor.texto) =
    Column(modifier.background(Cor.campo).border(1.dp, Cor.lilas).padding(horizontal = 10.dp, vertical = 8.dp)) { T(valor, estilo = Letra.titulo, cor = cor, linhas = 1); T(legenda, estilo = Letra.miudo, cor = Cor.apagado, linhas = 1) }

/** Lista vazia: o que é, e o próximo passo. */
@Composable fun Vazio(titulo: String, texto: String, acao: String? = null, icone: Icone = Icone.plus, aoTocar: () -> Unit = {}) =
    Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        Rami(Humor.dormindo, 64.dp); T(titulo, estilo = Letra.barra, alinhar = TextAlign.Center); T(texto, estilo = Letra.miudo, cor = Cor.apagado, alinhar = TextAlign.Center)
        if (acao != null) Botao(acao, aoTocar, tipo = Tipo.PRINCIPAL, icone = icone)
    }

@Composable fun Carregando(texto: String = "Carregando", cor: Color = LocalCor.current) {
    var n by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(350); n = (n + 1) % 4 } }
    T(texto + ".".repeat(n), Modifier.padding(12.dp), Letra.barra, cor)
}
