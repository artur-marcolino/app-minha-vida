package app.minhavida.novo.agenda

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.nucleo.*
import kotlinx.serialization.json.JsonObject

/** O que as linhas de um dia fazem quando tocadas. segurar: null = sem ajustar horários (computador e folhas). */
internal class ToquesDoDia(val abrir: (Evento, DeOnde?) -> Unit, val lembrete: (JsonObject) -> Unit, val marcar: (JsonObject, Boolean) -> Unit, val livre: (String) -> Unit, val conta: (JsonObject) -> Unit, val segurar: SeguraEvento? = null)
/** O dedo que segurou a linha continua mandando na régua: posição na raiz, a cada movimento; solta(cancelado). */
internal interface SeguraEvento { fun pode(e: Evento): Boolean; fun comeca(e: Evento, dedo: Offset); fun move(dedo: Offset); fun solta(cancelado: Boolean) }

/** Onde está cada linha do dia, para a folha e a régua saírem dela. */
@Stable internal class LugaresDoDia { val de = HashMap<String, DeOnde>(); fun linha(id: String) = de[id] }

/** O dia em lista. luz: a linha que acabou de nascer acende e apaga. escondidas: a régua está no lugar. */
@Composable internal fun DiaEmLista(m: Mesa, d: String, q: ToquesDoDia, modifier: Modifier = Modifier, nova: LinhaNova? = null, luz: Set<String> = emptySet(), lugares: LugaresDoDia = remember { LugaresDoDia() }, soHoras: Boolean = false, vazio: Int = 112) {
    val l = remember(m, d, nova, m.viva.marcados.toSet(), soHoras) { m.itens(d, nova, soHoras) }
    ColunaViva(l, { it.chave }, modifier) { x -> when (x) {
        is LinhaEvento -> LinhaDoEvento(m, x, d, q, x.e.id in luz, lugares)
        is LinhaLembrete -> LinhaDoLembrete(m, x.l, d, q, "l:" + x.l.id in luz)
        is LinhaConta -> LinhaDaConta(x, q)
        is LinhaLivre -> Row(Modifier.fillMaxWidth().encolhido(14).toqueLinha("Livre por ${dura(x.v.minutos)}, das ${hm(x.v.de)} às ${hm(x.v.ate)}. Marcar aqui") { q.livre(hm(x.v.de)) }.height(48.dp).padding(start = colunaDaHora()), verticalAlignment = Alignment.CenterVertically) { S("${dura(x.v.minutos)} livre", Modifier.clearAndSetSemantics { }, linhas = 1) }
        is LinhaNova -> Row(Modifier.fillMaxWidth().fundoAceso(1f).heightIn(min = 52.dp).graphicsLayer { alpha = .72f }, verticalAlignment = Alignment.CenterVertically) { T(x.hora, Modifier.width(colunaDaHora()), Letra.texto.coluna(), Cor.t2, 1); T(x.titulo.ifEmpty { "Sem título" }, Modifier.weight(1f).padding(vertical = 5.dp), linhas = 2) }
        LinhaAgora -> Agora(m.agora)
        is Respiro -> Spacer(Modifier.height(x.alto.dp))
        is Nada -> Column(Modifier.padding(top = if (x.temMais) (if (soHoras) 0.dp else 28.dp) else vazio.dp)) { if (soHoras) T("Nada marcado.", cor = Cor.t2) else { T(if (x.passado) "Nada foi marcado." else "Nada marcado.", estilo = Letra.t1); if (!x.passado) T("O dia está livre.", Modifier.padding(top = 6.dp), cor = Cor.t2) } }
        is Feitos -> { var aberto by remember { mutableStateOf(false) }; val g by animateFloatAsState(if (aberto) 180f else 0f, muda(), label = "seta")
            Column(Modifier.animateContentSize(muda())) { Row(Modifier.fillMaxWidth().toqueLinha { aberto = !aberto }.semantics { stateDescription = if (aberto) "Aberto" else "Fechado" }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) { T("Feitos", Modifier.weight(1f), cor = Cor.t2); Ic(Icone.caretDown, 16.dp, Cor.t2, Modifier.graphicsLayer { rotationZ = g }) }; if (aberto) for (f in x.l) key(f.id) { LinhaDoLembrete(m, f, d, q, false) } } }
    } }
}
@Composable internal fun LinhaDaConta(x: LinhaConta, q: ToquesDoDia) = Row(Modifier.fillMaxWidth().toqueLinha { q.conta(x.c) }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.width(42.dp)) { Ic(Icone.wallet, 22.dp, Cor.t2) }; T(x.c.txt("name"), Modifier.weight(1f), cor = if (x.paga) Cor.t2 else Color.Unspecified, linhas = 1); val oculto = valoresOcultos(); T(if (x.paga) "paga" else if (oculto) "•••" else dinheiro(x.c.num("amount") ?: 0.0), estilo = Letra.texto.coluna(), cor = if (x.paga) Cor.t2 else Color.Unspecified, linhas = 1) }
@Composable internal fun colunaDaHora() = 66.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.4f)
private fun dinheiro(v: Double) = reais(v).replace("R$", "").trim()
/** Ocupa n dp a menos em cima e embaixo do que a altura do toque: o vão entre duas linhas continua com 48 de alvo. */
private fun Modifier.encolhido(n: Int): Modifier = layout { m, k -> val p = m.measure(k); val x = n.dp.roundToPx(); layout(p.width, (p.height - 2 * x).coerceAtLeast(0)) { p.place(0, -x) } }

