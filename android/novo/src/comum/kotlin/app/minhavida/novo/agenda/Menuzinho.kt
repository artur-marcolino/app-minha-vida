package app.minhavida.novo.agenda

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import app.minhavida.novo.base.*
import kotlin.math.max
import kotlin.math.roundToInt

/** Uma linha do menu pequeno. marcada: a escolha de agora. ponto: bolinha de cor no lugar do ícone. */
internal class Op(val icone: Ph?, val nome: String, val marcada: Boolean = false, val ponto: Color? = null, val direita: String = "", val acao: () -> Unit)

/**
 * Menu pequeno que nasce do botão tocado. Um por botão: crie com rememberMenuzinho(), ponha Modifier.prende(m) no botão, chame m.abre() e desenhe com m.Itens(...) ou m.Caixinha { }.
 * Abre por cima de tudo, inclusive da folha e da caixa; com o teclado aberto, ele fica aberto.
 */
@Stable internal class Menuzinho { var aberto by mutableStateOf(false); internal var onde: LayoutCoordinates? = null; internal var fixo: Rect? = null
    fun abre(r: Rect? = null) { fixo = r; aberto = true }; fun fecha() { aberto = false }
    internal fun lugar(): Rect? = fixo ?: onde?.takeIf { it.isAttached }?.let { val o = it.positionOnScreen(); Rect(o.x, o.y, o.x + it.size.width, o.y + it.size.height) } }
@Composable internal fun rememberMenuzinho() = remember { Menuzinho() }
internal fun Modifier.prende(m: Menuzinho): Modifier = onPlaced { m.onde = it }

/**
 * A janelinha cobre a tela a partir do canto, e não de onde o botão está. O ponto a mais não é enfeite: no Compose 1.13.1, a que nasce exatamente em (0, 0) recebe os toques mas não é desenhada
 * (o leitor de tela a vê; só a foto mostra que ela falta). Prova: "o menu aparece desenhado", em novo_agenda.py e novo_notas.py.
 */
private val NA_TELA = object : PopupPositionProvider { override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) = IntOffset(0, 1) }

/** itens: null é um respiro. */
@Composable internal fun Menuzinho.Itens(itens: List<Op?>, nome: String = "Opções", titulo: String = "", cima: Boolean = false, esquerda: Boolean = false, largura: Dp = 220.dp) = Caixinha(nome, cima, esquerda, largura, 8.dp) {
    val pc = LocalCasca.current.noPc; if (titulo.isNotEmpty()) S(titulo, Modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 4.dp))
    for (o in itens) if (o == null) Spacer(Modifier.height(8.dp)) else Row(Modifier.fillMaxWidth().then(if (o.marcada) Modifier.escolha(true, 0.dp) { fecha(); o.acao() } else Modifier.toqueLinha(fora = 0.dp, canto = 16.dp) { fecha(); o.acao() }).heightIn(min = if (pc) 40.dp else 48.dp).padding(horizontal = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        if (o.ponto != null) Box(Modifier.width(22.dp), Alignment.Center) { Spacer(Modifier.size(10.dp).background(o.ponto, androidx.compose.foundation.shape.CircleShape)) } else if (o.icone != null) Ic(o.icone, if (pc) 20.dp else 22.dp, Cor.t2)
        T(o.nome, Modifier.weight(1f), linhas = 1); if (o.direita.isNotEmpty()) S(o.direita, linhas = 1); if (o.marcada) Ic(Icone.check, 18.dp)
    }
}

@Composable internal fun Menuzinho.Caixinha(nome: String, cima: Boolean = false, esquerda: Boolean = false, largura: Dp = 220.dp, margem: Dp = 8.dp, conteudo: @Composable ColumnScope.() -> Unit) {
    val a = remember { Animatable(0f) }; var vivo by remember { mutableStateOf(false) }; if (aberto && !vivo) vivo = true
    val dens = LocalDensity.current; val tecladoAlto = WindowInsets.ime.getBottom(dens); val teclado = tecladoAlto > 0
    LaunchedEffect(aberto) { if (aberto) a.animateTo(1f, some()) else { a.animateTo(0f, some(110)); vivo = false } }
    if (!vivo) return
    val focavel = remember { !teclado }; val eu = this; val calmo = LocalCalmo.current; val pc = LocalCasca.current.noPc
    // o campo de baixo que ainda tinha o foco traria o teclado de volta quando o menu fechasse
    val deBaixo = LocalFocusManager.current; if (focavel && !pc) LaunchedEffect(Unit) { deBaixo.clearFocus() }
    // sem o foco (teclado aberto), o Voltar vem pela janela de baixo
    if (!focavel) GestoDeVoltar(aberto, { _, _ -> }, {}) { fecha() }
    Popup(NA_TELA, onDismissRequest = { fecha() }, properties = PopupProperties(focusable = focavel, dismissOnClickOutside = false, clippingEnabled = false)) {
        var tela by remember { mutableStateOf<LayoutCoordinates?>(null) }; val foco = remember { FocusRequester() }; val dono = LocalFocusManager.current; var origem by remember { mutableStateOf(TransformOrigin.Center) }
        if (focavel && pc) LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
        Layout({
            Column(Modifier.graphicsLayer { val x = a.value; alpha = x; transformOrigin = origem; val s = if (calmo || !aberto) 1f else .94f + .06f * x; scaleX = s; scaleY = s }.focusRequester(foco)
                .onPreviewKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) { Key.Escape -> { fecha(); true }; Key.DirectionDown -> { dono.moveFocus(FocusDirection.Next); true }; Key.DirectionUp -> { dono.moveFocus(FocusDirection.Previous); true }; else -> false } }.focusGroup()
                .widthIn(largura, max(330f, largura.value).dp).width(IntrinsicSize.Max).solta(RoundedCornerShape(if (pc) 20.dp else 24.dp), altura = 14.dp).semantics { paneTitle = nome }.pointerInput(Unit) { detectTapGestures { } }.verticalScroll(rememberScrollState()).padding(margem)) { CompositionLocalProvider(LocalTinta provides Cor.tx) { conteudo() } }
        }, Modifier.fillMaxSize().onPlaced { tela = it }.pointerInput(Unit) { detectTapGestures(onPress = { eu.fecha() }) }) { med, k ->
            val g = 12.dp.roundToPx(); val v = 8.dp.roundToPx(); val teto = (k.maxHeight * .8f).toInt(); val p = med[0].measure(Constraints(0, (k.maxWidth - 2 * g).coerceAtLeast(0), 0, teto)); val o = tela?.takeIf { it.isAttached }?.positionOnScreen(); val r = lugar()?.let { l -> if (o == null) l else l.translate(-o.x, -o.y) } ?: Rect(k.maxWidth / 2f, k.maxHeight / 2f, k.maxWidth / 2f, k.maxHeight / 2f)
            val chao = k.maxHeight - tecladoAlto
            val x = (if (r.center.x > k.maxWidth / 2f && !esquerda) r.right.roundToInt() - p.width else r.left.roundToInt()).coerceIn(g, max(g, k.maxWidth - p.width - g))
            val y = (if (cima || r.bottom + v + p.height > chao - g) r.top.roundToInt() - p.height - v else r.bottom.roundToInt() + v).coerceIn(g, max(g, chao - p.height - g))
            layout(k.maxWidth, k.maxHeight) { origem = TransformOrigin(((r.center.x - x) / p.width.coerceAtLeast(1)).coerceIn(0f, 1f), if (y > r.top) 0f else 1f); p.place(x, y) }
        }
    }
}
