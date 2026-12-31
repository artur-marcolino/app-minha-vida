package app.minhavida.novo.quadro

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.node.*
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.minhavida.novo.base.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/* Os robôs do elenco (nucleo/Robo.kt) desenhados na tela. Aqui não há forma nem cor nova: só onde pôr cada bloco no pixel certo e a hora de trocar de quadro. */

/** Cores que só o elenco usa. */
internal val Cor.silhueta @Composable @ReadOnlyComposable get() = if (escuro) Color(0xFF5D5355) else Color(0xFFC7B1BE)
internal val Cor.vaga @Composable @ReadOnlyComposable get() = if (escuro) Color(0xFF453E3F) else Color(0xFFE3D3DC)
internal fun corDoRobo(c: String) = Color(Robo.CORES[c] ?: Robo.CORES.getValue("anil"))
/** O andar dos ajudantes: um pouco da cor do agente. */
@Composable @ReadOnlyComposable internal fun andarDe(c: Color) = if (Cor.escuro) Cor.mistura(c, Color(0xFF232020), .07f) else Cor.mistura(c, Cor.sf, .10f)

/** O tempo de todos os robôs desta tela, em passos de 80 ms. Trocam de quadro juntos, então a tela se redesenha poucas vezes por segundo em vez de uma vez por robô. */
@Stable internal class Compasso { var t by mutableLongStateOf(0L); internal set }
internal val LocalCompasso = staticCompositionLocalOf { Compasso() }
private const val PASSO = 80L
/** Liga o compasso enquanto a tela está à vista. Com menos movimento, ou o app escondido, cada um fica no quadro que se lê sozinho. */
@Composable internal fun ComRobos(anda: Boolean = true, conteudo: @Composable () -> Unit) {
    val c = remember { Compasso() }; val calmo = LocalCalmo.current; val vida = LocalLifecycleOwner.current.lifecycle
    if (anda && !calmo) LaunchedEffect(c) { vida.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { delay(PASSO); c.t += PASSO } } }
    CompositionLocalProvider(LocalCompasso provides c, content = conteudo)
}
/** Cada robô começa num ponto diferente do ciclo, sempre o mesmo para o mesmo agente. */
internal fun atrasoDe(id: String): Int { var h = 7; for (c in id) h = (h * 31 + c.code) % 1997; return h }

private const val PISCA = 4200L; private const val FECHA = 4011L; private const val FLUTUA = 1120L
private fun Quadros.em(t: Long): Int = if (t < 0 || fim && t >= ms * 8L) 0 else ((t % ms) * q.size / ms).toInt()
/** Muda quando algum quadro muda: é o que manda redesenhar. */
private fun assinatura(l: List<Peca>, t: Long): Int { var h = 1; for (p in l) when (p) {
    is Quadros -> { val i = p.em(t); h = h * 31 + i; h = h * 31 + assinatura(p.q[i], t) }
    is Pisca -> { h = h * 31 + if (t >= 0 && t % PISCA >= FECHA) 1 else 0; h = h * 31 + assinatura(p.aberto, t) }
    is Grupo -> { if (p.sobe) h = h * 31 + if (t >= 0 && t % FLUTUA >= FLUTUA / 2) 1 else 0; h = h * 31 + assinatura(p.pecas, t) }
    else -> Unit }; return h }

private val CAMINHOS = HashMap<String, Path>()
private fun caminho(d: String) = CAMINHOS.getOrPut(d) { PathParser().parsePathString(d).toPath() }
/** As cores que mudam com o tema. */
@Immutable internal data class TintaDoRobo(val corpo: Color, val traco: Color, val ac: Color, val on: Color, val bg: Color) { fun de(k: Char) = when (k) { '#' -> corpo; 'o' -> Color(Robo.TINTA); '+' -> traco; 'r' -> ac; 'w' -> on; else -> bg } }
@Composable internal fun tinta(corpo: Color) = TintaDoRobo(corpo, Cor.pl, Cor.ac, Cor.on, Cor.bg)

