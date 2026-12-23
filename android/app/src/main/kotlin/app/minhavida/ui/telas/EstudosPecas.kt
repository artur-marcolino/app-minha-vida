package app.minhavida.ui.telas

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.minhavida.nucleo.*
import app.minhavida.ui.kobo.*

/* Peças só de Estudos: texto do card, botão largo, campo com seleção, escolha em folha, janela em fatias e gráficos. */

/** Lê um grupo como uma frase só no leitor de tela. */
internal fun Modifier.leitura(s: String) = clearAndSetSemantics { contentDescription = s }

/** O texto do card com negrito, itálico, código e omissões. */
@Composable internal fun TextoCard(s: String, modifier: Modifier = Modifier, omissao: Int? = null, aberta: Boolean = false, estilo: TextStyle = Letra.corpo, cor: Color = Cor.texto, alinhar: TextAlign = TextAlign.Start) {
    val t = remember(s, omissao, aberta) {
        buildAnnotatedString {
            for (x in trechosDoCard(s, omissao, aberta)) withStyle(SpanStyle(
                color = if (x.omissao) (if (aberta) Color.White else Cor.azul) else Color.Unspecified,
                background = if (x.omissao) (if (aberta) Cor.azul else Cor.lilasClaro) else if (x.codigo) Cor.lilasClaro else Color.Unspecified,
                fontWeight = if (x.negrito) FontWeight.Bold else null, fontStyle = if (x.italico) FontStyle.Italic else null, fontFamily = if (x.codigo) Letra.plex else null,
            )) { append(x.texto) }
        }
    }
    BasicText(t, modifier, estilo.copy(color = cor, textAlign = alinhar))
}
/** Letra do card conforme o tamanho do texto: palavra grande, parágrafo confortável de ler. */
internal fun letraDoCard(s: String): TextStyle = when {
    s.length <= 40 -> Letra.numero.copy(fontSize = Letra.numero.fontSize * .85f, lineHeight = Letra.numero.lineHeight * .98f)
    s.length <= 110 -> Letra.titulo.copy(fontSize = Letra.titulo.fontSize * .85f, lineHeight = Letra.titulo.lineHeight * .88f)
    else -> Letra.leitura
}

/** Botão da largura toda, com 52 dp de altura. */
@Composable internal fun BotaoLargo(texto: String, onClick: () -> Unit, modifier: Modifier = Modifier, tipo: Tipo = Tipo.PRINCIPAL, icone: Icone? = null) = BotaoAlto(onClick, modifier.fillMaxWidth(), tipo, 52.dp) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { if (icone != null) Pixel(icone, 16.dp); T(texto, estilo = Letra.barra, linhas = 1) }
}
/** Botão alto que ocupa a largura que recebe; o conteúdo fica em coluna. */
@Composable internal fun BotaoAlto(onClick: () -> Unit, modifier: Modifier, tipo: Tipo, altura: Dp, descricao: String? = null, conteudo: @Composable ColumnScope.() -> Unit) {
    val i = remember { MutableInteractionSource() }; val p by i.collectIsPressedAsState(); val d = if (p) 1.dp else 0.dp
    Box(modifier.padding(end = 3.dp, bottom = 3.dp).clickable(i, null, role = Role.Button, onClick = onClick).then(if (descricao != null) Modifier.semantics { contentDescription = descricao } else Modifier)) {
        CompositionLocalProvider(LocalCor provides tipo.letra) {
            Column(Modifier.fillMaxWidth().offset(d, d).then(if (p) Modifier else Modifier.sombraDura(3.dp)).background(if (p && tipo == Tipo.PRINCIPAL) Cor.azulFundo else tipo.fundo).relevo(p).heightIn(min = altura).padding(horizontal = 4.dp, vertical = 6.dp), Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally, conteudo)
        }
    }
}

/** Campo de texto que conta a seleção, para esconder um trecho do card. */
@Composable internal fun CampoSelecao(valor: TextFieldValue, aoMudar: (TextFieldValue) -> Unit, rotulo: String, modifier: Modifier = Modifier, dica: String = "", erro: String? = null) = Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
    T(rotulo, estilo = Letra.miudo, cor = Cor.apagado)
    BasicTextField(valor, aoMudar, modifier.fillMaxWidth().semantics { contentDescription = rotulo; if (erro != null) error(erro) }, textStyle = Letra.corpo.copy(color = Cor.texto), minLines = 2, maxLines = 8, keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences), cursorBrush = SolidColor(Cor.azul)) { dentro ->
        Box(Modifier.background(Cor.campo).relevo(true).padding(12.dp)) { if (valor.text.isEmpty() && dica.isNotEmpty()) T(dica, cor = Cor.apagado, linhas = 2); dentro() }
    }
    if (erro != null) T(erro, Modifier.background(Cor.ambar).padding(horizontal = 6.dp, vertical = 2.dp), Letra.miudo)
}

