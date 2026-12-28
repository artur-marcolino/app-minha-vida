package app.minhavida.novo.agenda

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.novo.pc.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.JsonObject
import kotlin.math.*

/* Agenda no computador: semana (padrão), dia e mês, com o mouse e o teclado. A coluna do lado, o mês e as teclas estão em AgendaPcLado.kt. As medidas aqui são em dp, como no protótipo. */

internal enum class Vista(val nome: String, val tecla: String) { DIA("Dia", "D"), SEMANA("Semana", "S"), MES("Mês", "M") }
internal val LETRA_BLOCO = Letra.s.copy(fontWeight = FontWeight.Medium, lineHeight = 20.sp)
private const val X0 = 62f

/** Um compromisso desenhado: a chave é a mesma em todas as vistas, então ele anda de uma para a outra. */
internal class BlocoPc(val e: Evento, val dia: String, val r: Rect, val i: Int, val lado: Int) { val chave get() = e.id + "|" + (if (e.diaT > 1) "" else dia) }
/** O que está na mão do mouse. ini e fim em minutos; x e y do ponteiro, na grade. */
@Stable internal class NaMao(val tipo: Tipo, val b: BlocoPc?, val i0: Int, val m0: Int, val p0: Offset, val dx: Float, val dy: Float) { enum class Tipo { CRIA, MOVE, TOPO, PE, MES }
    var on by mutableStateOf(false); var x by mutableFloatStateOf(p0.x); var y by mutableFloatStateOf(p0.y); var ini by mutableIntStateOf(m0); var fim by mutableIntStateOf(m0 + 15); var i by mutableIntStateOf(i0); var dia0 = ""; var dia by mutableStateOf(""); var borda: Job? = null; var lado = 0; var levou by mutableIntStateOf(0) }

@Stable internal class AgendaNoPc(inicio: String, vista: Vista, val c: Casca, val escopo: CoroutineScope, private val guardaVista: (Vista) -> Unit) {
    lateinit var m: Mesa; var d by mutableStateOf(inicio); private set; var vista by mutableStateOf(vista); private set; val foco = FocusRequester()
    /** O compromisso aberto na coluna do lado (id e dia) e o formulário no lugar dele. */
    var sel by mutableStateOf<Pair<String, String>?>(null); var form by mutableStateOf<FormAgenda?>(null); var focado by mutableStateOf<String?>(null)
    var lido by mutableStateOf<Entendido?>(null); var arr by mutableStateOf<NaMao?>(null); var provis by mutableStateOf<Triple<String, Int, Int>?>(null); val origens = HashMap<String, Origem>(); val doNovo = Origem(12.dp); var acesas by mutableStateOf(emptySet<String>())
    var larg by mutableFloatStateOf(0f); val lado get() = larg >= 1240; val ultra get() = larg >= 2560; val rol = ScrollState(0); var horaAntes = 0f
    fun seco() = c.mesa?.let { it.porTecla || it.calmo } == true
    fun foca() { runCatching { foco.requestFocus() } }

    /* ---------- cada compromisso anda do lugar velho ao novo ---------- */
    val vivos = HashMap<String, LayoutCoordinates>(); var vi: LayoutCoordinates? = null; var antes: Map<String, Rect> = emptyMap(); private set; var voo = 0; private set; val daqui = HashMap<String, Rect>(); var dens = 1f
    private fun capta() { val v = vi?.takeIf { it.isAttached }; val box = Rect(0f, -40f, 1e6f, (v?.size?.height ?: 0) / dens + 40); antes = if (v == null || seco()) emptyMap() else vivos.mapNotNull { (k, l) -> if (!l.isAttached) null else v.localBoundingBoxOf(l, false).let { r -> Rect(r.left / dens, r.top / dens, r.right / dens, r.bottom / dens) }.takeIf { it.overlaps(box) }?.let { k to it } }.toMap(); val eu = ++voo; escopo.launch { delay(90); if (voo == eu) { antes = emptyMap() } } }
    val entra = Movel(1f, escopo); var sentido = 1; private set
    fun ver(v: Vista) { if (v == vista) return; capta(); vista = v; guardaVista(v) }
    fun vai(x: String, calmo: Boolean = false, fica: Boolean = false) { if (x == d) return; val mesma = when (vista) { Vista.SEMANA -> dom(x) == dom(d); Vista.MES -> x.take(7) == d.take(7); Vista.DIA -> false }; sentido = if (x > d) 1 else -1; d = x; if (!fica) { sel = null; form = null }; m.viva.passou(x)
        if (mesma) return; if (calmo || seco()) entra.poe(1f) else { entra.poe(0f); entra.vai(1f, 0f, tween(200, easing = Curva.sai)) } }
    fun dom(x: String) = somaDias(x, -dow(x)); fun dias(): List<String> = if (vista == Vista.DIA) listOf(d) else dom(d).let { a -> List(7) { somaDias(a, it) } }
    fun passo(n: Int) = vai(if (vista == Vista.MES) somaMes(d.take(7), n).let { q -> "$q-%02d".format(min(diaDe(d), java.time.YearMonth.parse(q).lengthOfMonth())) } else somaDias(d, n * if (vista == Vista.SEMANA) 7 else 1))
    fun acende(x: String, novos: Set<String>) { vai(x, calmo = true, fica = true); acesas = novos; if (novos.isNotEmpty()) escopo.launch { delay(1200); acesas = emptySet() } }

