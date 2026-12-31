package app.minhavida.novo.base

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import kotlin.math.max

/* ================= botões ================= */

/** PRINCIPAL: o rosa, um por tela. NEUTRO: o comum. TEXTO: sem fundo. TINTA: confirmar algo que apaga ou para. SOLTO: sobre balão ou cartão neutro. */
enum class Tom { PRINCIPAL, NEUTRO, TEXTO, TINTA, SOLTO }
@Composable fun Botao(texto: String, aoTocar: () -> Unit, modifier: Modifier = Modifier, tom: Tom = Tom.NEUTRO, icone: Ph? = null, ligado: Boolean = true, altura: Dp = 48.dp, lado: Dp = 22.dp) {
    val (fundo, tinta) = when (tom) { Tom.PRINCIPAL -> Cor.ac to Cor.on; Tom.NEUTRO -> Cor.bu to Cor.tx; Tom.TEXTO -> Color.Transparent to Cor.tx; Tom.TINTA -> Cor.tx to Cor.bg; Tom.SOLTO -> Cor.sf to Cor.tx }
    CompositionLocalProvider(LocalTinta provides tinta) {
        Row(modifier.toque(ligado = ligado, aoTocar = aoTocar).graphicsLayer { alpha = if (ligado) 1f else .45f }.heightIn(min = altura).then(if (tom == Tom.TEXTO) Modifier else Modifier.background(fundo, CircleShape)).padding(horizontal = if (tom == Tom.TEXTO) 14.dp else lado, vertical = 8.dp), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            if (icone != null) Ic(icone, 20.dp); T(texto, estilo = Letra.botao, linhas = 1)
        }
    }
}
/** Botão redondo solto, com sombra. */
@Composable fun Redondo(icone: Ph, nome: String, tamanho: Dp = 56.dp, modifier: Modifier = Modifier, giro: Float = 0f, aoTocar: () -> Unit) =
    Box(modifier.toque(nome, aoTocar = aoTocar).size(tamanho).solta(CircleShape), Alignment.Center) { IcTroca(icone, cor = Cor.tx, giro = giro) }
/** Ícone que se toca, sem fundo, com alvo de 48. */
@Composable fun BotaoIcone(icone: Ph, nome: String, modifier: Modifier = Modifier, tamanho: Dp = 24.dp, cor: Color = Color.Unspecified, ligado: Boolean = true, aoTocar: () -> Unit) =
    Box(modifier.toque(nome, .9f, ligado, aoTocar = aoTocar).size(48.dp).graphicsLayer { alpha = if (ligado) 1f else .4f }, Alignment.Center) { IcTroca(icone, tamanho, cor) }
/** O ponto rosa: algo espera por ele. */
@Composable fun Ponto(aceso: Boolean, modifier: Modifier = Modifier, tamanho: Dp = 12.dp) {
    val a by animateFloatAsState(if (aceso) 1f else 0f, muda(), label = "ponto"); val ac = Cor.ac; val bg = Cor.bg
    Spacer(modifier.size(tamanho).graphicsLayer { alpha = a; val s = .3f + .7f * a; scaleX = s; scaleY = s }.drawBehind { drawCircle(bg, size.minDimension / 2 + 2.5.dp.toPx()); drawCircle(ac) })
}

/* ================= linhas, grupos, cartões ================= */

