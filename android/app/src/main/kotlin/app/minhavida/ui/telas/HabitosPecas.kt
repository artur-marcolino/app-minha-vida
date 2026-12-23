package app.minhavida.ui.telas

import android.content.Context
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import app.minhavida.dados.Mv
import kotlinx.serialization.json.JsonElement
import java.time.LocalDate
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import kotlinx.serialization.json.JsonObject

/* ---------- cores de hábito e de grupo (GCOL) ---------- */
/** A chave gravada é a do app web. "mint" lá se chamava verde; aqui aparece violeta. */
internal val CORES_ITEM = listOf("cyan" to "Ciano", "azure" to "Azul", "lav" to "Lavanda", "royal" to "Anil", "gold" to "Amarelo", "crimson" to "Vinho", "mint" to "Violeta")
internal fun corDe(chave: String): Color = when (chave) { "azure" -> Color(0xFF1FA8FF); "lav" -> Cor.lilas; "royal" -> Cor.azul; "gold" -> Cor.ambar; "crimson" -> Color(0xFFB3163F); "mint" -> Cor.azulClaro; else -> Cor.ciano }

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun SeletorCor(valor: String, aoMudar: (String) -> Unit) = Column {
    T("Cor", estilo = Letra.miudo, cor = Cor.apagado)
    FlowRow(Modifier.selectableGroup()) {
        for ((c, nome) in CORES_ITEM) Box(Modifier.size(48.dp).selectable(c == valor, role = Role.RadioButton) { aoMudar(c) }.semantics { contentDescription = nome }, Alignment.Center) {
            Box(Modifier.size(if (c == valor) 36.dp else 28.dp).background(Color.Black).padding(if (c == valor) 3.dp else 1.dp).background(if (c == valor) Color.White else corDe(c)).padding(if (c == valor) 3.dp else 0.dp).background(corDe(c)))
        }
    }
}

/* ---------- ícones ---------- */
internal object Catalogo {
    private var c: CatalogoHabitos? = null
    private val prontos = HashMap<String, List<Pair<String, Path>>>()
    fun de(ctx: Context): CatalogoHabitos = c ?: CatalogoHabitos(ctx.assets.open("kobo/habitos.json").use { it.readBytes().decodeToString() }).also { c = it }
    fun caminhos(ctx: Context, id: String): List<Pair<String, Path>> = prontos.getOrPut(id) {
        val i = de(ctx).icones.let { it[id] ?: it.getValue("estrela") }
        i.partes.map { p -> p.tipo to PathParser().parsePathString(p.d).toPath().apply { p.giro?.let { (g, x, y) -> transform(Matrix().apply { translate(x, y); rotateZ(g); translate(-x, -y) }) } } }
    }
}
@Composable internal fun catalogo(): CatalogoHabitos { val c = LocalContext.current; return remember { Catalogo.de(c) } }

/** Traço de 1,7 na grade de 24, com a cor do hábito no preenchimento. */
@Composable internal fun IconeHabito(id: String, tamanho: Dp = 22.dp, recheio: Color = Cor.azulClaro, traco: Color = Color.Black) {
    val c = LocalContext.current; val ps = remember(id) { Catalogo.caminhos(c, id) }
    androidx.compose.foundation.Canvas(Modifier.size(tamanho)) {
        scale(size.width / 24f, size.height / 24f, Offset.Zero) {
            for ((k, p) in ps) {
                if (k == "s") { drawPath(p, traco); continue }
                if (k == "d") drawPath(p, recheio) else if (k == "w") drawPath(p, Color.White)
                drawPath(p, traco, style = Stroke(if (k == "t") 1.1f else 1.7f, cap = StrokeCap.Square, join = StrokeJoin.Miter))
            }
        }
    }
}

/* ---------- gravar ---------- */
private fun diaDoAviso(d: LocalDate, hoje: LocalDate) = when (diasAte(d, hoje)) { 0 -> "hoje"; -1 -> "ontem"; else -> "${SEMANA[d.dow].take(3)}, ${curta(d)}" }