    /* ---------- abrir e editar ---------- */
    fun abre(e: Evento?, dia: String = d, de: Origem? = null) { form = null; if (e == null) { sel = null; return }; sel = e.id to dia; if (lado) return
        var x: FormAgenda? = null; c.folha("Compromisso", NoPc.BALAO, de ?: origens[e.id + "|" + dia] ?: origens[e.id + "|"], larguraPc = 380.dp, aoFechar = { if (x == null) sel = null }) { h -> val m = aMesa(); val y = m.achar(e.id, dia); if (y == null) LaunchedEffect(Unit) { h.fechar() } else Detalhe(m, y, Modifier, Modifier, { x = FormAgenda.de(m, y); h.fechar(); c.abrirForm(m.viva, x!!, true, origens[y.id + "|" + dia] ?: origens[y.id + "|"]) { sel = null } }) { h.fechar() } } }
    fun edita(e: Evento, dia: String = d) { if (!e.podeEditar) { c.aviso("Só quem organizou pode mudar"); return }; sel = e.id to dia; if (lado) form = FormAgenda.de(m, e) else c.abrirForm(m.viva, FormAgenda.de(m, e), true, origens[e.id + "|" + dia] ?: origens[e.id + "|"]) { sel = null } }
    fun novo(f: FormAgenda, balao: Boolean = false, de: Origem? = null) = c.abrirForm(m.viva, f, balao, de) { provis = null; foca() }
    fun aberto(): Evento? = sel?.let { m.achar(it.first, it.second) }
    fun larga() { arr?.borda?.cancel(); arr = null }

    /** Soltou: muda dia ou hora, perguntando quais dias quando repete. onde: de onde ele voa até o lugar novo. */
    fun solta(e: Evento, dia: String, novoDia: String, ini: Int?, fim: Int?, onde: Rect?) {
        val n = diasEntre(dia, novoDia); val h = ini?.let { hm(it) } ?: e.hora; val f = fim?.let { hm(it) } ?: e.fimOu; if (n == 0 && h == e.hora && (f == e.fimOu || e.hora.isEmpty())) { if (onde != null) volta(e, dia, onde); return }
        val muda = if (e.hora.isEmpty()) objeto("dia" to somaDias(e.diaInicio, n), "hora" to "", "fim" to "", "diaFim" to somaDias(e.diaFim, n)) else objeto("dia" to somaDias(e.diaInicio, n), "hora" to h, "fim" to f, "diaFim" to if (fim != null && e.diaFim == somaDias(e.diaInicio, 1) && f > h) somaDias(e.diaInicio, n) else somaDias(e.diaFim, n))
        c.quaisDias(m, e, "mudar", desistiu = { if (onde != null) volta(e, dia, onde) }) { al -> if (onde != null) daqui[e.id + "|" + (if (e.diaT > 1) "" else novoDia)] = onde; val v = m.viva.mudar(e, muda, al); if (n != 0) vai(novoDia, calmo = true, fica = true); if (sel?.first == e.id) sel = e.id to novoDia
            c.aviso(if (n != 0) "Foi para ${emQue(novoDia).drop(3)}" + (if (h.isEmpty()) "" else ", $h") else "$h às $f", desfazer = v.volta) }
    }
    private val voltas = mutableStateMapOf<String, Int>(); fun voltou(k: String) = voltas[k] ?: 0
    private fun volta(e: Evento, dia: String, onde: Rect) { val k = e.id + "|" + (if (e.diaT > 1) "" else dia); daqui[k] = onde; voltas[k] = voltou(k) + 1 }
}

/* ---------- uma peça que voa ---------- */
/** Põe a peça em r (dp, na caixa em que ela mora) e a faz andar quando r muda ou quando a vista troca. dy: quanto somar para passar da vista para esta caixa. preso: segue o mouse, sem animação. */
@Composable internal fun PecaQueVoa(s: AgendaNoPc, chave: String, r: Rect, dy: () -> Float, modifier: Modifier = Modifier, preso: Rect? = null, conteudo: @Composable BoxScope.() -> Unit) {
    val k = remember { Animatable(1f) }; val de = remember { mutableStateListOf(r, r) }; // é estado: sem animação (seco) nada mais avisa que o lugar mudou
    var nasce by remember { mutableStateOf(false) }; val pr = rememberUpdatedState(preso)
    fun agora() = lerR(de[0], de[1], k.value)
    remember { if (s.antes.isNotEmpty()) { val a = s.antes[chave]; if (a != null) de[0] = a.translate(0f, dy()) else nasce = true }; 0 }
    val vez = s.voltou(chave); val alvo = r to vez
    LaunchedEffect(alvo) { val d = s.daqui.remove(chave); if (d == null && de[1] == r && de[0] == r && !nasce) return@LaunchedEffect; if (s.seco()) { de[0] = r; de[1] = r; k.snapTo(1f); return@LaunchedEffect }; de[0] = d ?: if (de[1] == r) de[0] else agora(); de[1] = r; k.snapTo(0f); if (nasce) { delay(60); k.animateTo(1f, some(200)); nasce = false } else k.animateTo(1f, tween(300, easing = Curva.fo)); de[0] = r }
    // a leitura de k refaz só o lugar desta peça
    Box(Modifier.offset { val q = pr.value ?: agoraOu(k.value, de, r, alvo.second); IntOffset((q.left * density).roundToInt(), (q.top * density).roundToInt()) }.layout { me, _ -> val q = pr.value ?: agoraOu(k.value, de, r, alvo.second); val w = (q.width * density).roundToInt().coerceAtLeast(1); val h = (q.height * density).roundToInt().coerceAtLeast(1); val p = me.measure(Constraints.fixed(w, h)); layout(w, h) { p.place(0, 0) } }
        .onPlaced { s.vivos[chave] = it }.then(modifier).graphicsLayer { alpha = if (nasce) k.value.let { if (it >= 1f) 0f else it } else 1f }, content = conteudo)
    DisposableEffect(chave) { onDispose { s.vivos -= chave } }
}
@Suppress("UNUSED_PARAMETER") private fun agoraOu(k: Float, de: List<Rect>, r: Rect, v: Int) = if (de[1] != r) (if (k >= 1f) de[1] else lerR(de[0], de[1], k)) else lerR(de[0], de[1], k)
internal fun lerR(a: Rect, b: Rect, k: Float) = if (a === b) b else Rect(entre(a.left, b.left, k), entre(a.top, b.top, k), entre(a.right, b.right, k), entre(a.bottom, b.bottom, k))