/** Bloco no pixel inteiro, sem borda borrada: o mesmo arredondamento do navegador na maquete. */
private fun DrawScope.pecas(l: List<Peca>, e: Float, dx: Float, dy: Float, c: TintaDoRobo, t: Long) { for (p in l) when (p) {
    is Blocos -> { val r = p.r; val cor = c.de(p.cor); var i = 0; while (i < r.size) { val x0 = ((r[i] + dx) * e).roundToInt(); val y0 = ((r[i + 1] + dy) * e).roundToInt(); val x1 = ((r[i] + r[i + 2] + dx) * e).roundToInt(); val y1 = ((r[i + 1] + r[i + 3] + dy) * e).roundToInt(); if (x1 > x0 && y1 > y0) drawRect(cor, Offset(x0.toFloat(), y0.toFloat()), Size((x1 - x0).toFloat(), (y1 - y0).toFloat())); i += 4 } }
    is Traco -> drawIntoCanvas { k -> k.save(); k.scale(e, e); k.translate(dx, dy); k.drawPath(caminho(p.d), Paint().apply { color = c.de(p.cor); style = PaintingStyle.Stroke; strokeWidth = p.largura.toFloat(); strokeCap = StrokeCap.Square; isAntiAlias = false }); k.restore() }
    is Quadros -> pecas(p.q[p.em(t)], e, dx, dy, c, t)
    is Pisca -> pecas(if (t >= 0 && t % PISCA >= FECHA) p.fechado else p.aberto, e, dx, dy, c, t)
    is Grupo -> { val sobe = p.sobe && t >= 0 && t % FLUTUA >= FLUTUA / 2; val y = dy + p.dy - if (sobe) 1 else 0
        if (p.fraco) drawIntoCanvas { k -> k.saveLayer(Rect(0f, 0f, size.width, size.height), Paint().apply { alpha = .32f }); pecas(p.pecas, e, dx + p.dx, y, c, t); k.restore() } else pecas(p.pecas, e, dx + p.dx, y, c, t) }
} }

private data class RoboElemento(val d: Desenho, val c: TintaDoRobo, val k: Compasso, val atraso: Int, val anda: Boolean) : ModifierNodeElement<RoboNo>() {
    override fun create() = RoboNo(this); override fun update(node: RoboNo) = node.troca(this); override fun InspectorInfo.inspectableProperties() { name = "robô" }
}
private class RoboNo(var e: RoboElemento) : Modifier.Node(), DrawModifierNode, ObserverModifierNode {
    private var de = 0L; private var visto = 0; override val shouldAutoInvalidate get() = false
    private fun t() = if (e.anda) e.k.t - de + e.atraso else -1L
    override fun onAttach() { de = e.k.t; ouve() }
    fun troca(n: RoboElemento) { if (n == e) return; if (n.d !== e.d || n.k !== e.k) de = n.k.t; e = n; ouve(); invalidateDraw() }
    private fun ouve() { observeReads { visto = assinatura(e.d.pecas, t()) } }
    override fun onObservedReadsChanged() { val era = visto; ouve(); if (visto != era) invalidateDraw() }
    override fun ContentDrawScope.draw() { val t = androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { t() }; pecas(e.d.pecas, size.width / e.d.largo, 0f, 1f, e.c, t); drawContent() }
}

/** Um desenho do elenco com esta largura. anda = false: parado no quadro 0. */
@Composable internal fun Desenhado(d: Desenho, corpo: Color, largura: Dp, modifier: Modifier = Modifier, atraso: Int = 0, anda: Boolean = true) =
    Spacer(modifier.size(largura, largura * d.alto / d.largo).then(RoboElemento(d, tinta(corpo), LocalCompasso.current, atraso, anda)))

