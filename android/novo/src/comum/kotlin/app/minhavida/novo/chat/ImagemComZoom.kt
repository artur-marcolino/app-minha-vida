package app.minhavida.novo.chat

import androidx.compose.animation.core.*
import androidx.compose.animation.splineBasedDecay
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import app.minhavida.nucleo.*
import coil3.compose.AsyncImage
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.math.*

/**
 * Onde a imagem está e de que tamanho. z = 1: ela inteira cabe na tela. Daí para cima, por roda, pinça ou toque duplo.
 * Uma imagem de baixo, do tamanho da tela, vale sempre; por cima, só o pedaço à vista, lido do arquivo na nitidez que o tamanho de agora pede.
 */
@Stable internal class ZoomDaImagem(private val escopo: CoroutineScope) {
    var tela by mutableStateOf(IntSize.Zero); /** em pontos da imagem; antes de ler o arquivo, só a proporção é certa */ var imagem by mutableStateOf(Size.Zero); var lida by mutableStateOf(false)
    var z by mutableFloatStateOf(1f); private set; var o by mutableStateOf(Offset.Zero); private set
    internal var pedaco by mutableStateOf<Pedaco?>(null); private var anda: Job? = null
    internal class Pedaco(val i: ImageBitmap, val de: Rect, val amostra: Int)

    /** Pontos da tela por ponto da imagem, com ela inteira à vista. */
    val cabe get() = if (tela.width == 0 || imagem.isEmpty()) 1f else min(tela.width / imagem.width, tela.height / imagem.height)
    /** O tamanho real; numa imagem menor que a tela, um pouco mais perto. */
    val real get() = (1f / cabe).let { if (lida && it > 1.05f) it else 2.4f }
    private val teto get() = max(6f, real * 3)
    val porcento get() = if (lida) (cabe * z * 100).roundToInt() else 0
    fun lugar(z: Float = this.z, o: Offset = this.o): Rect { val s = Size(imagem.width * cabe * z, imagem.height * cabe * z); return Rect(Offset(tela.width / 2f + o.x - s.width / 2, tela.height / 2f + o.y - s.height / 2), s) }
    private fun prende(o: Offset, z: Float): Offset { val x = max(0f, (imagem.width * cabe * z - tela.width) / 2); val y = max(0f, (imagem.height * cabe * z - tela.height) / 2); return Offset(o.x.coerceIn(-x, x), o.y.coerceIn(-y, y)) }
    /** Onde ela fica se o ponto p da tela não puder sair do lugar. */
    private fun emTornoDe(p: Offset, n: Float): Offset { val c = p - Offset(tela.width / 2f, tela.height / 2f); return c - (c - o) * (n / z) }

    fun para() { anda?.cancel(); anda = null }
    fun muda(k: Float, p: Offset, mais: Offset = Offset.Zero) { para(); val n = (z * k).coerceIn(1f, teto); o = prende(emTornoDe(p, n) + mais, n); z = n }
    fun arrasta(d: Offset) { para(); o = prende(o + d, z) }
    fun solta(v: Offset, d: Density) { if (z <= 1f || v.getDistance() < 200) return; para(); anda = escopo.launch { val de = o; var ate = Offset.Zero; val queda = splineBasedDecay<Offset>(d); AnimationState(Offset.VectorConverter, Offset.Zero, Offset(v.x, v.y)).animateDecay(queda) { ate = value; val n = prende(de + ate, z); if (n == o && ate != Offset.Zero) cancelAnimation(); o = n } } }
    /** Com mola, sem pular. */
    fun vai(n: Float, p: Offset = Offset(tela.width / 2f, tela.height / 2f)) { para(); val z0 = z; val o0 = o; val alvo = n.coerceIn(1f, teto); val fim = prende(emTornoDe(p, alvo), alvo); anda = escopo.launch { animate(0f, 1f, animationSpec = some(Tempo.T2)) { a, _ -> z = z0 + (alvo - z0) * a; o = o0 + (fim - o0) * a }; z = alvo; o = fim } }
    fun alterna(p: Offset) = vai(if (z > 1.01f) 1f else real, p)
    fun volta() { para(); z = 1f; o = Offset.Zero }