/** Registra o dia a partir do que está guardado agora. calado = passo de mais e menos, que já se desfaz no outro botão. */
internal fun marcarHabito(mv: Mv, id: String, d: LocalDate, calado: Boolean = false, valor: (Habito) -> Double) {
    val hoje = mv.hoje.value; var antes: JsonElement? = null; var posto: JsonElement? = null; var texto: String? = null; var festa: String? = null
    mv.mudarItens("habits") { l ->
        val a = habitos(l, hoje); val h = a.find { it.id == id }
        if (h == null || !h.podeMarcar(d)) return@mudarItens l
        val v = valor(h).coerceIn(0.0, 9999.0)
        val n = registrar(h.o, d, v, hoje)
        antes = h.o["log"].obj()?.get(d.iso); posto = n["log"].obj()?.get(d.iso)
        if (igual(antes, posto)) return@mudarItens l
        val u = if (h.unidade.isEmpty()) "" else " ${h.unidade}"; val quando = diaDoAviso(d, hoje)
        texto = if (h.meta > 0) (if (v > 0) "${h.nome}: ${quantia(v)}/${quantia(h.meta)}$u ($quando)" else "${h.nome} limpo ($quando)") else if (v > 0) "${h.nome} marcado ($quando)" else "${h.nome} desmarcado ($quando)"
        val novos = l.map { if (it.id == id) n else it }
        if (d == hoje) festa = marco(a, habitos(novos, hoje), id, hoje)
        novos
    }
    val t = festa ?: texto?.takeIf { !calado } ?: return
    mv.avisar(t, "Desfazer") {
        var mudou = false
        mv.mudarItens("habits") { l -> l.map { if (it.id == id) desfazerRegistro(it, d, posto, antes) ?: it.also { mudou = true } else it } }
        if (mudou) mv.avisar("O registro mudou. Confira o dia antes de ajustar.")
    }
}
internal fun alternar(d: LocalDate): (Habito) -> Double = { if (it.feito(d)) 0.0 else if (it.meta > 0) it.meta else 1.0 }

/* ---------- linha de um hábito num dia ---------- */
@Composable internal fun LinhaHabito(h: Habito, d: LocalDate, ultima: Boolean, abrir: () -> Unit, digitar: () -> Unit) {
    val mv = LocalMv.current; val feito = h.feito(d); val v = h.bruto(d); val pode = h.podeMarcar(d)
    val vibra = androidx.compose.ui.platform.LocalHapticFeedback.current
    fun virar() { if (!feito) vibra.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.ToggleOn); marcarHabito(mv, h.id, d, valor = alternar(d)) }
    Row(Modifier.fillMaxWidth().then(if (ultima) Modifier else Modifier.pontosEmbaixo()).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        if (h.meta == 0.0) Marca(feito, (if (feito) "Desmarcar " else "Marcar ") + h.nome, { virar() }, Modifier.offset((-8).dp))
        Row(Modifier.weight(1f).then(if (h.meta == 0.0) Modifier.offset((-8).dp) else Modifier).clickable(role = Role.Button, onClickLabel = "Abrir hábito", onClick = abrir).heightIn(min = 52.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            IconeHabito(catalogo().de(h.o), recheio = corDe(h.o.txt("color")))
            Column(Modifier.weight(1f).padding(vertical = 5.dp)) {
                T(h.nome, cor = if (feito) Cor.apagado else Cor.texto, linhas = 2, riscado = feito)
                val sub = if (h.freq == 'w') "${h.naSemana(d)}/${h.vezes} na semana" else if (h.meta > 0) h.unidade else ""
                if (h.sequencia > 0 || sub.isNotEmpty()) Row(Modifier.semantics(true) { if (h.sequencia > 0) contentDescription = h.emTexto(h.sequencia) }, Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                    if (h.sequencia > 0) { Pixel(Icone.fire, 12.dp, Cor.azul); T("${h.sequencia}", Modifier.padding(end = 4.dp), Letra.rotulo, Cor.azul) }
                    if (sub.isNotEmpty()) T(sub, estilo = Letra.miudo, cor = Cor.apagado, linhas = 1)
                }
            }
        }
        if (h.meta > 0) {
            val passo = !h.ehTempo
            if (passo) Botao("−", { marcarHabito(mv, h.id, d, true) { maxOf(0.0, it.bruto(d) - 1) } }, ligado = pode && v > 0, altura = 36.dp, descricao = "${h.nome}: menos 1")
            Box(Modifier.heightIn(min = 48.dp).clickable(pode, role = Role.Button, onClick = digitar).semantics { contentDescription = "${h.nome}: ${quantia(v)} de ${quantia(h.meta)} ${h.unidade}. Digitar quantidade" }.padding(horizontal = 3.dp), Alignment.Center) {
                T("${quantia(v)}/${quantia(h.meta)}", Modifier.background(if (feito) Cor.azul else Cor.campo).relevo(true).padding(horizontal = 8.dp, vertical = 8.dp), Letra.miudo, if (feito) Color.White else Cor.texto, 1)
            }
            if (passo) Botao("+", { if (!feito && v + 1 >= h.meta) vibra.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.ToggleOn); marcarHabito(mv, h.id, d, true) { it.bruto(d) + 1 } }, ligado = pode && v < 9999, altura = 36.dp, descricao = "${h.nome}: mais 1")
            else Marca(feito, (if (feito) "Desmarcar " else "Completar a meta de ") + h.nome, { virar() })
        }
    }
}