/** Campo que abre uma folha com as opções: para listas longas (baralhos, vozes). */
@Composable internal fun Escolher(rotulo: String, valor: String, lista: List<Pair<String, String>>, modifier: Modifier = Modifier, aoMudar: (String) -> Unit) {
    var aberto by rememberSaveable { mutableStateOf(false) }; val nome = lista.find { it.first == valor }?.second ?: ""
    Column(modifier, Arrangement.spacedBy(5.dp)) {
        T(rotulo, estilo = Letra.miudo, cor = Cor.apagado)
        Row(Modifier.fillMaxWidth().clickable(role = Role.DropdownList) { aberto = true }.semantics { contentDescription = "$rotulo: $nome" }.background(Cor.campo).relevo(true).heightIn(min = 48.dp).padding(horizontal = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            T(nome, Modifier.weight(1f), linhas = 1); Pixel(Icone.left, 14.dp, Cor.azul, Giro.BAIXO)
        }
    }
    if (aberto) Folha(rotulo.uppercase(), { aberto = false }) {
        Column {
            lista.forEachIndexed { i, (v, n) -> Linha(onClick = { aoMudar(v); aberto = false }, ultima = i == lista.lastIndex) { T(n, Modifier.weight(1f).padding(vertical = 10.dp)); if (v == valor) Pixel(Icone.check, 16.dp, Cor.azul, descricao = "escolhido") } }
        }
    }
}

/* ---------- janela em fatias: a lista longa desenha só as linhas à vista ---------- */
internal enum class Fatia { TOPO, MEIO, PE }
/** Um pedaço da janela: as três fatias juntas têm o mesmo relevo e a mesma sombra de Janela. */
internal fun Modifier.fatia(f: Fatia): Modifier = fillMaxWidth().padding(end = 5.dp, bottom = if (f == Fatia.PE) 5.dp else 0.dp).drawBehind {
    val b = 2.dp.toPx(); val s = 5.dp.toPx(); val l = size.width; val h = size.height; val alto = if (f == Fatia.TOPO) s else 0f
    drawRect(Cor.sombra, Offset(l, alto), Size(s, h - alto + if (f == Fatia.PE) s else 0f))
    if (f == Fatia.PE) drawRect(Cor.sombra, Offset(s, h), Size(l - s, s))
    drawRect(Cor.janela, size = size)
    drawRect(Cor.claro, size = Size(b, h)); drawRect(Cor.escuro, Offset(l - b, 0f), Size(b, h))
    if (f == Fatia.TOPO) drawRect(Cor.claro, size = Size(l - b, b))
    if (f == Fatia.PE) drawRect(Cor.escuro, Offset(b, h - b), Size(l - b, b))
}.padding(horizontal = 2.dp)

/** A faixa de aviso do app, repetida dentro de telas que cobrem a casca. */
@Composable internal fun AvisoDaTela(modifier: Modifier = Modifier) {
    val mv = LocalMv.current; val a by mv.aviso.collectAsState(); val v = a ?: return
    Row(modifier.fillMaxWidth().sombraDura(4.dp).background(Cor.tela).border(2.dp, Cor.ciano).padding(start = 14.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
        T(v.texto, Modifier.weight(1f).padding(vertical = 10.dp), Letra.terminal, Cor.ciano, 3)
        val acao = v.acao
        if (acao != null) Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { mv.fecharAviso(v); v.aoTocar?.invoke() }.padding(horizontal = 14.dp), Alignment.Center) { T(acao, estilo = Letra.barra, cor = Cor.ambar) } else Spacer(Modifier.width(14.dp))
    }
}

/* ---------- gráficos ---------- */
/** Novos, aprendendo e revisões. */
internal val CORES_ESTUDO = listOf(Cor.azul, Cor.ambar, Cor.azulClaro)

/** Barras empilhadas. Tocar numa mostra o que ela diz. */
@Composable internal fun GraficoBarras(barras: List<BarraEstudo>, eixo: List<String>, descricao: String) {
    var toque by remember(barras) { mutableIntStateOf(-1) }; val maior = maxOf(1, barras.maxOfOrNull { it.total } ?: 1)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        T(barras.getOrNull(toque)?.dica ?: "$maior", estilo = Letra.miudo, cor = if (toque >= 0) Cor.texto else Cor.apagado)
        Box(Modifier.fillMaxWidth().height(120.dp).semantics { contentDescription = descricao; stateDescription = barras.getOrNull(toque)?.dica ?: "" }
            .pointerInput(barras) { detectTapGestures { p -> toque = (p.x / size.width * barras.size).toInt().coerceIn(0, barras.lastIndex).let { if (it == toque) -1 else it } } }
            .drawBehind {
                val passo = size.width / barras.size; val v = minOf(2.dp.toPx(), passo * .25f); val chao = size.height - 2.dp.toPx()
                if (toque >= 0) drawRect(Cor.lilasClaro, Offset(toque * passo, 0f), Size(passo, chao))
                barras.forEachIndexed { i, b ->
                    var y = chao
                    if (b.total == 0) drawRect(Cor.lilas, Offset(i * passo + v / 2, chao - 2.dp.toPx()), Size(passo - v, 2.dp.toPx()))
                    b.partes.forEachIndexed { j, x -> if (x > 0) { val h = maxOf(chao * x / maior, 2.dp.toPx()); y -= h; drawRect(CORES_ESTUDO[j % 3], Offset(i * passo + v / 2, y), Size(passo - v, h)) } }
                }
                drawRect(Cor.escuro, Offset(0f, chao), Size(size.width, 2.dp.toPx()))
            })
        Row(Modifier.fillMaxWidth(), if (eixo.size > 1) Arrangement.SpaceBetween else Arrangement.End) { for (e in eixo) T(e, estilo = Letra.miudo, cor = Cor.apagado, linhas = 1) }
    }
}