    /** O que está à vista, em pontos da imagem. */
    private fun aVista(): Rect { val l = lugar(); val s = cabe * z; return Rect(max(0f, -l.left / s), max(0f, -l.top / s), min(imagem.width, (tela.width - l.left) / s), min(imagem.height, (tela.height - l.top) / s)) }
    private fun amostra(): Int { var a = 1; while (a * 2 <= 1f / (cabe * z)) a *= 2; return a }
    /** O que está à vista está na nitidez da tela. */
    val nitida: Boolean get() = z <= 1.01f || pedaco?.let { val v = aVista(); it.amostra <= amostra() && it.de.left <= v.left + 1 && it.de.top <= v.top + 1 && it.de.right >= v.right - 1 && it.de.bottom >= v.bottom - 1 } == true
    /** O que ler agora: o que está à vista e uma beirada, para arrastar um pouco sem esperar. Nunca mais que LIMITE pontos na memória. */
    internal fun pedido(): Pair<Rect, Int>? { if (!lida || tela.width == 0 || nitida) return null; val v = aVista(); if (v.isEmpty) return null; var a = amostra(); fun pontos(r: Rect) = r.width.toDouble() * r.height / (a.toDouble() * a)
        while (pontos(v) > LIMITE) a *= 2; var m = .6f; var r = v; while (m > .05f) { r = Rect(max(0f, v.left - v.width * m), max(0f, v.top - v.height * m), min(imagem.width, v.right + v.width * m), min(imagem.height, v.bottom + v.height * m)); if (pontos(r) <= LIMITE) break; m /= 2; r = v }
        return if (pedaco?.let { it.amostra == a && it.de == r } == true) null else r to a }
    companion object { /** 8 milhões de pontos: 32 MB */ const val LIMITE = 8_000_000.0 }
}

/** O dedo e o mouse: pinça, roda, arrastar e toque duplo. Com a imagem inteira à vista, um dedo só de lado é de quem está em volta (passar para a outra). */
@Composable private fun Modifier.comZoom(g: ZoomDaImagem): Modifier = this
    .pointerInput(g) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(); if (e.type == PointerEventType.Scroll) { val c = e.changes.first(); val d = c.scrollDelta.y.coerceIn(-4f, 4f); if (d != 0f) { g.muda(exp(-d * .2f), c.position); c.consume() } } } } }
    .pointerInput(g) { detectTapGestures(onDoubleTap = { g.alterna(it) }) }
    .pointerInput(g) { awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false); g.para(); val v = VelocityTracker(); var andou = false; var somado = Offset.Zero; var pinca = false
        while (true) { val e = awaitPointerEvent(); val dedos = e.changes.filter { it.pressed }; if (dedos.isEmpty()) break
            if (dedos.size > 1) { pinca = true; val c = e.calculateCentroid(useCurrent = false); if (c != Offset.Unspecified) g.muda(e.calculateZoom(), c, e.calculatePan()); e.changes.forEach { if (it.positionChanged()) it.consume() }; v.resetTracking() }
            else if (g.z > 1f) { val c = dedos[0]; val d = c.positionChange(); somado += d; if (!andou && somado.getDistance() > viewConfiguration.touchSlop / 2) andou = true; if (andou && !c.isConsumed) { g.arrasta(d); v.addPosition(c.uptimeMillis, c.position); c.consume() } } }
        if (andou && !pinca) v.calculateVelocity().let { g.solta(Offset(it.x, it.y), this@pointerInput) }
    } }