/** O quadradinho de um dia: cheio, parcial (enche de baixo para cima), em aberto, ou um traço se não estava previsto. */
@Composable internal fun QuadroDia(h: Habito, d: LocalDate, lado: Dp = 22.dp, numero: String? = null) {
    val p = h.parte(d).toFloat(); val fora = p == 0f && (!h.previsto(d) || d < h.inicio || d > h.hoje)
    Box(Modifier.size(lado).then(if (fora && numero == null) Modifier else if (fora) Modifier else Modifier.background(Cor.campo).drawBehind { if (p > 0) drawRect(if (p >= 1) Cor.azul else Cor.azulClaro, Offset(0f, size.height * (1 - p)), Size(size.width, size.height * p)) }.relevo(true)), Alignment.Center) {
        if (numero != null) T(numero, estilo = Letra.rotulo, cor = if (p >= 1) Color.White else if (fora) Cor.apagado else Cor.texto)
        else if (fora) Box(Modifier.size(8.dp, 2.dp).background(Cor.apagado))
    }
}
internal fun estadoDoDia(h: Habito, d: LocalDate): String = when { h.feito(d) -> "feito"; h.parte(d) > 0 -> "${quantia(h.bruto(d))} de ${quantia(h.meta)} ${h.unidade}"; d < h.inicio -> "antes do início"; !h.previsto(d) -> "dia livre"; else -> "sem registro" }

/* ---------- gráficos ---------- */
internal fun porCento(v: Double) = "${Math.floor(v * 100 + .5).toInt()}%"

/** Força ao longo dos dias. Tocar ou arrastar mostra o valor de um dia. */
@Composable internal fun GraficoForca(pts: List<Pair<LocalDate, Double>>, descricao: String) {
    if (pts.size < 2) { T("O gráfico aparece a partir do segundo dia.", estilo = Letra.miudo, cor = Cor.apagado); return }
    var em by remember(pts.size) { mutableStateOf<Int?>(null) }
    fun achar(x: Float, w: Int) { em = (x / w * (pts.size - 1)).toInt().coerceIn(0, pts.size - 1) }
    val (d, v) = pts[em ?: pts.lastIndex]
    Column {
        T("${porCento(v)} · ${if (em == null || em == pts.lastIndex) "hoje" else curta(d)}", estilo = Letra.rotulo, cor = Cor.azul)
        Row(Modifier.height(112.dp).padding(top = 6.dp)) {
            androidx.compose.foundation.Canvas(Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = "$descricao: ${porCento(pts.first().second)} em ${curta(pts.first().first)}, ${porCento(pts.last().second)} hoje" }
                .pointerInput(pts.size) { detectTapGestures { achar(it.x, size.width) } }.pointerInput(pts.size) { detectHorizontalDragGestures { c, _ -> achar(c.position.x, size.width) } }) {
                val g = 1.dp.toPx()
                fun y(v: Double) = (size.height - 2 * g) * (1 - v.toFloat()) + g
                fun x(i: Int) = size.width * i / (pts.size - 1)
                for (q in listOf(0.0, .5, 1.0)) drawLine(if (q == 0.0) Color.Black else Cor.lilas, Offset(0f, y(q)), Offset(size.width, y(q)), g, pathEffect = if (q == 0.0) null else PathEffect.dashPathEffect(floatArrayOf(g * 2, g * 3)))
                val linha = Path().apply { pts.forEachIndexed { i, (_, v) -> if (i == 0) moveTo(x(0), y(v)) else lineTo(x(i), y(v)) } }
                drawPath(Path().apply { addPath(linha); lineTo(size.width, y(0.0)); lineTo(0f, y(0.0)); close() }, Cor.lilas.copy(alpha = .45f))
                drawPath(linha, Cor.azul, style = Stroke(2.dp.toPx(), join = StrokeJoin.Miter))
                em?.let { i -> drawLine(Color.Black, Offset(x(i), 0f), Offset(x(i), size.height), g); val r = 3.dp.toPx(); drawRect(Cor.azul, Offset(x(i) - r, y(pts[i].second) - r), Size(r * 2, r * 2)) }
            }
            Column(Modifier.fillMaxHeight().padding(start = 6.dp), Arrangement.SpaceBetween) { for (q in listOf("100%", "50%", "0%")) T(q, estilo = Letra.miudo.copy(lineHeight = Letra.miudo.fontSize), cor = Cor.apagado) }
        }
        Row(Modifier.fillMaxWidth().padding(end = 36.dp), Arrangement.SpaceBetween) { T(curta(pts.first().first), estilo = Letra.miudo, cor = Cor.apagado); T("hoje", estilo = Letra.miudo, cor = Cor.apagado) }
    }
}
@Composable internal fun BarrasSemana(v: List<Double?>, hoje: LocalDate) {
    if (v.all { it == null }) { T("Aparece depois dos primeiros dias com hábitos diários ou de dias fixos.", estilo = Letra.miudo, cor = Cor.apagado); return }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
        v.forEachIndexed { i, x ->
            Column(Modifier.weight(1f).semantics(true) { contentDescription = "${SEMANA[i]}: ${x?.let(::porCento) ?: "sem dados"}" }, horizontalAlignment = Alignment.CenterHorizontally) {
                T(x?.let(::porCento) ?: "–", estilo = Letra.miudo.copy(fontSize = Letra.miudo.fontSize * .92f), cor = Cor.apagado, linhas = 1)
                Box(Modifier.height(64.dp).fillMaxWidth(.7f), Alignment.BottomCenter) { Box(Modifier.fillMaxWidth().fillMaxHeight((x ?: 0.0).toFloat().coerceAtLeast(.03f)).background(if (i == hoje.dow) Cor.azul else Cor.azulClaro)) }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.Black))
                T(SEMANA[i].take(3), estilo = Letra.miudo, cor = if (i == hoje.dow) Cor.azul else Cor.apagado, linhas = 1)
            }
        }
    }
}