@Composable internal fun Agora(h: String, modifier: Modifier = Modifier) { val tx = Cor.tx; val x0 = colunaDaHora() - 14.dp; Spacer(modifier.fillMaxWidth().height(22.dp).semantics { contentDescription = "Agora, $h" }.drawBehind { val x = x0.toPx(); val y = size.height / 2; drawRoundRect(tx, Offset(x, y - 1.dp.toPx()), Size(size.width - x, 2.dp.toPx()), CornerRadius(1.dp.toPx())); drawCircle(tx, 4.dp.toPx(), Offset(x, y)) }) }
/** O fundo de uma linha acesa, 12 para fora dos lados. */
@Composable internal fun Modifier.fundoAceso(f: Float, cor: Color = Cor.bu): Modifier = drawBehind { if (f > 0f) { val p = 12.dp.toPx(); drawRoundRect(cor, Offset(-p, 0f), Size(size.width + 2 * p, size.height), CornerRadius(20.dp.toPx().coerceAtMost(size.height / 2)), alpha = f.coerceAtMost(1f)) } }
/** Acende e apaga em 1100 ms, uma vez: nasceu agora. */
@Composable internal fun Modifier.luz(acesa: Boolean): Modifier { if (!acesa || LocalCalmo.current) return this; val a = remember { Animatable(1f) }; LaunchedEffect(Unit) { a.animateTo(0f, tween(620, 480, Curva.sai)) }; val bu = Cor.bu
    return drawBehind { val f = a.value; if (f > 0f) { val p = 12.dp.toPx(); drawRoundRect(bu, Offset(-p, 0f), Size(size.width + 2 * p, size.height), CornerRadius(20.dp.toPx()), alpha = f) } } }

@Composable internal fun LinhaDoEvento(m: Mesa, x: LinhaEvento, d: String, q: ToquesDoDia, luz: Boolean, lugares: LugaresDoDia) {
    val e = x.e; val hoje = d == m.hoje; val comHora = !e.noAlto; val ido = d < m.hoje || (hoje && comHora && e.diaFim <= e.dia && e.fimOu <= m.agora); val agora = hoje && comHora && AgendaRegras.emCurso(e, m.agora)
    val apoio = if (e.pendente && m.semRede) "Vai para o Google quando a rede voltar" else if (e.diaT > 1) "dia ${e.diaN} de ${e.diaT}" + (if (e.hora.isNotEmpty() && e.diaN == 1) ", começa às ${e.hora}" else if (e.hora.isNotEmpty() && e.diaN == e.diaT) ", até ${e.fimOu}" else "") else if (x.junto.isNotEmpty()) "junto com ${x.junto}" else ""
    val cor = m.cor(e.agenda); val ponto = e.agenda != m.padraoPrincipal() || !comHora; val estilo = if (x.proximo) Letra.t1 else Letra.texto; val de = remember(e.id, d) { DeOnde(e.titulo, estilo) }; SideEffect { lugares.de[e.id] = de }; val hx = colunaDaHora()
    val agoraE = rememberUpdatedState(e)
    val direita = if (x.proximo) (if (agora) "até " + e.fimOu else faltaPara(e.hora, m.agora)) else if (e.hora.isEmpty() && e.diaT < 2) "dia inteiro" else ""
    val falado = listOf(e.titulo, if (comHora) "das ${e.hora} às ${e.fimOu}" else "", direita, apoio, m.nome(e.agenda)).filter { it.isNotEmpty() }.joinToString(", ")
    Row(Modifier.fillMaxWidth().graphicsLayer { alpha = if (de.fora) 0f else 1f }.onPlaced { de.linha = it }.then(if (q.segurar != null) Modifier.segura({ agoraE.value }, q.segurar) { de.linha } else Modifier).luz(luz).toqueLinha { q.abrir(e, de) }.semantics(mergeDescendants = true) { contentDescription = falado }
        .drawBehind { if (ponto) drawCircle(cor, 4.dp.toPx(), Offset(if (comHora) hx.toPx() - 12.dp.toPx() else 24.dp.toPx(), size.height / 2), alpha = if (ido) .55f else 1f) }.heightIn(min = if (LocalCasca.current.noPc) (if (apoio.isNotEmpty()) 56.dp else if (x.proximo) 52.dp else 44.dp) else if (apoio.isNotEmpty()) 64.dp else if (x.proximo) 60.dp else 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(hx)) { if (comHora) T(e.hora, Modifier.clearAndSetSemantics { }, Letra.texto.coluna(), Cor.t2, 1) }
        Column(Modifier.weight(1f).padding(vertical = 5.dp).clearAndSetSemantics { }) { T(e.titulo, Modifier.onPlaced { de.titulo = it }, estilo, if (ido) Cor.t2 else Color.Unspecified, 2); if (apoio.isNotEmpty()) S(apoio, linhas = 1) }
        if (direita.isNotEmpty()) S(direita, Modifier.padding(start = 10.dp).clearAndSetSemantics { }, linhas = 1)
    }
}
internal fun Mesa.padraoPrincipal() = s.agendas.find { it.principal }?.id ?: ""