/** Título da área, na linha do botão do alto. direita: o que fica na mesma linha, no fim. */
@Composable fun TituloDaArea(texto: String, modifier: Modifier = Modifier, direita: (@Composable RowScope.() -> Unit)? = null) =
    Row(modifier.fillMaxWidth().padding(top = 6.dp, start = if (LocalCasca.current.noPc) 0.dp else 52.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) { T(texto, Modifier.weight(1f).semantics { heading() }, Letra.al); direita?.invoke(this) }
/** Título de um grupo de linhas. */
@Composable fun Grupo(texto: String, modifier: Modifier = Modifier, direita: (@Composable () -> Unit)? = null) = Row(modifier.fillMaxWidth().padding(top = 32.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) { S(texto, Modifier.weight(1f).semantics { heading() }, estilo = Letra.sForte); direita?.invoke() }

/** Linha de lista: 56 de altura, ou 64 com apoio embaixo. comeco e fim aceitam qualquer peça; icone desenha o círculo neutro com o ícone em ameixa. */
@Composable fun LinhaLista(titulo: String, modifier: Modifier = Modifier, apoio: String = "", icone: Ph? = null, corDoTitulo: Color = Color.Unspecified, estilo: TextStyle = Letra.texto, comeco: (@Composable () -> Unit)? = null, fim: (@Composable RowScope.() -> Unit)? = null, aoSegurar: (() -> Unit)? = null, aoTocar: (() -> Unit)?) =
    Row(modifier.fillMaxWidth().then(if (aoTocar != null) Modifier.toqueLinha(aoSegurar = aoSegurar, aoTocar = aoTocar) else Modifier).heightIn(min = if (apoio.isEmpty()) 56.dp else 64.dp).padding(vertical = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        comeco?.invoke() ?: icone?.let { CirculoIcone(it) }
        Column(Modifier.weight(1f)) { T(titulo, estilo = estilo, cor = corDoTitulo, linhas = if (apoio.isEmpty()) 2 else 1); if (apoio.isNotEmpty()) S(apoio, linhas = 2) }
        fim?.invoke(this)
    }
@Composable fun CirculoIcone(icone: Ph, modifier: Modifier = Modifier, tamanho: Dp = 40.dp, fundo: Color = Cor.bu, cor: Color = Cor.pl) = Box(modifier.size(tamanho).background(fundo, CircleShape), Alignment.Center) { Ic(icone, tamanho / 2, cor) }
/** Cartão solto: só para o que pede resposta. */
@Composable fun Cartao(modifier: Modifier = Modifier, conteudo: @Composable ColumnScope.() -> Unit) = Column(modifier.fillMaxWidth().solta().padding(start = 22.dp, end = 22.dp, top = 20.dp, bottom = 18.dp), content = conteudo)
/** Recado dentro da tela, com um botão: erro, sem conexão, algo que espera. */
@Composable fun Recado(texto: String, botao: String? = null, modifier: Modifier = Modifier, apagado: Boolean = false, acao: () -> Unit = {}) = Row(modifier.fillMaxWidth().background(Cor.bu, Forma.balao).heightIn(min = 68.dp).padding(start = 20.dp, end = 10.dp, top = 10.dp, bottom = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    T(texto, Modifier.weight(1f), cor = if (apagado) Cor.t2 else Color.Unspecified); if (botao != null) Botao(botao, acao, tom = Tom.SOLTO)
}
/** Nada aqui: o que falta e, se houver, o que fazer. */
@Composable fun Vazio(titulo: String, texto: String = "", modifier: Modifier = Modifier, botao: String? = null, acao: () -> Unit = {}) = Column(modifier) { T(titulo, estilo = Letra.t1); if (texto.isNotEmpty()) T(texto, Modifier.padding(top = 6.dp, bottom = 20.dp), cor = Cor.t2); if (botao != null) Botao(botao, acao) }
/** O item foi apagado em outro aparelho (ou o aviso que trouxe até aqui é velho). Toda tela de um item só cai aqui em vez de quebrar. */
@Composable fun NaoExisteMais(oQue: String = "Isto") { val c = LocalCasca.current; Column(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = topoDaTela() + 96.dp)) { Vazio("$oQue não existe mais", "Pode ter sido apagado em outro aparelho.", botao = "Voltar") { if (!c.voltar()) c.trocar("chat/inicio") } } }
/** Carregando: n linhas no lugar das de verdade. */
@Composable fun Esqueleto(n: Int = 4, modifier: Modifier = Modifier, altura: Dp = 56.dp) {
    val a = rememberInfiniteTransition(label = "esqueleto").animateFloat(.95f, .4f, infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "a"); val tr = Cor.tr
    Column(modifier.fillMaxWidth().semantics { contentDescription = "Carregando" }) { for (i in 0 until n) Spacer(Modifier.fillMaxWidth().height(altura).drawBehind { val r = CornerRadius(6.dp.toPx()); val h = size.height / 2; drawRoundRect(tr, Offset(0f, h - 16.dp.toPx()), Size(size.width * listOf(.62f, .48f, .7f, .4f, .56f)[i % 5], 11.dp.toPx()), r, alpha = a.value); drawRoundRect(tr, Offset(0f, h + 4.dp.toPx()), Size(size.width * listOf(.34f, .26f, .4f, .22f, .3f)[i % 5], 9.dp.toPx()), r, alpha = a.value * .7f) }) }
}

/* ================= escolhas ================= */

/** Interruptor. */
@Composable fun Interruptor(ligado: Boolean, nome: String, modifier: Modifier = Modifier, aoMudar: (Boolean) -> Unit) {
    val x by animateFloatAsState(if (ligado) 1f else 0f, muda(), label = "chave"); val v = vibrador(); val tr = Cor.tr; val pl = Cor.pl; val sf = Cor.sf
    Spacer(modifier.size(52.dp, 48.dp).toggleable(ligado, interactionSource = null, indication = null, role = Role.Switch) { v(Vibra.LEVE); aoMudar(it) }.semantics { contentDescription = nome }.drawBehind {
        drawRoundRect(lerp(tr, pl, x), Offset(0f, 9.dp.toPx()), Size(size.width, 30.dp.toPx()), CornerRadius(15.dp.toPx())); val c = Offset((15 + 22 * x).dp.toPx(), size.height / 2); drawCircle(Color(0x33280A1C), 12.5.dp.toPx(), c + Offset(0f, 1.dp.toPx())); drawCircle(sf, 12.dp.toPx(), c)
    })
}
/** Linha com interruptor: a linha toda se toca. */
@Composable fun LinhaChave(titulo: String, ligado: Boolean, modifier: Modifier = Modifier, apoio: String = "", aoMudar: (Boolean) -> Unit) = LinhaLista(titulo, modifier, apoio, fim = { Interruptor(ligado, titulo, Modifier.clearAndSetSemantics { }, aoMudar) }) { aoMudar(!ligado) }
/** Abas em pílula: a marca escorrega até a escolhida. */
@Composable fun Abas(l: List<String>, escolhida: Int, modifier: Modifier = Modifier, aoEscolher: (Int) -> Unit) {
    val x by animateFloatAsState(escolhida.toFloat(), muda(), label = "aba"); val bu = Cor.bu; val tx = Cor.tx; val v = vibrador()
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp).selectableGroup().drawBehind { val r = CornerRadius(size.height / 2); drawRoundRect(bu, cornerRadius = r); val w = size.width / l.size; drawRoundRect(tx, Offset(w * x, 0f), Size(w, size.height), r) }, verticalAlignment = Alignment.CenterVertically) {
        l.forEachIndexed { i, t -> val on = i == escolhida; val c by androidx.compose.animation.animateColorAsState(if (on) Cor.sf else Cor.tx, some(), label = "cor")
            Box(Modifier.weight(1f).heightIn(min = 48.dp).selectable(on, interactionSource = null, indication = null, role = Role.Tab) { if (!on) { v(Vibra.LEVE); aoEscolher(i) } }.padding(horizontal = 6.dp), Alignment.Center) { T(t, estilo = if (on) Letra.botao else Letra.texto, cor = c, linhas = 1) } }
    }
}
/** Pílulas de escolher uma ou várias. */
@Composable fun Ficha(texto: String, marcada: Boolean, modifier: Modifier = Modifier, icone: Ph? = null, aoTocar: () -> Unit) {
    val f by androidx.compose.animation.animateColorAsState(if (marcada) Cor.tx else Cor.bu, some(), label = "fundo"); val c by androidx.compose.animation.animateColorAsState(if (marcada) Cor.bg else Cor.tx, some(), label = "tinta")
    Row(modifier.toque(aoTocar = aoTocar).semantics { selected = marcada }.heightIn(min = 48.dp).drawBehind { drawRoundRect(f, cornerRadius = CornerRadius(size.height / 2)) }.padding(horizontal = 17.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { if (icone != null) Ic(icone, 20.dp, c); T(texto, estilo = if (marcada) Letra.botao else Letra.texto, cor = c, linhas = 1) }
}
/** O círculo de marcar. icone: outro sinal no lugar do visto. */
@Composable fun Marca(feita: Boolean, modifier: Modifier = Modifier, tamanho: Dp = 24.dp, icone: Ph = Icone.check) {
    val a by animateFloatAsState(if (feita) 1f else 0f, muda(), label = "marca"); val pl = Cor.pl; val t2 = Cor.t2; val bg = Cor.bg
    Box(modifier.size(tamanho).drawBehind { if (a < 1f) drawCircle(t2, size.minDimension / 2 - .875.dp.toPx(), style = Stroke(1.75.dp.toPx()), alpha = 1 - a); if (a > 0f) drawCircle(pl, alpha = a) }, Alignment.Center) { Ic(icone, tamanho * .62f, bg, Modifier.graphicsLayer { alpha = a; val s = .6f + .4f * a; scaleX = s; scaleY = s }) }
}
/** Trabalho em andamento. Só use onde algo está mesmo acontecendo: é a única coisa que se mexe com a tela parada. */
@Composable fun Gira(tamanho: Dp = 24.dp, modifier: Modifier = Modifier) {
    val g = rememberInfiniteTransition(label = "gira").animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "g"); val tr = Cor.tr; val ac = Cor.ac
    Spacer(modifier.size(tamanho).drawBehind { val e = size.width / 10; val s = Stroke(e, cap = StrokeCap.Round); val r = Size(size.width - e, size.height - e); val o = Offset(e / 2, e / 2); drawCircle(tr, r.width / 2, style = Stroke(e)); rotate(g.value) { drawArc(ac, -90f, 90f, false, o, r, style = s) } })
}

/* ================= escrever dentro de uma folha ou tela ================= */

/** Campo comum: fundo neutro, 52 de altura. Para o que se escreve fora da caixa. O teclado de números é KeyboardType.Decimal. */
@Composable fun Campo(estado: TextFieldState, dica: String, modifier: Modifier = Modifier, linhas: Int = 1, teclado: KeyboardType = KeyboardType.Text, acao: ImeAction = ImeAction.Default, foco: FocusRequester? = null, estilo: TextStyle = Letra.texto, fim: (@Composable () -> Unit)? = null, aoTerminar: (() -> Unit)? = null) {
    val tx = Cor.tx
    BasicTextField(estado, modifier.fillMaxWidth().then(if (foco != null) Modifier.focusRequester(foco) else Modifier).semantics { contentDescription = dica }, textStyle = estilo.copy(color = tx), cursorBrush = SolidColor(Cor.ac),
        keyboardOptions = KeyboardOptions(capitalization = if (teclado == KeyboardType.Text) KeyboardCapitalization.Sentences else KeyboardCapitalization.None, keyboardType = teclado, imeAction = acao), onKeyboardAction = if (aoTerminar != null) { _ -> aoTerminar() } else null,
        lineLimits = if (linhas == 1) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(1, linhas), decorator = { campo ->
            Row(Modifier.background(Cor.bu, androidx.compose.foundation.shape.RoundedCornerShape(18.dp)).heightIn(min = 52.dp).padding(start = 18.dp, end = if (fim == null) 18.dp else 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).padding(vertical = 12.dp), Alignment.CenterStart) { if (estado.text.isEmpty()) T(dica, estilo = estilo, cor = Cor.t2, linhas = 1); campo() }; fim?.invoke()
            }
        })
}

/* ================= a página que rola ================= */

/** Margens de uma tela: a barra do Android em cima, 24 dos lados, e embaixo o espaço da caixa ou do rodapé. */
@Composable fun margensDaTela(comCaixa: Boolean = LocalTela.current.cx != null): PaddingValues = if (LocalCasca.current.noPc) PaddingValues(start = 48.dp, end = 48.dp, top = 22.dp, bottom = 110.dp) else PaddingValues(start = 24.dp, end = 24.dp, top = topoDaTela(), bottom = rodape() + if (comCaixa) 84.dp else 20.dp)
/**
 * A tela comum: título na linha do botão e o conteúdo que rola. As barras saem e voltam sozinhas.
 * Dê key e contentType aos itens. itens recebe os da área; lista, se a tela precisar mandar na rolagem.
 */
@Composable fun Pagina(titulo: String? = null, direita: (@Composable RowScope.() -> Unit)? = null, comCaixa: Boolean = LocalTela.current.cx != null, lista: LazyListState = rememberLazyListState(), itens: LazyListScope.() -> Unit) =
    LazyColumn(Modifier.fillMaxSize().imePadding(), lista, margensDaTela(comCaixa)) { if (titulo != null) item("título", "título") { TituloDaArea(titulo, direita = direita) }; itens() }