private val NIVEIS = listOf(Cor.campo, Cor.lilasClaro, Cor.lilas, Cor.azulClaro, Cor.azul)
/** Mapa de calor do último ano. Começa mostrando hoje; tocar num dia diz quanto foi feito. */
@Composable internal fun MapaAno(l: List<CelulaMapa>) {
    var tocado by remember { mutableStateOf<LocalDate?>(null) }
    val passo = 14.dp; val lado = 12.dp; val topo = 18.dp; val cols = (l.size + 6) / 7; val medir = rememberTextMeasurer()
    val rol = rememberScrollState(Int.MAX_VALUE); val dias = l.count { it.feitos > 0 }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row {
            Column(Modifier.padding(top = topo, end = 6.dp)) { for (i in 0..6) Box(Modifier.height(passo), Alignment.CenterStart) { if (i % 2 == 1) T(SEMANA[i].take(1).uppercase(), estilo = Letra.miudo.copy(lineHeight = Letra.miudo.fontSize), cor = Cor.apagado) } }
            Box(Modifier.weight(1f).horizontalScroll(rol)) {
                androidx.compose.foundation.Canvas(Modifier.size(passo * cols, topo + passo * 7).semantics { contentDescription = "Mapa do último ano: $dias ${plural(dias, "dia")} com hábitos feitos" }
                    .pointerInput(l) { detectTapGestures { o -> val y = ((o.y - topo.toPx()) / passo.toPx()).toInt(); if (o.y >= topo.toPx() && y < 7) tocado = l.getOrNull((o.x / passo.toPx()).toInt() * 7 + y)?.dia } }) {
                    val p = passo.toPx(); val a = lado.toPx(); val t = topo.toPx(); var mes = -1
                    l.forEachIndexed { i, c ->
                        val x = i / 7 * p; val y = t + i % 7 * p
                        if (c.nivel >= 0) { drawRect(NIVEIS[c.nivel], Offset(x, y), Size(a, a)); if (c.nivel < 2) drawRect(Cor.lilas, Offset(x, y), Size(a, a), style = Stroke(1.dp.toPx())) } else drawRect(Cor.lilasClaro, Offset(x + a * .35f, y + a * .35f), Size(a * .3f, a * .3f))
                        if (c.dia == tocado || (tocado == null && i == l.lastIndex)) drawRect(Color.Black, Offset(x, y), Size(a, a), style = Stroke(2.dp.toPx()))
                        if (i % 7 == 0 && c.dia.monthValue != mes) { if (mes != -1 && i / 7 < cols - 2) drawText(medir, MESES[c.dia.monthValue - 1].take(3), Offset(x, 0f), Letra.miudo.copy(color = Cor.apagado, lineHeight = Letra.miudo.fontSize)); mes = c.dia.monthValue }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val c = l.find { it.dia == tocado }
            T(if (c == null) "" else "${relativa(c.dia, l.last().dia)}: " + (if (c.nivel < 0) "antes dos seus hábitos" else if (c.previstos == 0) "nenhum previsto" else "${c.feitos} de ${c.previstos}"), Modifier.weight(1f), Letra.miudo, linhas = 1)
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) { T("Menos", estilo = Letra.miudo, cor = Cor.apagado); for (n in NIVEIS) Box(Modifier.size(10.dp).background(n).border(1.dp, Cor.lilas)); T("Mais", estilo = Letra.miudo, cor = Cor.apagado) }
        }
    }
}