/* ---------- a tela ---------- */
@Composable internal fun AgendaDoComputador(t: TelaViva) {
    val m = aMesa(); val c = t.casca; val mv = LocalMv.current; val escopo = rememberCoroutineScope(); val dens = androidx.compose.ui.platform.LocalDensity.current.density
    var guardado by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(t.txt("d").ifEmpty { m.hoje }) }
    val s = remember { AgendaNoPc(guardado, Vista.entries.find { it.name == t.txt("vista").uppercase() } ?: Vista.entries.find { it.name == mv.prefs.getString("novo.agenda.vista", "") } ?: Vista.SEMANA, c, escopo) { mv.prefs.edit().putString("novo.agenda.vista", it.name).apply() } }
    s.m = m; s.dens = dens; s.larg = t.largura.value; SideEffect { guardado = s.d }; AvisaRecusa(m); DisposableEffect(s) { IR_PARA.vai = s::acende; onDispose { IR_PARA.vai = null } }
    LaunchedEffect(s.d) { m.viva.passou(s.d); m.viva.marcados.clear() }; LaunchedEffect(Unit) { delay(60); s.foca() }
    var hojeAntes by remember { mutableStateOf(m.hoje) }; LaunchedEffect(m.hoje) { if (m.hoje != hojeAntes) { if (s.d == hojeAntes) s.vai(m.hoje); hojeAntes = m.hoje } }
    // Esc e voltar: larga o que está na mão, fecha o formulário, desmarca
    t.AoVoltar(s.arr != null || s.form != null || s.sel != null) { val f = s.form; if (s.arr != null) s.larga() else if (f != null) { s.form = null; c.guardaSolto(m.viva, f) } else s.sel = null; s.foca(); true }
    LaunchedEffect(t.assentada) { if (!t.assentada) return@LaunchedEffect; if (t.txt("abre").isNotEmpty()) { delay(80); s.m.achar(t.txt("abre"))?.let { s.vai(it.dia, true); s.abre(it, it.dia) } }; if (t.txt("texto").isNotEmpty()) { t.escreve(t.txt("texto")); t.focaCaixa() }; if (t.txt("novo").isNotEmpty()) s.novo(FormAgenda.novo(s.m, s.d)) }
    val caixa = caixaDoPc(t, s, m); t.UsaCaixa(if (s.lado) null else caixa); val ln = Cor.ln; val entraLado = Modifier.padding(top = 12.dp, bottom = 24.dp)
    CompositionLocalProvider(LocalTinta provides Cor.tx) { Row(Modifier.fillMaxSize()) {
        if (s.ultra) Column(entraLado.width(300.dp).fillMaxHeight().drawBehind { drawRect(ln, Offset(size.width - density, 0f), Size(density, size.height)) }.teclas(s).verticalScroll(rememberScrollState()).padding(start = 28.dp, end = 24.dp, top = 14.dp)) { ColunaDaEsquerda(s, m) }
        Column(Modifier.weight(1f).fillMaxHeight().teclas(s).focusRequester(s.foco).focusable().padding(start = 40.dp, end = 28.dp, top = 22.dp, bottom = if (s.lado) 0.dp else 96.dp)) {
            Alto(s, m); Box(Modifier.weight(1f).fillMaxWidth().padding(top = 18.dp).onPlaced { s.vi = it }) { when (s.vista) { Vista.MES -> MesNoPc(s, m); Vista.DIA -> Row(Modifier.fillMaxSize(), Arrangement.spacedBy(36.dp)) { Box(Modifier.weight(1f, false).widthIn(max = 860.dp).fillMaxHeight()) { Grade(s, m) }; if (s.larg >= 1000) Column(Modifier.width(300.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) { MesPequeno(s.d, m.hoje) { s.vai(it) }; GrupoDoLado("Próximas duas semanas", 22); DuasSemanas(m) { e -> s.vai(e.dia); s.abre(e, e.dia) } } }; Vista.SEMANA -> Grade(s, m) } }
        }
        if (s.lado) Column(entraLado.width(if (s.ultra) 420.dp else 360.dp).fillMaxHeight().drawBehind { drawRect(ln, Offset.Zero, Size(density, size.height)) }) { ColunaDoLado(s, m, Modifier.weight(1f)); Box(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 4.dp)) { CaixaPc(t, caixa) } }
    } }
}