@Composable internal fun LinhaDoLembrete(m: Mesa, l: JsonObject, d: String, q: ToquesDoDia, luz: Boolean) {
    val feito = l["done"] != null; val h = l.txt("time").takeIf { l.txt("date") == d }.orEmpty(); val v = vibrador(); val nome = l.txt("title")
    Row(Modifier.fillMaxWidth().luz(luz).heightIn(min = if (LocalCasca.current.noPc) 48.dp else 52.dp), verticalAlignment = Alignment.CenterVertically) {
        if (h.isNotEmpty()) T(h, Modifier.width(colunaDaHora()), Letra.texto.coluna(), Cor.t2, 1)
        Box(Modifier.offset(x = (-12).dp).toque(escala = .9f, papel = Role.Checkbox) { v(Vibra.LEVE); q.marcar(l, !feito) }.semantics { contentDescription = nome; toggleableState = if (feito) androidx.compose.ui.state.ToggleableState.On else androidx.compose.ui.state.ToggleableState.Off }.size(48.dp), Alignment.Center) { Marca(feito) }
        Column(Modifier.weight(1f).offset(x = if (h.isNotEmpty()) (-10).dp else (-6).dp).toqueLinha { q.lembrete(l) }.heightIn(min = 48.dp).padding(vertical = 5.dp), Arrangement.Center) { T(nome, cor = if (feito) Cor.t2 else Color.Unspecified, linhas = 2); if (l.txt("date") < d && !feito) S("desde ${relDe(l.txt("date"), m.hoje)}", linhas = 1) }
    }
}

/** Segurar 380 ms parado. Depois disso, o mesmo dedo manda até soltar, e nem a rolagem nem o toque da linha valem. */
private fun Modifier.segura(ev: () -> Evento, s: SeguraEvento, onde: () -> LayoutCoordinates?): Modifier =
    pointerInput(ev().id, s) { awaitEachGesture {
        val d = awaitFirstDown(false, PointerEventPass.Initial); if (d.type == PointerType.Mouse) return@awaitEachGesture; val folga = viewConfiguration.touchSlop
        val soltou = withTimeoutOrNull(380) { while (true) { val pe = awaitPointerEvent(PointerEventPass.Final); val c = pe.changes.find { it.id == d.id }; if (c == null || !c.pressed || c.isConsumed && c.positionChanged() || (c.position - d.position).getDistance() > folga) return@withTimeoutOrNull true } }
        val e = ev(); if (soltou != null || !s.pode(e)) return@awaitEachGesture
        fun raiz(p: Offset) = (onde()?.takeIf { it.isAttached }?.localToRoot(p)) ?: p
        s.comeca(e, raiz(d.position)); var cancelado = true
        try { while (true) { val pe = awaitPointerEvent(PointerEventPass.Initial); val c = pe.changes.find { it.id == d.id } ?: break; pe.changes.forEach { it.consume() }; if (!c.pressed) { cancelado = false; break }; s.move(raiz(c.position)) } } finally { s.solta(cancelado) }
    } }
