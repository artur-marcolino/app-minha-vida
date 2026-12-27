package app.minhavida.novo.agenda

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import app.minhavida.dados.Conversas
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.novo.chat.ditadoNaCaixa
import app.minhavida.novo.pc.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlin.math.*

/* Agenda no computador: o alto, a coluna do lado, a da esquerda (telas muito largas), o mês, os menus e o teclado. */

@Composable internal fun GrupoDoLado(nome: String, acima: Int = 30) = S(nome, Modifier.padding(top = acima.dp, bottom = 6.dp).semantics { heading() }, linhas = 1, estilo = Letra.sForte)

@Composable internal fun Alto(s: AgendaNoPc, m: Mesa) { val mes = rememberMenuzinho(); val mais = rememberOrigem(); val mm = MESES[mesDe(s.d)]; val noMes = s.vista == Vista.MES; val c = s.c; val e = rememberCoroutineScope()
    // o título cede antes dos botões: primeiro o dia curto, depois as três vistas viram um botão só
    val cabe = s.larg / androidx.compose.ui.platform.LocalDensity.current.fontScale; val curto = cabe < 940; val aperto = cabe < 720; val vistas = rememberOrigem()
    CompositionLocalProvider(LocalTinta provides Cor.t2) { Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(end = if (s.lado) 0.dp else 96.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
        val inteiro = if (noMes) mm.replaceFirstChar { it.uppercase() } else nomeDoDia(s.d); val medidor = androidx.compose.ui.text.rememberTextMeasurer(4)
        BoxWithConstraints(Modifier.weight(1f, false)) { val opcoes = if (noMes) listOf(inteiro, inteiro.take(3)) else listOf(inteiro, inteiro.take(3) + ", ${diaDe(s.d)}", "${diaDe(s.d)}")
            T(opcoes.firstOrNull { medidor.measure(it, LETRA_H1, maxLines = 1).size.width <= constraints.maxWidth } ?: opcoes.last(), Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite; contentDescription = inteiro }, LETRA_H1, Cor.tx, 1) }
        Row(Modifier.padding(start = if (aperto) 4.dp else 14.dp, top = 10.dp).prende(mes).dica("Escolher mês e ano").toquePc("Escolher mês e ano, " + nomeDoMes(s.d, m.hoje)) { mes.abre() }.height(44.dp).padding(horizontal = 12.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { val ano = s.d.take(4); val outro = ano != m.hoje.take(4); T(if (noMes) ano else if (curto) mm.take(3) + (if (outro) " $ano" else "") else mm + (if (outro) " de $ano" else ""), linhas = 1); Ic(Icone.caretDown, 16.dp) }
        }
        if (aperto) Row(Modifier.origem(vistas).toquePc("Vista: ${s.vista.nome}") { s.menu(Vista.entries.map { v -> ItemDeMenu(null, v.nome, v.tecla) { s.ver(v); s.foca() } }, vistas) }.height(44.dp).padding(horizontal = 12.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { T(s.vista.nome, estilo = Letra.forte, cor = Cor.tx, linhas = 1); Ic(Icone.caretDown, 16.dp) }
        else for (v in Vista.entries) { val on = v == s.vista; Box(Modifier.dica(v.nome, v.tecla).toquePc { s.ver(v); s.foca() }.semantics { selected = on }.height(44.dp).padding(horizontal = 12.dp), Alignment.Center) { T(v.nome, estilo = if (on) Letra.forte else Letra.texto, cor = if (on) Cor.tx else Cor.t2, linhas = 1) } }
        if (!aperto) Spacer(Modifier.width(10.dp)); BotaoPc(Icone.caretLeft, "Anterior", tecla = "←", tamanho = 20.dp) { s.passo(-1) }; Box(Modifier.dica("Voltar para hoje", "H").toquePc { s.vai(m.hoje) }.height(44.dp).padding(horizontal = 12.dp), Alignment.Center) { T("Hoje", linhas = 1) }; BotaoPc(Icone.caretRight, "Próximo", tecla = "→", tamanho = 20.dp) { s.passo(1) }
        BotaoPc(Icone.dotsThree, "Mais opções", Modifier.origem(mais)) { s.menu(listOf(ItemDeMenu(Icone.calendarPlus, "Novo compromisso", "N") { s.novo(FormAgenda.novo(m, s.d)) }, ItemDeMenu(Icone.checkCircle, "Novo lembrete", "L") { s.novo(FormAgenda.novo(m, s.d, lembrete = true)) }, RISCO, ItemDeMenu(Icone.rows, "Próximas duas semanas") { c.abrirDuasSemanas { x -> s.vai(x.dia); s.abre(x, x.dia) } }, ItemDeMenu(Icone.calendarDots, "Ir para uma data", "G") { c.irParaData(s.d) { s.vai(it) } }, ItemDeMenu(Icone.palette, "Agendas") { c.abrirAgendas() },
            ItemDeMenu(Icone.arrowsClockwise, "Atualizar o Google Agenda") { e.launch { c.aviso(if (m.viva.atualizarAgora()) "Google Agenda atualizado" else "Não deu para atualizar. Mostrando o que já tinha") } }, RISCO, ItemDeMenu(Icone.keyboard, "Atalhos", "?") { c.atalhosDaAgenda() }), mais) }
    } }
    mes.Caixinha("Mês", largura = 320.dp, margem = 12.dp) { MesPequeno(s.d, m.hoje) { mes.fecha(); s.vai(it) }; Row(Modifier.fillMaxWidth().toquePc(canto = 16.dp) { mes.fecha(); c.irParaData(s.d) { s.vai(it) } }.height(44.dp).padding(horizontal = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Ic(Icone.calendarDots, 20.dp, Cor.t2); T("Outro mês ou ano") } }
}
/** O respiro entre grupos de um menu. */
private val RISCO = ItemDeMenu(null, "", separa = true) { }
/** Menu da casca do computador; sem ela, a folha de opções comum. */
internal fun AgendaNoPc.menu(itens: List<ItemDeMenu>, de: Origem? = null) { val z = c.mesa; if (z == null) { c.opcoes("Opções", itens.filter { !it.separa }.map { i -> Opcao(i.icone ?: Icone.dotsThree, i.texto, perigo = i.perigo) { i.acao() } }, de); return }; val r = de?.agora(); if (r != null) z.abreMenu(itens, r) else z.abreMenu(itens) }

/* ---------- colunas ---------- */
@Composable internal fun ColunaDaEsquerda(s: AgendaNoPc, m: Mesa) { MesPequeno(s.d, m.hoje) { s.vai(it) }; GrupoDoLado("Agendas", 20); ListaDeAgendas(m, true); GrupoDoLado("Próximas duas semanas"); DuasSemanas(m) { e -> s.vai(e.dia); s.abre(e, e.dia) }; Spacer(Modifier.height(24.dp)) }

@Composable internal fun ColunaDoLado(s: AgendaNoPc, m: Mesa, modifier: Modifier) {
    val f = s.form; val e = s.aberto(); LaunchedEffect(e == null, s.sel) { if (s.sel != null && e == null && s.form == null) s.sel = null }; val rola = rememberScrollState(); val chave: Any = f ?: s.sel ?: "nada"; LaunchedEffect(chave) { rola.scrollTo(0) }
    val toques = remember(s, m) { ToquesDoDia({ x, _ -> s.abre(x, x.dia) }, { l -> s.novo(FormAgenda.deLembrete(m, l), true) }, m.viva::marcar, { h -> s.novo(FormAgenda.novo(m, s.d, h), true) }, { s.paraFinancas() }) }
    Column(modifier.fillMaxWidth().then(if (f == null) Modifier.teclas(s) else Modifier).verticalScroll(rola).padding(start = 28.dp, end = 24.dp, top = 44.dp, bottom = 16.dp)) {
        key(chave) { val a = remember { Animatable(if (s.seco() || chave == "nada") 1f else 0f) }; LaunchedEffect(Unit) { a.animateTo(1f, some(180)) }
            Column(Modifier.fillMaxWidth().graphicsLayer { alpha = a.value; translationX = (1 - a.value) * 10.dp.toPx() }) {
                if (f != null) { val sair = { s.form = null; s.foca() }; Formulario(m, f) { f.salvo = true; sair() }; Box(Modifier.fillMaxWidth().padding(top = 6.dp).toquePc { sair(); s.c.guardaSolto(m.viva, f) }.height(44.dp), Alignment.Center) { T("Voltar sem salvar", cor = Cor.t2) } }
                else { val topo = e == null && s.vista == Vista.DIA
                    if (e != null) Box(Modifier.fillMaxWidth()) { Detalhe(m, e, Modifier.padding(end = 36.dp), Modifier, { s.edita(e, e.dia) }) { s.abre(null); s.foca() }; BotaoPc(Icone.x, "Fechar", Modifier.align(Alignment.TopEnd).offset(12.dp, (-8).dp), "Esc", 20.dp, cor = Cor.t2) { s.abre(null); s.foca() } }
                    else if (!topo) { if (s.vista == Vista.MES || s.ultra) { T(nomeDoDia(s.d), Modifier.padding(bottom = 8.dp), Letra.t1); DiaEmLista(m, s.d, toques, soHoras = true, luz = s.acesas) } else { T("Próximas duas semanas", estilo = Letra.t1); DuasSemanas(m) { x -> s.vai(x.dia); s.abre(x, x.dia) } } }
                    SemHora(s, m, toques, if (topo) 0 else 30) }
            } }
    }
}
@Composable private fun SemHora(s: AgendaNoPc, m: Mesa, q: ToquesDoDia, acima: Int) { val d = s.d; GrupoDoLado("Sem hora" + if (d == m.hoje) "" else ", ${curtaDe(d, m.hoje)}", acima); val l = m.lembretesDe(d).filter { it.txt("time").isEmpty() || it.txt("date") < d }; val ks = m.contasDe(d); val o = rememberOrigem()
    ColunaViva(l.map { LinhaLembrete(it) } + ks.map { LinhaConta(it.first, it.second) }, { it.chave }) { x -> if (x is LinhaLembrete) LinhaDoLembrete(m, x.l, d, q, "l:" + x.l.id in s.acesas) else if (x is LinhaConta) LinhaDaConta(x, q) }
    Row(Modifier.fillMaxWidth().origem(o).toquePc(canto = 16.dp, fora = 12.dp) { s.novo(FormAgenda.novo(m, d, lembrete = true), true, o) }.height(44.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.width(42.dp)) { Ic(Icone.plus, 20.dp, Cor.t2) }; T("Novo lembrete", cor = Cor.t2) } }

/** A caixa: a mesma do celular, com o dia de trás acompanhando o que ele escreve. */
@Composable internal fun caixaDoPc(t: TelaViva, s: AgendaNoPc, m: Mesa): Caixa {
    val c = t.casca; val agora = rememberUpdatedState(m); val conversas = Conversas.de(LocalContext.current); val rascunho = remember { conversas.aberta("agenda-ditado") }; val texto by remember(t) { derivedStateOf { t.escrito.text.toString() } }; var base by remember { mutableStateOf("") }; var ras by remember { mutableStateOf(Correcoes()) }; val lido = remember(texto, ras, base, m) { if (texto.isBlank()) null else entender(texto, base.ifEmpty { s.d }, m, ras) }
    LaunchedEffect(lido) { if (lido != null) { if (base.isEmpty()) base = s.d; if (lido.dia != s.d) s.vai(lido.dia, calmo = true, fica = true) } else if (base.isNotEmpty()) { base = ""; ras = Correcoes() }; s.lido = lido }
    fun marca(e: Entendido) { base = ""; ras = Correcoes(); s.lido = null; val f = if (e.lembrete) m.viva.lembrar(e.titulo.ifEmpty { "Lembrete" }, e.dia, e.hora) else m.viva.criar(e.agenda, e.campos()); s.acende(e.dia, f.novos); c.aviso(if (e.lembrete) "Lembrete guardado" else "Marcado ${emQue(e.dia)}", desfazer = f.volta) }
    val dit = ditadoNaCaixa(t, conversas, rascunho) { x -> marca(entender(x, s.d, agora.value, Correcoes())) }
    return Caixa("Marcar ${emQue(s.d)}", { x -> marca(entender(x, base.ifEmpty { s.d }, agora.value, ras)); true }, "Marcar", { x -> val e = lido ?: remember(x) { entender(x, s.d, agora.value, ras) }; Previa(m, e, ras) { ras = it } }, linha = linhaDoGoogle(m), mic = dit.mic, modo = dit.modo)
}

/* ---------- mês ---------- */
private class NoMes(val chave: String, val r: Rect, val dia: String, val e: Evento? = null, val lembrete: JsonObject? = null, val conta: JsonObject? = null, val mais: Int = 0, val barra: Boolean = false, val comeca: Boolean = true, val acaba: Boolean = true)
private fun itensDoMes(m: Mesa, g: List<String>, w: Float, h: Float): List<NoMes> { val cabe = floor((h - 44) / 26).toInt().coerceAtLeast(1); val out = ArrayList<NoMes>()
    g.chunked(7).forEachIndexed { r, sem -> val fx = ArrayList<IntArray>(); val evs = ArrayList<Evento>(); val vistos = HashSet<String>()
        sem.forEachIndexed { i, d -> for (e in m.dia(d)) if (e.noAlto && vistos.add(e.id)) { var n = 1; while (i + n < 7 && sem[i + n] <= e.diaFim) n++; var k = 0; while (fx.any { it[2] == k && it[0] < i + n && it[0] + it[1] > i }) k++; fx += intArrayOf(i, n, k); evs += e } }
        fx.forEachIndexed { j, q -> val e = evs[j]; if (q[2] < cabe) out += NoMes(e.id + "|" + (if (e.diaT > 1) "" else sem[q[0]]) + if (e.diaT > 1 && r > 0 && e.diaInicio < sem[0]) "#$r" else "", Rect(q[0] * w + 3, r * h + 43 + q[2] * 28, (q[0] + q[1]) * w - 4, r * h + 69 + q[2] * 28), sem[q[0]], e, barra = true, comeca = e.diaInicio >= sem[0], acaba = e.diaFim <= sem[6]) }
        sem.forEachIndexed { i, d -> val nf = fx.filter { it[0] <= i && it[0] + it[1] > i }.maxOfOrNull { it[2] + 1 } ?: 0; val y0 = r * h + 42 + nf * 28; fun lugar(k: Int) = Rect(i * w, y0 + k * 26, (i + 1) * w - 4, y0 + k * 26 + 26)
            val l = m.dia(d).filter { !it.noAlto }.map<Evento, (Rect) -> NoMes> { e -> { r -> NoMes(e.id + "|" + d, r, d, e) } } + m.lembretes.filter { it["done"] == null && it.txt("date") == d }.map<JsonObject, (Rect) -> NoMes> { x -> { r -> NoMes("l" + x.id, r, d, lembrete = x) } } + m.contasDe(d).map<Pair<JsonObject, Boolean>, (Rect) -> NoMes> { x -> { r -> NoMes("c" + x.first.id + d, r, d, conta = x.first) } }
            val livre = max(0, cabe - nf); val ve = if (l.size > livre) l.take(max(0, livre - 1)) else l; ve.forEachIndexed { k, f -> out += f(lugar(k)) }; if (ve.size < l.size) out += NoMes("mais$d", lugar(ve.size), d, mais = l.size - ve.size) } }
    return out }

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable internal fun MesNoPc(s: AgendaNoPc, m: Mesa) = Column(Modifier.fillMaxSize()) {
    val passa = Modifier.graphicsLayer { val k = s.entra.x; alpha = k.coerceIn(0f, 1f); translationX = (1 - k) * 22.dp.toPx() * s.sentido }
    Row(Modifier.fillMaxWidth().clearAndSetSemantics { }) { for (x in SEMANA) S(x.take(3), Modifier.weight(1f).height(26.dp).padding(start = 13.dp), linhas = 1) }
    BoxWithConstraints(passa.weight(1f).fillMaxWidth().padding(bottom = 24.dp)) { val g = remember(s.d.take(7)) { gradeDe(s.d) }; val w = maxWidth.value / 7; val h = maxHeight.value / (g.size / 7); val itens = remember(m, g, w, h) { itensDoMes(m, g, w, h) }; val il = rememberUpdatedState(itens); val gl = rememberUpdatedState(g); val wh = rememberUpdatedState(w to h); val ln = Cor.ln; val bu = Cor.bu; val ho = Cor.passa; val ac = Cor.ac; var sobre by remember { mutableStateOf<String?>(null) }; val a = s.arr?.takeIf { it.on && it.tipo == NaMao.Tipo.MES }; val faixa = if (a == null) null else if (a.b != null) a.dia to a.dia else minOf(a.dia0, a.dia) to maxOf(a.dia0, a.dia)
        Box(Modifier.fillMaxSize().clipToBounds().pointerHoverIcon(seta(if (a?.b != null) Seta.PEGOU else if (sobre != null) Seta.MAO else Seta.NORMAL)).drawBehind { val W = w * density; val H = h * density; g.forEachIndexed { i, d -> val o = Offset(i % 7 * W, i / 7 * H); if (faixa != null && d in faixa.first..faixa.second) drawRect(bu, o, Size(W, H)) else if (d == s.d) drawPath(androidx.compose.ui.graphics.Path().apply { val c = CornerRadius(16 * density); addRoundRect(RoundRect(o.x, o.y, o.x + W, o.y + H, CornerRadius.Zero, CornerRadius.Zero, c, c)) }, ho); drawRect(ln, o, Size(W, density)); if (d == m.hoje) drawCircle(ac, 16 * density, Offset(o.x + 20 * density, o.y + 24 * density)) } }
            .pointerInput(s) { var ultimo = 0L; var onde = Offset.Zero; awaitPointerEventScope { while (true) { val ev = awaitPointerEvent(); val ch = ev.changes.firstOrNull() ?: continue; val p = ch.position / density; val (cw, chh) = wh.value; val gg = gl.value; val dia = gg.getOrNull((p.y / chh).toInt().coerceIn(0, gg.size / 7 - 1) * 7 + (p.x / cw).toInt().coerceIn(0, 6)) ?: gg[0]; val it2 = il.value.lastOrNull { it.r.contains(p) }; val na = s.arr
                when (ev.type) {
                    PointerEventType.Exit -> sobre = null
                    PointerEventType.Press -> if (!ch.isConsumed && ev.buttons.isPrimaryPressed && it2?.mais ?: 0 == 0 && it2?.lembrete == null && it2?.conta == null) { val e = it2?.e; s.arr = NaMao(NaMao.Tipo.MES, e?.let { BlocoPc(it, it2.dia, it2.r, 0, 1) }, 0, 0, p, p.x - (it2?.r?.left ?: 0f), p.y - (it2?.r?.top ?: 0f)).also { it.dia0 = dia; it.dia = dia } }
                        else if (!ch.isConsumed && ev.buttons.isSecondaryPressed) { ch.consume(); val e = it2?.e; if (e != null) s.menuDoEvento(e, it2.dia) else s.menuDoVazio(dia, "") }
                    PointerEventType.Move -> { if (na == null || !ch.pressed) { sobre = it2?.chave; continue }; if (!na.on) { if ((p - na.p0).getDistance() < 6) continue; if (na.b != null && !na.b.e.podeEditar) { s.arr = null; s.c.aviso("Só quem organizou pode mudar"); continue }; na.on = true }; ch.consume(); na.x = p.x; na.y = p.y; na.dia = dia }
                    PointerEventType.Release -> if (na != null) { s.arr = null
                        if (!na.on) { if (na.b != null) s.abre(na.b.e, na.b.dia) else { val t = ch.uptimeMillis; if (t - ultimo < 320 && (p - onde).getDistance() < 8) { ultimo = 0; s.novo(FormAgenda.novo(m2(s), dia), true) } else { ultimo = t; onde = p; if (dia != s.d) s.vai(dia) else s.abre(null) } } }
                        else { ch.consume(); if (na.b != null) s.solta(na.b.e, na.dia0, na.dia, null, null, Rect(Offset(na.x - min(na.dx, 200f), na.y - na.dy), Size(min(na.b.r.width, 220f), 26f))) else { val i = minOf(na.dia0, na.dia); val f = maxOf(na.dia0, na.dia); s.vai(i); s.novo(FormAgenda.novo(m2(s), i, inteiro = true, diaFim = f), true) } }; s.foca() }
                } } } }) {
            g.forEachIndexed { i, d -> key(i) { Box(Modifier.offset((i % 7 * w + 4).dp, (i / 7 * h + 8).dp).size(32.dp).semantics { contentDescription = nomeDoDia(d) + " de " + MESES[mesDe(d)]; selected = d == s.d; role = Role.Button; onClick { s.vai(d); true } }, Alignment.Center) { T("${diaDe(d)}", Modifier.clearAndSetSemantics { }, (if (d == m.hoje) Letra.forte else Letra.texto).coluna(), if (d == m.hoje) Cor.on else if (d.take(7) != s.d.take(7)) Cor.t2 else Cor.tx, 1) } } }
            for (x in itens) key(x.chave) { PecaQueVoa(s, x.chave, x.r, { -26f }, Modifier.graphicsLayer { alpha = if (a?.b != null && x.e?.id == a.b.e.id) .35f else 1f }) { ItemNoMes(s, m, x, sobre == x.chave, w > 200) } }
            if (a?.b != null) { val e = a.b.e; val cor = m.cor(e.agenda); Box(Modifier.zIndex(30f).offset { IntOffset(((a.x - min(a.dx, 200f)) * density).roundToInt(), ((a.y - a.dy) * density).roundToInt()) }.size(min(a.b.r.width, 220f).dp, 26.dp).solta(RoundedCornerShape(9.dp), altura = 14.dp).background(Cor.mistura(cor, Cor.bg, m.forca), RoundedCornerShape(9.dp)).border(2.dp, cor, RoundedCornerShape(9.dp)).padding(horizontal = 10.dp), Alignment.CenterStart) { T(e.titulo, estilo = LETRA_BLOCO, linhas = 1) } }
        }
    }
}
private fun m2(s: AgendaNoPc) = s.m
@Composable private fun ItemNoMes(s: AgendaNoPc, m: Mesa, x: NoMes, sobre: Boolean, comHora: Boolean) { val e = x.e
    if (e != null && x.barra) { val cor = m.cor(e.agenda); val a = if (x.comeca) 9.dp else 3.dp; val b = if (x.acaba) 9.dp else 3.dp; val f = RoundedCornerShape(a, b, b, a); val on = s.sel?.first == e.id
        Box(Modifier.fillMaxSize().origem(s.origens.getOrPut(x.chave) { Origem(9.dp) }).then(if (on) Modifier.border(2.dp, cor, f) else Modifier).background(Cor.mistura(cor, Cor.bg, m.forca + if (sobre) .06f else 0f), f).foca(s, x.chave).semantics { contentDescription = "${e.titulo}, ${quandoDe(e, m.hoje)}"; role = Role.Button; onClick { s.abre(e, x.dia); true } }.padding(horizontal = 10.dp), Alignment.CenterStart) { T(e.titulo, Modifier.clearAndSetSemantics { }, LETRA_BLOCO, linhas = 1) }; return }
    val on = e != null && s.sel?.first == e.id && s.sel?.second == x.dia; val bu = Cor.bu; val base = Modifier.fillMaxSize().then(if (sobre || on) Modifier.background(bu, RoundedCornerShape(9.dp)) else Modifier)
    if (e != null) { val ido = x.dia < m.hoje || (x.dia == m.hoje && e.fimOu <= m.agora && e.diaFim <= e.dia); Row(base.origem(s.origens.getOrPut(x.chave) { Origem(9.dp) }).foca(s, x.chave).semantics(mergeDescendants = true) { contentDescription = "${e.titulo}, ${nomeDoDia(x.dia)}, das ${e.hora} às ${e.fimOu}"; role = Role.Button; selected = on; onClick { s.abre(e, x.dia); true } }.padding(horizontal = 8.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { PontoDeCor(m.cor(e.agenda), 8.dp); if (comHora) S(e.hora, Modifier.clearAndSetSemantics { }, linhas = 1, estilo = Letra.s.coluna()); T(e.titulo, Modifier.weight(1f).clearAndSetSemantics { }, Letra.s, if (ido) Cor.t2 else Cor.tx, 1) } }
    else if (x.lembrete != null) { val o = rememberOrigem(9.dp); Row(base.origem(o).toquePc(canto = 9.dp) { s.novo(FormAgenda.deLembrete(m, x.lembrete), true, o) }.padding(horizontal = 8.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { Marca(false, Modifier.offset(x = (-3).dp), 14.dp); T(x.lembrete.txt("title"), Modifier.weight(1f), Letra.s, linhas = 1) } }
    else if (x.conta != null) Row(base.toquePc(canto = 9.dp) { s.paraFinancas() }.padding(horizontal = 8.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { Ic(Icone.wallet, 14.dp, Cor.t2, Modifier.offset(x = (-3).dp)); T(x.conta.txt("name"), Modifier.weight(1f), Letra.s, linhas = 1) }
    else { val o = rememberOrigem(9.dp); Box(base.origem(o).toquePc("Mais ${x.mais} em ${nomeDoDia(x.dia)}", canto = 9.dp) { s.c.folha(nomeDoDia(x.dia), NoPc.BALAO, o, larguraPc = 360.dp) { h -> val mm = aMesa(); T(nomeDoDia(x.dia), Modifier.padding(bottom = 8.dp), Letra.t1); DiaEmLista(mm, x.dia, ToquesDoDia({ q, _ -> h.fechar(); s.vai(x.dia); s.abre(q, x.dia) }, { l -> s.novo(FormAgenda.deLembrete(mm, l)) }, mm.viva::marcar, { hh -> s.novo(FormAgenda.novo(mm, x.dia, hh)) }, { h.fechar(); s.paraFinancas() })) } }.padding(horizontal = 8.dp), Alignment.CenterStart) { S("mais ${x.mais}", linhas = 1) } }
}

/* ---------- botão direito ---------- */
internal fun AgendaNoPc.menuDoEvento(e: Evento, dia: String) { val pode = e.podeEditar; val ctx = m.viva.contexto; menu(listOfNotNull(ItemDeMenu(Icone.calendarBlank, "Abrir", "Enter") { abre(e, dia) }, if (e.video.isNotEmpty()) ItemDeMenu(Icone.videoCamera, "Entrar na chamada") { if (!abrirFora(ctx, e.video)) c.aviso("Não achei um programa para abrir a chamada.") } else null,
    if (pode) ItemDeMenu(Icone.pencilSimple, "Editar", "E") { edita(e, dia) } else null, if (m.criaveis.any { it.id == e.agenda }) ItemDeMenu(Icone.copy, "Duplicar") { val f = m.viva.criar(e.agenda, camposDe(e)); acesas = f.novos; c.aviso("Duplicado", desfazer = f.volta) } else null,
    if (pode && m.criaveis.size > 1) ItemDeMenu(Icone.palette, "Mudar de agenda") { menu(m.criaveis.map { a -> ItemDeMenu(null, m.nome(a.id), marcado = a.id == e.agenda) { if (a.id != e.agenda) c.quaisDias(m, e, "mudar", false) { al -> val f = m.viva.mudar(e, JsonObject(emptyMap()), al, a.id); c.aviso("Mudou para ${m.nome(a.id)}", desfazer = f.volta) } } }) } else null,
    if (e.link.isNotEmpty() && e.agenda != AGENDA_APP) ItemDeMenu(Icone.arrowSquareOut, "Ver no Google") { if (!abrirFora(ctx, e.link)) c.aviso("Não achei um navegador.") } else null, if (pode) RISCO else null, if (pode) ItemDeMenu(Icone.trash, "Apagar", "Del", perigo = true) { c.pedeApagar(m, e) { abre(null) } } else null)) }
internal fun AgendaNoPc.menuDoVazio(dia: String, h: String) = menu(listOf(ItemDeMenu(Icone.calendarPlus, if (h.isEmpty()) "Novo compromisso" else "Novo às $h") { if (h.isEmpty()) novo(FormAgenda.novo(m, dia)) else criaNaGrade(dia, minDe(h), min(minDe(h) + 60, 1439)) }, ItemDeMenu(Icone.checkCircle, "Novo lembrete neste dia") { novo(FormAgenda.novo(m, dia, lembrete = true)) }, RISCO, ItemDeMenu(Icone.calendarBlank, "Abrir o dia") { vai(dia); ver(Vista.DIA) }))

/* ---------- teclado ---------- */
private val TECLAS = listOf("N" to "Novo compromisso", "L" to "Novo lembrete", "D S M" to "Dia, semana, mês", "H" to "Hoje", "← →" to "Anterior, próximo", "G" to "Ir para uma data", "Tab" to "Andar pelos compromissos", "Enter" to "Abrir", "E" to "Editar", "Alt ↑ ↓" to "Mover 15 minutos", "Alt Shift ↑ ↓" to "Mudar a duração", "Del" to "Apagar", "Ctrl Z" to "Desfazer", "Esc" to "Fechar, ou largar o que está na mão")
internal fun Casca.atalhosDaAgenda() { folha("Atalhos da Agenda", larguraPc = 460.dp) { T("Atalhos da Agenda", Modifier.padding(bottom = 14.dp), Letra.t1); for ((k, x) in TECLAS) Row(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) { Box(Modifier.width(140.dp)) { Teclas(k.replace(' ', '+')) }; T(x, Modifier.weight(1f)) } } }
/** Vale com qualquer coisa da Agenda em foco, menos campo de texto (a caixa e o formulário ficam fora deste modificador). */
internal fun Modifier.teclas(s: AgendaNoPc): Modifier = onKeyEvent { x -> if (x.type != KeyEventType.KeyDown || x.isCtrlPressed || x.isMetaPressed || s.c.folhaAtual != null) return@onKeyEvent false; val m = s.m; val c = s.c; val k = s.focado; val alvo = if (k != null) k.substringBefore('|').let { id -> k.substringAfter('|').substringBefore('#').let { d -> m.achar(id, d.ifEmpty { s.d }) } } else s.aberto(); val dia = k?.substringAfter('|')?.substringBefore('#')?.ifEmpty { null } ?: s.sel?.second ?: alvo?.dia ?: s.d; val pode = alvo?.podeEditar == true
    if (x.isAltPressed) { if (!pode || alvo.hora.isEmpty() || (x.key != Key.DirectionUp && x.key != Key.DirectionDown)) return@onKeyEvent false; val n = if (x.key == Key.DirectionUp) -15 else 15; val i = minDe(alvo.hora); val f = alvo.fimMinutos; if (if (x.isShiftPressed) f + n <= i || f + n > 1439 else i + n < 0 || f + n > 1439) return@onKeyEvent true; val h0 = if (x.isShiftPressed) i else i + n
        val v = m.viva.mudar(alvo, objeto("dia" to alvo.diaInicio, "hora" to hm(h0), "fim" to hm(f + n), "diaFim" to alvo.diaInicio), Alcance.ESTE); c.aviso("${hm(h0)} às ${hm(f + n)}", desfazer = v.volta); return@onKeyEvent true }
    when (x.key) { Key.D -> s.ver(Vista.DIA); Key.S -> s.ver(Vista.SEMANA); Key.M -> s.ver(Vista.MES); Key.H -> s.vai(m.hoje); Key.N -> s.novo(FormAgenda.novo(m, s.d)); Key.L -> s.novo(FormAgenda.novo(m, s.d, lembrete = true)); Key.G -> c.irParaData(s.d) { s.vai(it) }; Key.DirectionLeft -> s.passo(-1); Key.DirectionRight -> s.passo(1)
        Key.E -> if (alvo != null) s.edita(alvo, dia) else return@onKeyEvent false; Key.Delete, Key.Backspace -> if (pode) c.pedeApagar(m, alvo) { s.abre(null) } else return@onKeyEvent false; Key.Enter, Key.NumPadEnter -> if (k != null && alvo != null) s.abre(alvo, dia) else return@onKeyEvent false
        Key.Slash -> if (x.isShiftPressed) c.atalhosDaAgenda() else return@onKeyEvent false; else -> if (x.utf16CodePoint == '?'.code) c.atalhosDaAgenda() else return@onKeyEvent false }; true }