/** Acertos ao longo do tempo, com a meta tracejada. */
@Composable internal fun GraficoAcertos(pontos: List<PontoAcertos>, meta: Double) {
    var toque by remember(pontos) { mutableIntStateOf(-1) }
    val piso = maxOf(0.0, Math.floor((minOf(meta, pontos.minOf { it.v }) - .05) * 10) / 10)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        T(pontos.getOrNull(toque)?.let { "${it.rotulo}: ${porcentoEstudo(it.v)}, lembrou de ${it.certas} em ${it.n}" } ?: "100%", estilo = Letra.miudo, cor = if (toque >= 0) Cor.texto else Cor.apagado)
        Box(Modifier.fillMaxWidth().height(130.dp).background(Cor.campo).border(1.dp, Cor.lilas).semantics { contentDescription = "Acertos nas revisões, de ${pontos.first().rotulo} a ${pontos.last().rotulo}; o último é ${porcentoEstudo(pontos.last().v)}" }
            .pointerInput(pontos) { detectTapGestures { p -> toque = Math.round(p.x / size.width * (pontos.size - 1)).coerceIn(0, pontos.lastIndex).let { if (it == toque) -1 else it } } }.padding(8.dp)
            .drawBehind {
                fun x(i: Int) = size.width * i / (pontos.size - 1)
                fun y(v: Double) = (size.height * (1 - (v - piso) / (1 - piso))).toFloat()
                val g = 2.dp.toPx()
                drawLine(Cor.apagado, Offset(0f, y(meta)), Offset(size.width, y(meta)), g / 2, pathEffect = PathEffect.dashPathEffect(floatArrayOf(g * 3, g * 2)))
                drawPath(Path().apply { pontos.forEachIndexed { i, p -> if (i == 0) moveTo(x(0), y(p.v)) else lineTo(x(i), y(p.v)) } }, Cor.azul, style = Stroke(g))
                pontos.forEachIndexed { i, p -> if (pontos.size <= 40 || i == toque) { val r = if (i == toque) g * 2.5f else g * 1.4f; drawRect(if (i == toque) Color.Black else Cor.azul, Offset(x(i) - r, y(p.v) - r), Size(r * 2, r * 2)) } }
            })
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { T(porcentoEstudo(piso), estilo = Letra.miudo, cor = Cor.apagado); T("meta ${porcentoEstudo(meta)}", estilo = Letra.miudo, cor = Cor.apagado) }
    }
}