/* ---------- semana e dia: a mesma grade ---------- */
private class Medidas(val dias: List<String>, hoje: String, val larg: Float, alt: Float, semana: Boolean) {
    private val h = dias.indexOf(hoje); private val f = if (semana && h >= 0) 1.5f else 1f; private val u = (larg - X0) / (dias.size - 1 + f); val hora = ((alt - 100) / 15).roundToInt().toFloat().coerceIn(46f, 82f)
    fun x(i: Int) = X0 + u * i + (if (h in 0 until i) u * (f - 1) else 0f); fun w(i: Int) = if (i == h) u * f else u; fun y(m: Int) = m / 60f * hora; val alto = 24 * hora
    fun diaEm(x: Float): Int { var i = 0; while (i < dias.size - 1 && x >= x(i + 1)) i++; return i }; fun snap(y: Float) = ((y / hora * 4).roundToInt() * 15).coerceIn(0, 1440); fun meia(y: Float) = (floor(y / hora * 2).toInt() * 30).coerceIn(0, 1410)
    fun naCol(i: Int, m: Int, dur: Int) = Rect(x(i) + 3, y(m) + 1.5f, x(i) + w(i) - 5, y(m) + 1.5f + max(23f, y(dur) - 3))
}
private class Barra(val i: Int, val n: Int, val e: Evento?, val conta: Pair<JsonObject, Boolean>?, val linha: Int, val comeca: Boolean, val acaba: Boolean)
private fun barras(m: Mesa, dias: List<String>): List<Barra> { val cru = ArrayList<Barra>(); val vistos = HashSet<String>(); val linhas = ArrayList<MutableList<Barra>>()
    dias.forEachIndexed { i, d -> for (e in m.dia(d)) if (e.noAlto && vistos.add(e.id)) { var n = 1; while (i + n < dias.size && dias[i + n] <= e.diaFim) n++; cru += Barra(i, n, e, null, 0, e.diaInicio >= d, e.diaFim <= dias.last()) }; for (k in m.contasDe(d)) cru += Barra(i, 1, null, k, 0, true, true) }
    return cru.map { x -> var r = 0; while (linhas.getOrNull(r)?.any { it.i < x.i + x.n && it.i + it.n > x.i } == true) r++; if (r == linhas.size) linhas.add(ArrayList()); Barra(x.i, x.n, x.e, x.conta, r, x.comeca, x.acaba).also { linhas[r].add(it) } } }

@Composable private fun Grade(s: AgendaNoPc, m: Mesa) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val semana = s.vista == Vista.SEMANA; val dias = s.dias(); val g = remember(dias, m.hoje, maxWidth, maxHeight, semana) { Medidas(dias, m.hoje, maxWidth.value, maxHeight.value, semana) }; val bs = remember(m, dias) { barras(m, dias) }; val altoBarras = max(14f, (bs.maxOfOrNull { it.linha + 1 } ?: 0) * 30f + 10); val topo = (if (semana) 66f else 0f) + altoBarras; val dens = s.dens
    val blocos = remember(m, dias, g) { dias.flatMapIndexed { i, d -> val l = m.dia(d).filter { !it.noAlto }; val cs = ladoALado(l); l.map { e -> val q = cs[e.id] ?: LadoALado(0, 1, 1); val w = (g.w(i) - 8) / q.de; val x = g.x(i) + 3 + q.coluna * w; val y = g.y(minDe(e.hora)) + 1.5f; BlocoPc(e, d, Rect(x, y, x + w * q.largura - (if (q.de > 1) 3 else 0), y + max(23f, g.y(e.fimMinutos - minDe(e.hora)) - 3)), i, q.de) } } }
    // abre às 7h; se a altura da hora muda (janela, vista), a hora do alto continua a mesma
    LaunchedEffect(g.hora) { val m0 = if (s.horaAntes == 0f) 420f else (s.rol.value / dens + 12) / s.horaAntes * 60; s.horaAntes = g.hora; s.rol.scrollTo(((m0 / 60 * g.hora - 12) * dens).roundToInt()) }
    LaunchedEffect(s.acesas) { blocos.find { it.e.id in s.acesas }?.let { b -> val alto = (g.larg.let { this@BoxWithConstraints.maxHeight.value } - topo) * dens; val a = b.r.top * dens; val z = b.r.bottom * dens; if (a < s.rol.value) s.rol.animateScrollTo((a - 20 * dens).toInt().coerceAtLeast(0)) else if (z > s.rol.value + alto) s.rol.animateScrollTo((z - alto + 20 * dens).toInt()) } }
    val dy = { s.rol.value / s.dens - topo }; val passa = Modifier.graphicsLayer { val k = s.entra.x; alpha = k.coerceIn(0f, 1f); translationX = (1 - k) * 22.dp.toPx() * s.sentido }
    Column(Modifier.fillMaxSize()) {
        if (semana) Box(passa.fillMaxWidth().height(66.dp)) { dias.forEachIndexed { i, d -> key(i) { DiaNoAlto(s, m, d, Modifier.offset(g.x(i).dp).width(g.w(i).dp)) } } }
        Box(passa.fillMaxWidth().height(altoBarras.dp)) { for (b in bs) { val u = b.i + b.n - 1; val x = g.x(b.i) + 3; val r = Rect(x, 4f + b.linha * 30, g.x(u) + g.w(u) - 5, 30f + b.linha * 30); val k = b.conta; if (k != null) key("k" + k.first.id) { ContaNaGrade(s, k, Modifier.offset(r.left.dp, r.top.dp).width(r.width.dp)) } else { val e = b.e!!; key(e.id) { PecaQueVoa(s, e.id + "|" + (if (e.diaT > 1) "" else dias[b.i]), r, { -(if (semana) 66f else 0f) }) { BarraDoDia(s, m, e, dias[b.i], b.comeca, b.acaba, Modifier.fillMaxSize()) } } } } }
        if (m.carregando && blocos.isEmpty()) Box(Modifier.padding(start = X0.dp)) { Esqueleto(6) }
        else Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().verticalScroll(s.rol)) { AreaDaGrade(s, m, g, blocos, dy, passa) }
    }
}
@Composable private fun DiaNoAlto(s: AgendaNoPc, m: Mesa, d: String, modifier: Modifier) { val hj = d == m.hoje; val on = d == s.d
    Column(modifier.toquePc(nomeDoDia(d) + if (hj) ", hoje" else "", canto = 20.dp, cor = Color.Transparent) { if (on) s.ver(Vista.DIA) else s.vai(d) }.semantics { selected = on }, Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) { S(SEMANA[dow(d)].take(3), Modifier.clearAndSetSemantics { }, linhas = 1, estilo = Letra.s.copy(lineHeight = 20.sp))
        Box(Modifier.size(40.dp).then(if (hj) Modifier.background(Cor.ac, CircleShape) else if (on) Modifier.border(1.75.dp, Cor.t2, CircleShape) else Modifier), Alignment.Center) { T("${diaDe(d)}", Modifier.clearAndSetSemantics { }, Letra.texto.copy(fontSize = 19.sp, lineHeight = 24.sp, fontWeight = if (hj) FontWeight.SemiBold else FontWeight.Medium).coluna(), if (hj) Cor.on else Cor.tx, 1) } } }