/** Uma imagem que enche o lugar dela e se aproxima. aVista: a que ele olha agora; as vizinhas não leem o arquivo. */
@Composable internal fun ImagemComZoom(cs: Conversas, q: ArquivoConversa, modifier: Modifier = Modifier.fillMaxSize(), aVista: Boolean = true, zoom: ZoomDaImagem? = null) {
    val e = rememberCoroutineScope(); val g = zoom ?: remember(q.id) { ZoomDaImagem(e) }; var semRede by remember(q.id) { mutableStateOf(false) }; var arquivo by remember(q.id) { mutableStateOf<java.io.File?>(null) }; var falhou by remember(q.id) { mutableStateOf(false) }
    LaunchedEffect(q.id, aVista) { if (!aVista) return@LaunchedEffect; var n: Nitidez? = null
        try { val f = try { cs.anexador.baixar(q) } catch (x: CancellationException) { throw x } catch (_: Exception) { if (semRede) falhou = true; return@LaunchedEffect }
            arquivo = f; n = Nitidez.abre(f) ?: return@LaunchedEffect; g.imagem = Size(n.larg.toFloat(), n.alt.toFloat()); g.lida = true
            snapshotFlow { g.pedido() }.conflate().collect { p -> if (p != null) { val (r, a) = p; val x = floor(r.left).toInt(); val y = floor(r.top).toInt(); val x2 = min(n.larg, ceil(r.right).toInt()); val y2 = min(n.alt, ceil(r.bottom).toInt()); n.pedaco(x, y, x2, y2, a)?.let { i -> g.pedaco = ZoomDaImagem.Pedaco(i, Rect(x.toFloat(), y.toFloat(), x2.toFloat(), y2.toFloat()), a) } } else if (g.z <= 1.01f) g.pedaco = null }
        } finally { g.pedaco = null; withContext(NonCancellable) { n?.fecha() } } }
    if (falhou) { Vazio("Não consegui carregar a imagem.", "Confira a conexão e abra de novo.", Modifier.padding(start = 24.dp, end = 24.dp, top = if (NO_COMPUTADOR) 120.dp else topoDaTela() + 170.dp)); return }
    Box(modifier.clipToBounds().naoPuxaMenu().onSizeChanged { g.tela = it }.comZoom(g).semantics { contentDescription = "Imagem aberta"; stateDescription = "${g.porcento}%, ${if (g.nitida) "nítida" else "chegando"}, ${g.o.x.roundToInt()} ${g.o.y.roundToInt()}"
        customActions = listOf(CustomAccessibilityAction("Aproximar") { g.vai(g.z * 1.6f); true }, CustomAccessibilityAction("Afastar") { g.vai(g.z / 1.6f); true }, CustomAccessibilityAction("Ver inteira") { g.vai(1f); true }) }) {
        AsyncImage(if (semRede) arquivo else cs.anexador.endereco(q.id), q.nome, cs.anexador.imagens, Modifier.fillMaxSize().graphicsLayer { alpha = if (g.z > 1.01f && g.nitida) 0f else 1f; scaleX = g.z; scaleY = g.z; translationX = g.o.x; translationY = g.o.y }, contentScale = ContentScale.Fit,
            onSuccess = { if (!g.lida) g.imagem = Size(it.result.image.width.toFloat(), it.result.image.height.toFloat()) }, onError = { if (semRede) falhou = true else semRede = true })
        Spacer(Modifier.fillMaxSize().drawBehind { val p = g.pedaco ?: return@drawBehind; if (g.z <= 1.01f) return@drawBehind; val l = g.lugar(); val s = g.cabe * g.z; val x = (l.left + p.de.left * s).roundToInt(); val y = (l.top + p.de.top * s).roundToInt()
            drawImage(p.i, dstOffset = IntOffset(x, y), dstSize = IntSize((l.left + p.de.right * s).roundToInt() - x, (l.top + p.de.bottom * s).roundToInt() - y), filterQuality = FilterQuality.Medium) })
    }
}