private fun modeloDe(m: String) = m.ifEmpty { "opus" }
/** O robô de um agente. A pose muda com um pulinho de uma célula; quem sai da fila é escrito na tela, uma linha por vez, por cima da sombra dele. */
@Composable internal fun RoboDoAgente(a: Agente, est: String, largura: Dp, modifier: Modifier = Modifier) {
    val ac = if (est == "trabalhando") acaoDoRobo(a.etapa) else ""; val m = modeloDe(a.modelo); val calmo = LocalCalmo.current
    val sombra = remember(a.oficio, m) { Robo.agente(a.oficio, m, "quieto", fraco = true) }; val d = if (est == "fila") sombra else remember(a.oficio, m, est, ac) { Robo.agente(a.oficio, m, est, ac) }
    var era by remember { mutableStateOf(est to ac) }; val pulo = remember { Animatable(0f) }; val nasce = remember { Animatable(1f) }; val atraso = remember(a.id) { atrasoDe(a.id) }
    LaunchedEffect(est, ac) { val (e0, _) = era; if (era == est to ac) return@LaunchedEffect; era = est to ac; if (calmo) return@LaunchedEffect
        if (e0 == "fila" && est != "pronto") { nasce.snapTo(0f); nasce.animateTo(1f, tween(600, easing = LinearEasing)) }
        pulo.snapTo(0f); pulo.animateTo(1f, tween(260, easing = LinearEasing)); pulo.snapTo(0f) }
    val alto = if (est == "falhou" || est == "pronto") 1.4f else .8f
    Box(modifier.semantics { contentDescription = "${Robo.oficio(a.oficio).nome}, ${NOME_DO_ESTADO[est] ?: est}"; role = Role.Image }) {
        if (nasce.value < 1f) Desenhado(sombra, corDoRobo(a.cor), largura, anda = false)
        Desenhado(d, corDoRobo(a.cor), largura, Modifier.graphicsLayer { val x = pulo.value; if (x > 0f && x < 1f) { val c = maxOf(3f, size.height / density / 10 * alto).roundToInt(); translationY = -(if (x < .45f) c else if (x < .8f) (c / 2f).roundToInt() else 0) * density } }
            .drawWithContent { val n = nasce.value; if (n >= 1f) drawContent() else clipRect(bottom = size.height * (n * 5).toInt() / 5f) { this@drawWithContent.drawContent() } }, atraso)
    }
}
/** Uma ideia ainda não é ninguém: só a forma, sem cor. */
@Composable internal fun RoboDaIdeia(oficio: String, largura: Dp, modifier: Modifier = Modifier) { val d = remember(oficio) { Robo.silhueta(oficio) }; Desenhado(d, Cor.silhueta, largura, modifier.semantics { contentDescription = "${Robo.oficio(oficio).nome}, ainda uma ideia"; role = Role.Image }, anda = false) }
/** A silhueta sem a margem do símbolo, para a faixa e para as telas vazias. */
@Composable internal fun Vulto(oficio: String, largura: Dp, cor: Color, modifier: Modifier = Modifier) { val d = remember(oficio) { Robo.silhueta(oficio).let { Desenho(26, it.alto, it.pecas) } }; Desenhado(d, cor, largura, modifier, anda = false) }

private val VISTO = listOf(".......++", ".....++..", "++.++....", "..++....."); private val ERRO = listOf("++", "++", "..", "++")
/** Os dois selos do ajudante, em blocos, fora do desenho dele. */
@Composable internal fun Selo(erro: Boolean, u: Dp, modifier: Modifier = Modifier) { val l = if (erro) ERRO else VISTO; val c = if (erro) Cor.tx else Cor.pl
    Spacer(modifier.size(u * l[0].length, u * l.size * 2).drawWithContent { val s = size.width / l[0].length; l.forEachIndexed { j, x -> x.forEachIndexed { i, k -> if (k == '+') { val x0 = (i * s).roundToInt(); val x1 = ((i + 1) * s).roundToInt(); val y0 = (j * 2 * s).roundToInt(); val y1 = ((j + 1) * 2 * s).roundToInt(); drawRect(c, Offset(x0.toFloat(), y0.toFloat()), Size((x1 - x0).toFloat(), (y1 - y0).toFloat())) } } } }) }
/** O ajudante: pequeno e sem braços, na cor do agente dele. */
@Composable internal fun RoboAjudante(h: Ajudante, a: Agente, largura: Dp, modifier: Modifier = Modifier) { val m = modeloDe(a.modelo); val d = remember(h.oficio, m, h.estado) { Robo.mini(h.oficio, m, h.estado) }
    Box(modifier.width(largura)) { Desenhado(d, corDoRobo(a.cor), largura, atraso = remember(a.id, h.id) { atrasoDe(a.id + h.id) })
        val grande = largura.value >= 56; if (h.estado == "pronto") Selo(false, if (grande) Unidade.DOIS else Unidade.UM_E_MEIO, Modifier.offset(Unidade.SELO_X, Unidade.UM).align(androidx.compose.ui.Alignment.TopEnd)) else if (h.estado == "falhou") Selo(true, if (grande) Unidade.DOIS_E_MEIO else Unidade.DOIS, Modifier.offset(Unidade.ERRO_X, Unidade.UM).align(androidx.compose.ui.Alignment.TopEnd)) }
}
private object Unidade { val UM = Dp(1f); val UM_E_MEIO = Dp(1.5f); val DOIS = Dp(2f); val DOIS_E_MEIO = Dp(2.5f); val SELO_X = Dp(9f); val ERRO_X = Dp(3f) }

/** Quem está na faixa: o pequeno de cada coluna. */
@Composable internal fun Pequeno(a: Agente, est: String, largura: Dp, modifier: Modifier = Modifier) { val p = when (est) { "vez", "quieto", "parado" -> "parado"; "pede" -> "recebe"; "fila", "pronto", "falhou" -> est; else -> "trabalhando" }; val m = modeloDe(a.modelo); val d = remember(a.oficio, m, p) { Robo.mini(a.oficio, m, p) }
    Desenhado(d, corDoRobo(a.cor), largura, modifier, remember(a.id) { atrasoDe(a.id) }, anda = p == "trabalhando") }