@Composable private fun ContaNaGrade(s: AgendaNoPc, k: Pair<JsonObject, Boolean>, modifier: Modifier) { val oculto = valoresOcultos(); val v = if (k.second) "paga" else if (oculto) "•••" else reais(k.first.num("amount") ?: 0.0).replace("R$", "").trim(); Box(modifier.height(26.dp).toquePc("${k.first.txt("name")}, $v", canto = 9.dp) { s.paraFinancas() }.padding(start = 13.dp), Alignment.CenterStart) { S("${k.first.txt("name")} $v", Modifier.clearAndSetSemantics { }, linhas = 1) } }
internal fun AgendaNoPc.paraFinancas() { if (c.existe("financas/inicio")) c.trocar("financas/inicio") else c.aviso("Finanças ainda está em construção.") }

/** A barra do que dura o dia todo, ou vários: ponta reta do lado em que continua. */
@Composable internal fun BarraDoDia(s: AgendaNoPc, m: Mesa, e: Evento, dia: String, comeca: Boolean, acaba: Boolean, modifier: Modifier = Modifier) { val cor = m.cor(e.agenda); val a = if (comeca) 9.dp else 3.dp; val b = if (acaba) 9.dp else 3.dp; val forma = RoundedCornerShape(a, b, b, a); val o = s.origens.getOrPut(e.id + "|" + if (e.diaT > 1) "" else dia) { Origem(9.dp) }; val on = s.sel?.first == e.id
    Box(modifier.origem(o).then(if (on) Modifier.border(2.dp, cor, forma) else Modifier).background(Cor.mistura(cor, Cor.bg, m.forca), forma).foca(s, e.id + "|" + dia).toquePc("${e.titulo}, ${quandoDe(e, m.hoje)}", canto = 9.dp, cor = cor.copy(alpha = .1f)) { s.abre(e, dia, o); s.foca() }.aoBotaoDireito { s.menuDoEvento(e, dia) }.padding(horizontal = 10.dp), Alignment.CenterStart) { T(e.titulo, Modifier.clearAndSetSemantics { }, LETRA_BLOCO, if (dia < m.hoje && e.diaFim < m.hoje) Cor.t2 else Cor.tx, 1) } }

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable private fun AreaDaGrade(s: AgendaNoPc, m: Mesa, g: Medidas, blocos: List<BlocoPc>, dy: () -> Float, passa: Modifier) {
    val ln = Cor.ln; val tx = Cor.tx; val semana = s.vista == Vista.SEMANA; var hover by remember { mutableStateOf<String?>(null) }; var vago by remember { mutableStateOf<Pair<Int, Int>?>(null) }; val bl = rememberUpdatedState(blocos); val gg = rememberUpdatedState(g); var cursor by remember { mutableStateOf(Seta.NORMAL) }
    val doc = s.lido?.takeIf { !it.lembrete && it.hora.isNotEmpty() }
    Box(passa.fillMaxWidth().height(g.alto.dp).pointerHoverIcon(seta(if (s.arr?.on == true && s.arr?.tipo == NaMao.Tipo.MOVE) Seta.PEGOU else cursor)).drawBehind { for (k in 0..23) drawRect(ln, Offset((X0 - 14) * density, g.y(k * 60) * density), Size(size.width - (X0 - 14) * density, density)) }
        .pointerInput(s) { var ultimo = 0L; var onde = Offset.Zero
            awaitPointerEventScope { while (true) { val ev = awaitPointerEvent(); val ch = ev.changes.firstOrNull() ?: continue; val q = gg.value; val p = ch.position / density; val a = s.arr
                val b = bl.value.lastOrNull { it.r.contains(p) }; val alca = if (b == null || !b.e.podeEditar) 0 else if (p.y < b.r.top + 8 && b.r.height > 26) -1 else if (p.y > b.r.bottom - 8) 1 else 0
                when (ev.type) {
                    PointerEventType.Exit -> { hover = null; vago = null }
                    PointerEventType.Press -> if (!ch.isConsumed && ev.buttons.isPrimaryPressed && (p.x >= X0 || b != null)) { vago = null; val i = q.diaEm(p.x); s.arr = NaMao(if (b == null) NaMao.Tipo.CRIA else if (alca < 0) NaMao.Tipo.TOPO else if (alca > 0) NaMao.Tipo.PE else NaMao.Tipo.MOVE, b, i, (floor(p.y / q.hora * 4).toInt() * 15).coerceIn(0, 1425), p, p.x - (b?.r?.left ?: 0f), p.y - (b?.r?.top ?: 0f)).also { it.dia0 = q.dias[i] } }
                        else if (!ch.isConsumed && ev.buttons.isSecondaryPressed) { ch.consume(); vago = null; if (b != null) s.menuDoEvento(b.e, b.dia) else if (p.x >= X0) s.menuDoVazio(q.dias[q.diaEm(p.x)], hm(q.meia(p.y))) }
                    PointerEventType.Move -> { if (a == null || !ch.pressed) { hover = b?.chave; cursor = if (alca != 0) Seta.ALTURA else if (b != null) Seta.MAO else Seta.NORMAL; vago = if (b == null && p.x >= X0 && !ch.isConsumed && s.provis == null) q.diaEm(p.x) to q.meia(p.y) else null; continue }
                        if (!a.on) { if ((p - a.p0).getDistance() < 5) continue; if (a.b != null && !a.b.e.podeEditar) { s.arr = null; s.c.aviso("Só quem organizou pode mudar"); continue }; a.on = true; cursor = if (a.tipo == NaMao.Tipo.MOVE) Seta.PEGOU else Seta.ALTURA }
                        ch.consume(); a.x = p.x; a.y = p.y; s.segue(a, q.diaEm(p.x), q.snap(p.y), q.snap(p.y - a.dy)); if (a.tipo == NaMao.Tipo.MOVE) s.borda(a, if (p.x > size.width / density - 14) 1 else if (p.x < 20) -1 else 0) }
                    PointerEventType.Release -> if (a != null) { s.arr = null; a.borda?.cancel()
                        if (!a.on) { if (a.b != null) { if (s.sel?.first != a.b.e.id || !s.lado) s.abre(a.b.e, a.b.dia) } else { val agora = ch.uptimeMillis; if (agora - ultimo < 320 && (p - onde).getDistance() < 8) { ultimo = 0; val i = q.diaEm(p.x); val h = q.meia(p.y); s.criaNaGrade(q.dias[i], h, min(h + 60, 1439)) } else { ultimo = agora; onde = p; if (s.sel != null || s.form != null) s.abre(null) } }; s.foca() }
                        else { ch.consume(); val dia = q.dias[a.i]; when (a.tipo) { NaMao.Tipo.CRIA -> s.criaNaGrade(q.dias[a.i0], a.ini, a.fim); NaMao.Tipo.MOVE -> s.solta(a.b!!.e, a.b.dia, dia, a.ini, a.fim, Rect(Offset(a.x - a.dx, a.y - a.dy), a.b.r.size)); NaMao.Tipo.TOPO -> s.solta(a.b!!.e, a.b.dia, a.b.dia, a.ini, null, null); NaMao.Tipo.PE -> s.solta(a.b!!.e, a.b.dia, a.b.dia, null, a.fim, null); else -> {} }; s.foca() } }
                } } } }) {
        for (k in 1..23) S("%02d".format(k), Modifier.offset(0.dp, (g.y(k * 60) - 10).dp).clearAndSetSemantics { }, linhas = 1, estilo = Letra.s.copy(lineHeight = 20.sp).coluna())
        vago?.let { (i, h) -> val r = g.naCol(i, h, 30); Box(Modifier.offset(r.left.dp, r.top.dp).size(r.width.dp, r.height.dp).background(Cor.mistura(Cor.bu, Cor.bg, .55f), RoundedCornerShape(12.dp)).padding(horizontal = 10.dp)) { S(hm(h), Modifier.padding(top = if (r.height < 28) 1.dp else 4.dp).clearAndSetSemantics { }, linhas = 1, estilo = Letra.s.copy(lineHeight = 20.sp).coluna()) } }
        for (b in blocos) key(b.chave) { val a = s.arr?.takeIf { it.on && it.b?.chave == b.chave }; val preso = if (a == null) null else when (a.tipo) { NaMao.Tipo.PE -> Rect(b.r.left, b.r.top, b.r.right, max(b.r.top + 20, a.y)); NaMao.Tipo.TOPO -> Rect(b.r.left, min(a.y, b.r.bottom - 20), b.r.right, b.r.bottom); else -> null }
            PecaQueVoa(s, b.chave, b.r, dy, Modifier.graphicsLayer { alpha = if (a?.tipo == NaMao.Tipo.MOVE) .35f else 1f }, preso) { BlocoNaGrade(s, m, b, hover == b.chave, a?.takeIf { it.tipo != NaMao.Tipo.MOVE }, semana) } }
        val hj = g.dias.indexOf(m.hoje); if (hj >= 0) Spacer(Modifier.zIndex(4f).offset((g.x(hj) - 1).dp, (g.y(minDe(m.agora)) - 1).dp).size((g.w(hj) + 2).dp, 2.dp).semantics { contentDescription = "Agora, ${m.agora}" }.drawBehind { drawRoundRect(tx, cornerRadius = CornerRadius(density)); drawCircle(tx, 5 * density, Offset(0f, density)) })
        g.dias.forEachIndexed { i, d -> for (l in m.lembretesDe(d)) if (l.txt("time").isNotEmpty() && l.txt("date") == d) key("l" + l.id + d) { LembreteNaGrade(s, m, l, Modifier.offset((g.x(i) + 6).dp, (g.y(minDe(l.txt("time"))) - 2).dp).widthIn(max = (g.w(i) - 14).dp)) } }
        if (semana && !m.carregando) g.dias.indexOfFirst { d -> d > m.hoje && m.dia(d).none { !it.noAlto } }.takeIf { it >= 0 && s.vista == Vista.SEMANA }?.let { i -> Bichinho(Humor.DORMINDO, 48.dp, Modifier.offset((g.x(i) + g.w(i) / 2 - 24).dp, (g.y(900) - 39).dp)) }
        // o que ele escreve na caixa, e o que acabou de desenhar com o mouse
        if (doc != null) g.dias.indexOf(doc.dia).takeIf { it >= 0 }?.let { i -> Fantasma(g.naCol(i, minDe(doc.hora), max(15, minDe(doc.fim) - minDe(doc.hora))), doc.titulo.ifEmpty { "Novo" }, m, Modifier) }
        s.provis?.let { (d, a, z) -> g.dias.indexOf(d).takeIf { it >= 0 }?.let { i -> Fantasma(g.naCol(i, a, z - a), "${hm(a)} às ${hm(z)}", m, Modifier.origem(s.doNovo)) } }
        s.arr?.takeIf { it.on }?.let { a -> if (a.tipo == NaMao.Tipo.CRIA) Fantasma(g.naCol(a.i0, a.ini, a.fim - a.ini), "${hm(a.ini)} às ${hm(a.fim)}", m, Modifier) else if (a.tipo == NaMao.Tipo.MOVE) { val b = a.b!!; val cor = m.cor(b.e.agenda); val r = g.naCol(a.i, a.ini, a.fim - a.ini)
            Box(Modifier.zIndex(5f).offset(r.left.dp, r.top.dp).size(r.width.dp, r.height.dp).background(cor.copy(alpha = .07f), RoundedCornerShape(12.dp)).border(2.dp, cor, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 3.dp)) { T(hm(a.ini), estilo = Letra.sForte.copy(lineHeight = 20.sp).coluna(), cor = cor, linhas = 1) }
            Box(Modifier.zIndex(30f).offset { IntOffset(((a.x - a.dx) * density).roundToInt(), ((a.y - a.dy) * density).roundToInt()) }.size(b.r.width.dp, b.r.height.dp).solta(RoundedCornerShape(12.dp), altura = 14.dp).border(2.dp, cor, RoundedCornerShape(12.dp))) { BlocoNaGrade(s, m, b, false, a, semana, voa = true) } } }
    }
}
internal fun AgendaNoPc.criaNaGrade(dia: String, ini: Int, fim: Int) { vai(dia, calmo = true, fica = false); provis = Triple(dia, ini, fim); val f = FormAgenda.novo(m, dia, hm(ini), hm(fim)); escopo.launch { withFrameNanos { }; withFrameNanos { }; novo(f, true, doNovo) } }
private fun AgendaNoPc.segue(a: NaMao, i: Int, m: Int, mTopo: Int) { val e = a.b?.e; when (a.tipo) { NaMao.Tipo.CRIA -> { a.ini = min(a.m0, m); a.fim = max(a.m0 + 15, m).coerceAtMost(1439) }; NaMao.Tipo.PE -> { a.ini = minDe(e!!.hora); a.fim = m.coerceIn(a.ini + 15, 1439) }; NaMao.Tipo.TOPO -> { a.fim = e!!.fimMinutos; a.ini = m.coerceIn(0, a.fim - 15) }; NaMao.Tipo.MOVE -> { val du = e!!.fimMinutos - minDe(e.hora); a.ini = mTopo.coerceIn(0, 1439 - du); a.fim = a.ini + du; a.i = i }; else -> {} } }
/** Na borda, a semana passa por baixo do que está na mão. */
private fun AgendaNoPc.borda(a: NaMao, l: Int) { if (l == a.lado) return; a.lado = l; a.borda?.cancel(); if (l != 0) a.borda = escopo.launch { while (arr === a) { delay(620); if (arr !== a) break; vai(somaDias(d, l * if (vista == Vista.DIA) 1 else 7), fica = true) } } }

@Composable private fun Fantasma(r: Rect, texto: String, m: Mesa, modifier: Modifier) { val c = m.cor(m.padraoPrincipal()); val f = RoundedCornerShape(12.dp); Box(Modifier.zIndex(6f).offset(r.left.dp, r.top.dp).size(r.width.dp, r.height.dp).then(modifier).background(Cor.mistura(c, Cor.bg, .16f), f).border(2.dp, c, f).clip(f).padding(horizontal = 10.dp, vertical = if (r.height < 34) 1.dp else 5.dp)) { T(texto, estilo = Letra.sForte.copy(lineHeight = 20.sp).coluna(), linhas = if (r.height > 48) 2 else 1) } }
@Composable private fun LembreteNaGrade(s: AgendaNoPc, m: Mesa, l: JsonObject, modifier: Modifier) { val feito = l["done"] != null; val o = rememberOrigem(13.dp); Row(modifier.zIndex(3f).height(26.dp).origem(o).background(Cor.bg, CircleShape).padding(start = 2.dp, end = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Box(Modifier.semantics { contentDescription = l.txt("title"); toggleableState = if (feito) androidx.compose.ui.state.ToggleableState.On else androidx.compose.ui.state.ToggleableState.Off }.toquePc(canto = 11.dp, papel = Role.Checkbox) { m.viva.marcar(l, !feito) }, Alignment.Center) { Marca(feito, tamanho = 20.dp) }; T(l.txt("title"), Modifier.toquePc(canto = 10.dp) { s.novo(FormAgenda.deLembrete(m, l), true, o) }, LETRA_BLOCO, if (feito) Cor.t2 else Cor.tx, 1) } }

@Composable private fun BlocoNaGrade(s: AgendaNoPc, m: Mesa, b: BlocoPc, passa: Boolean, a: NaMao?, semana: Boolean, voa: Boolean = false) {
    val e = b.e; val ido = b.dia < m.hoje || (b.dia == m.hoje && e.fimOu <= m.agora && e.diaFim <= e.dia); val pro = b.dia == m.hoje && remember(m, b.dia) { AgendaRegras.proximo(m.dia(b.dia).filter { !it.noAlto }, m.agora) }?.id == e.id; val meu = e.agenda == m.padraoPrincipal(); val cor = m.cor(e.agenda); val bg = Cor.bg; val tx = Cor.tx
    val fundo = if (pro) cor else if (ido) (if (meu) Cor.bu else Cor.mistura(cor, bg, m.forca * .55f)) else if (meu) Cor.tr else Cor.mistura(cor, bg, m.forca); val on = s.sel?.first == e.id && s.sel?.second == b.dia && !voa; val tinta = if (pro) bg else if (ido) Cor.t2 else tx; val h = b.r.height; val o = if (voa) null else s.origens.getOrPut(b.chave) { Origem(12.dp) }; val f = RoundedCornerShape(12.dp)
    val sel by animateFloatAsState(if (on) 1f else 0f, some(120), label = "sel"); val sob by animateFloatAsState(if (passa) 1f else 0f, some(Tempo.T1), label = "sob"); val acesa = e.id in s.acesas && !LocalCalmo.current; val luz by animateFloatAsState(if (acesa) 1f else 0f, tween(if (acesa) 0 else 450), label = "luz"); val apoio = if (h <= 44 || b.lado > 1 || semana) "" else "${e.hora} às ${e.fimOu}" + if (e.local.isNotEmpty()) ", ${e.local}" else ""
    Box(Modifier.fillMaxSize().then(if (o != null) Modifier.origem(o).foca(s, b.chave).semantics(mergeDescendants = true) { contentDescription = "${e.titulo}, ${nomeDoDia(b.dia)}, das ${e.hora} às ${e.fimOu}"; role = Role.Button; selected = on; onClick { s.abre(e, b.dia); true } } else Modifier).drawBehind {
        if (sel > 0f) { anel(bg, 1f, sel); anel(cor, 3f, sel) }; if (luz > 0f) anel(cor, 1.5f, luz, 3f); if (o != null && s.focado == b.chave && s.c.mesa?.porTecla == true) anel(tx, 4f, 1f); drawRoundRect(fundo, cornerRadius = CornerRadius(12.dp.toPx())); if (sob > 0f) drawRoundRect(tx, cornerRadius = CornerRadius(12.dp.toPx()), alpha = .045f * sob); if (sob > 0f && e.podeEditar) drawRoundRect(tinta, Offset(size.width / 2 - 11.dp.toPx(), size.height - 6.dp.toPx()), Size(22.dp.toPx(), 3.dp.toPx()), CornerRadius(2.dp.toPx()), alpha = .45f * sob) }.clip(f).padding(horizontal = 10.dp).layout { me, k -> val p = me.measure(k.copy(minHeight = 0, maxHeight = Constraints.Infinity)); val folga = 6.dp.roundToPx(); layout(p.width, k.maxHeight) { p.place(0, if (p.height + 2 * folga <= k.maxHeight) folga else ((k.maxHeight - p.height) / 2).coerceIn(min(folga, 1.dp.roundToPx()), folga)) } }) {
        Column(Modifier.clearAndSetSemantics { }) { val letra = if (ido && !pro) LETRA_BLOCO.copy(fontWeight = FontWeight.Normal) else LETRA_BLOCO
            if (pro && b.r.width > 170 && a == null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { T(e.titulo, Modifier.weight(1f), letra, tinta, 1); T(if (e.hora <= m.agora) "até ${e.fimOu}" else faltaPara(e.hora, m.agora), estilo = letra.copy(fontWeight = FontWeight.Normal), cor = tinta, linhas = 1) } else T(e.titulo, estilo = letra, cor = tinta, linhas = max(1, ((h - 2) / 20).toInt()))
            if (a != null) T("${hm(a.ini)} às ${hm(a.fim)}", estilo = Letra.s.copy(lineHeight = 19.sp).coluna(), cor = tinta, linhas = 1) else if (apoio.isNotEmpty()) T(apoio, estilo = Letra.s.copy(lineHeight = 19.sp).coluna(), cor = tinta, linhas = 1) }
    }
}
private fun DrawScope.anel(c: Color, fora: Float, alpha: Float, grosso: Float = 2f) { val o = fora * density; drawRoundRect(c, Offset(-o, -o), Size(size.width + 2 * o, size.height + 2 * o), CornerRadius((12 + fora) * density), alpha = alpha, style = Stroke(grosso * density)) }
internal fun Modifier.foca(s: AgendaNoPc, chave: String): Modifier = onFocusChanged { if (it.isFocused) s.focado = chave else if (s.focado == chave) s.focado = null }.focusable()
