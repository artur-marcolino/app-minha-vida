package app.minhavida.ui.telas

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.minhavida.dados.EstadoGoogle
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate
import java.time.YearMonth

/**
 * A casca guarda o estado da tela pelo arg. Pedir "novo" ou o mesmo item pela segunda vez traria a folha já fechada,
 * então cada chegada ganha um endereço só dela ("@k3x@novo"). Devolve o arg de verdade, ou null enquanto troca.
 */
@Composable internal fun agendaRota(area: Area, arg: String, sempre: Boolean = false): String? {
    val nav = LocalNav.current
    if (arg.startsWith("@")) return arg.substringAfter('@').substringAfter('@')
    if (arg.isEmpty() && !sempre) return arg
    LaunchedEffect(arg) { if (nav.atual == Rota(area, arg)) nav.trocar(area, "@${System.nanoTime().toString(36)}@$arg") }
    return null
}

/** arg: "" abre hoje; "dia:AAAA-MM-DD"; "novo" (ou "novo:texto", já preenchido) abre a folha; "evento:<id>" abre o compromisso. */
@Composable fun TelaAgenda(arg: String) {
    val pedido = agendaRota(Area.AGENDA, arg)
    if (pedido == null) { Tela(Area.AGENDA) {}; return }
    val mv = LocalMv.current; val h = hojeAgora(); val evs = eventos(); val tarefas = itens("tasks"); val contas = itens("bills")
    val estado by mv.google.estado.collectAsState()
    // vazio = hoje, para acompanhar a virada do dia; mês vazio = o mês do dia escolhido
    var escolhido by rememberSaveable { mutableStateOf(if (pedido.startsWith("dia:")) pedido.drop(4) else "") }
    var visto by rememberSaveable { mutableStateOf("") }
    var porMes by rememberSaveable { mutableStateOf(false) }
    var folha by rememberSaveable { mutableStateOf(when { pedido.startsWith("novo") -> "novo"; pedido.startsWith("evento:") -> "ev:" + pedido.drop(7); else -> "" }) }
    var irAoDia by rememberSaveable { mutableStateOf(pedido.startsWith("evento:")) }

    val dia = data(escolhido) ?: h
    val mes = visto.ifEmpty { null }?.let(YearMonth::parse) ?: YearMonth.from(dia)
    val celulas = remember(mes) { AgendaRegras.grade(mes) }
    val marcados = remember(evs, tarefas, contas, celulas) { AgendaRegras.marcados(evs, tarefas, contas, celulas) }
    fun escolher(d: LocalDate) { escolhido = if (d == h) "" else d.iso; visto = "" }
    fun passo(n: Long) { if (porMes) visto = mes.plusMonths(n).toString() else escolher(dia.plusWeeks(n)) }

    // No escopo do app: trocar de mês depressa não pode cancelar a busca no meio, senão o período fica dado como carregado sem estar.
    LaunchedEffect(mes) { mv.escopo.launch { mv.google.atualizar(mv.google.estado.value == EstadoGoogle.FALHOU, celulas.first()); mv.google.atualizar(incluir = celulas.last()) } }

    Tela(Area.AGENDA, voltar = pedido.isNotEmpty(), aoCriar = { folha = "novo" }, criarDescricao = "Novo compromisso") {
        item(key = "mes") {
            Janela("AGENDA.CAL", recheio = 10.dp, acoes = {
                if (dia != h || mes != YearMonth.from(h)) Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = "Voltar para hoje") { escolher(h) }.padding(horizontal = 12.dp), Alignment.Center) { T("Hoje", estilo = Letra.barra) }
                BotaoIcone(Icone.dots, "Opções da agenda", { folha = "opcoes" })
            }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Botao(null, { passo(-1) }, icone = Icone.left, descricao = if (porMes) "Mês anterior" else "Semana anterior")
                    Row(Modifier.weight(1f).heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = if (porMes) "Ver por semana" else "Ver por mês") { porMes = !porMes; if (!porMes) visto = "" }, Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                        T(nomeMes(mes).replaceFirstChar(Char::uppercase), estilo = Letra.barra.copy(fontSize = 18.sp, lineHeight = 22.sp), linhas = 1)
                        Pixel(Icone.left, 14.dp, giro = if (porMes) Giro.CIMA else Giro.BAIXO)
                    }
                    Botao(null, { passo(1) }, icone = Icone.left, giro = Giro.DIREITA, descricao = if (porMes) "Próximo mês" else "Próxima semana")
                }
                Grade(celulas, mes, dia, h, marcados, if (porMes) emptyList() else AgendaRegras.semana(dia), ::escolher, ::passo)
                AvisoGoogle(estado, evs.any { it.google })
            }
        }
        item(key = "dia") {
            Janela("${SEMANA[dia.dow].take(3)}·%02d·${MESES[dia.monthValue - 1].take(3)}".format(dia.dayOfMonth).uppercase() + (if (dia.year != h.year) "·${dia.year}" else "") + ".DIA") {
                Dia(dia, h, evs, tarefas, contas, { folha = "ev:$it" }) { folha = "novo" }
            }
        }
        item(key = "proximos") {
            val prox = remember(evs, h) { AgendaRegras.importantes(evs, h, 7) }
            Janela("PROXIMOS.TXT") {
                if (prox.isEmpty()) T("Nenhum compromisso importante nos próximos dias.", cor = Cor.apagado)
                else Column { prox.forEachIndexed { i, p -> key(p.evento.id) { LinhaProximo(p.evento, "", true, i == prox.lastIndex) { folha = "ev:" + p.evento.id } } } }
            }
        }
    }

    val fechar = { folha = "" }
    when {
        folha == "novo" -> {
            val r = remember { if (pedido.startsWith("novo:")) AgendaRegras.lerTexto(pedido.drop(5), h) else AgendaRegras.Rascunho("", null, "") }
            AgendaFolhaNovo(r, r.dia ?: dia, estado, ::escolher, fechar)
        }
        folha == "opcoes" -> Folha("AGENDA", fechar) {
            Column {
                ItemMenu(if (porMes) "Ver por semana" else "Ver por mês", Icone.cal, { porMes = !porMes; visto = ""; fechar() })
                ItemMenu("Escolher mês e ano", Icone.cal, { folha = "mes" })
                ItemMenu("Próximas duas semanas", Icone.note, { folha = "duas" })
                if (estado == EstadoGoogle.CONECTAR) { val conectar = agendaConectar(); ItemMenu("Conectar o Google Agenda", Icone.lock, { fechar(); conectar() }) }
                else ItemMenu("Atualizar o Google Agenda", Icone.sync, { fechar(); mv.escopo.launch { mv.google.atualizar(true); mv.avisar(if (mv.google.estado.value == EstadoGoogle.OK) "Google Agenda atualizado" else "O Google Agenda não atualizou") } })
            }
        }
        folha == "mes" -> FolhaMes(mes, h, fechar) { porMes = true; visto = it.toString(); fechar() }
        folha == "duas" -> Folha("PRÓXIMAS DUAS SEMANAS", fechar) {
            val l = remember(evs, h) { AgendaRegras.importantes(evs, h, 14).groupBy { it.evento.dia } }
            if (l.isEmpty()) T("Nenhum compromisso importante nas próximas duas semanas.", cor = Cor.apagado)
            for ((d, grupo) in l) Column {
                Secao(data(d)!!.let { if (it == h.plusDays(1)) "Amanhã" else "${SEMANA[it.dow].take(3)}, ${curta(it)}" })
                grupo.forEachIndexed { i, p -> LinhaProximo(p.evento, data(p.ate)?.let { "até ${SEMANA[it.dow].take(3)}, ${if (it.month == data(d)!!.month) it.dayOfMonth else curta(it)}" } ?: "", false, i == grupo.lastIndex) { folha = "ev:" + p.evento.id } }
            }
        }
        folha.startsWith("ev:") -> {
            val id = folha.drop(3)
            val achado = remember(evs, id) { evs.find { it.id == id } ?: evs.find { it.google && "g:${it.gid}" == id } }
            // segura o que está aberto se o Google atualizar no meio da edição
            val preso = remember(id) { arrayOfNulls<Evento>(1) }; if (achado != null) preso[0] = achado
            val e = preso[0]
            if (e != null) {
                LaunchedEffect(id) { if (irAoDia) { irAoDia = false; data(e.dia)?.let(::escolher) } }
                if (e.google) AgendaFolhaGoogle(e, h, ::escolher, fechar) else AgendaFolhaLocal(e, ::escolher, fechar)
            } else if (estado != EstadoGoogle.CARREGANDO || !id.startsWith("g:")) LaunchedEffect(id) { mv.avisar("Esse compromisso não está mais na agenda."); fechar() }
        }
    }
}

@Composable private fun Grade(celulas: List<LocalDate>, mes: YearMonth, dia: LocalDate, h: LocalDate, marcados: Set<String>, semana: List<LocalDate>, escolher: (LocalDate) -> Unit, passo: (Long) -> Unit) {
    val passar by rememberUpdatedState(passo)
    Column(Modifier.pointerInput(Unit) {
        var x = 0f
        detectHorizontalDragGestures({ x = 0f }, { if (x > 56.dp.toPx()) passar(-1) else if (x < -56.dp.toPx()) passar(1) }) { _, d -> x += d }
    }, Arrangement.spacedBy(3.dp)) {
        Row(Modifier.clearAndSetSemantics {}, Arrangement.spacedBy(3.dp)) { for (s in SEMANA) T(s.take(1).uppercase(), Modifier.weight(1f), Letra.rotulo, Cor.azul, 1, alinhar = TextAlign.Center) }
        for (linha in celulas.chunked(7)) Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (d in linha) {
                val fora = YearMonth.from(d) != mes; val aqui = d == dia; val ponto = d.iso in marcados
                val fundo = when { aqui -> Cor.azul; fora -> Cor.lilasClaro; d in semana -> Color(0xFFF1F1FF); else -> Cor.campo }
                val letra = when { aqui -> Color.White; fora -> Cor.apagado; else -> Cor.texto }
                Column(Modifier.weight(1f).height(48.dp).background(fundo).border(if (d == h && !aqui) 2.dp else 1.dp, when { aqui -> Color.Black; d == h || d in semana -> Cor.azul; else -> Cor.lilas })
                    .clickable(role = Role.Button) { escolher(d) }
                    .clearAndSetSemantics { contentDescription = longa(d) + (if (d == h) ", hoje" else "") + (if (ponto) ", com algo marcado" else ""); selected = aqui; role = Role.Button; onClick { escolher(d); true } },
                    Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                    T("${d.dayOfMonth}", estilo = Letra.barra.copy(lineHeight = 15.sp), cor = letra)
                    Box(Modifier.size(5.dp).background(if (!ponto) Color.Transparent else if (aqui) Color.White else Cor.azul))
                }
            }
        }
    }
}

/** Só aparece quando há algo a dizer ou a fazer. */
@Composable private fun AvisoGoogle(estado: EstadoGoogle, tinha: Boolean) {
    val mv = LocalMv.current; var tentando by remember { mutableStateOf(false) }
    if (estado == EstadoGoogle.OK) return
    if (estado == EstadoGoogle.CARREGANDO || tentando) { T("Atualizando o Google Agenda...", Modifier.padding(vertical = 6.dp), Letra.miudo, Cor.apagado); return }
    val conectar = agendaConectar(); val escopo = rememberCoroutineScope()
    Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        val sair = estado == EstadoGoogle.CONECTAR
        T(if (sair) "Conecte o Google Agenda de novo para ver e criar eventos." else "O Google Agenda não atualizou." + if (tinha) " Mostrando o que já tinha." else "",
            Modifier.weight(1f).background(Cor.ambar).padding(horizontal = 8.dp, vertical = 6.dp), Letra.miudo)
        Botao(if (sair) "Conectar" else "Tentar", { if (sair) conectar() else escopo.launch { tentando = true; try { mv.escopo.launch { mv.google.atualizar(true) }.join() } finally { tentando = false } } }, icone = if (sair) null else Icone.sync)
    }
}

@Composable private fun Dia(dia: LocalDate, h: LocalDate, evs: List<Evento>, tarefas: List<JsonObject>, contas: List<JsonObject>, abrir: (String) -> Unit, novo: () -> Unit) {
    val mv = LocalMv.current; val nav = LocalNav.current; val agora = minutoAgora(); val m = YearMonth.from(dia)
    val doDia = remember(evs, dia) { evs.doDia(dia) }; val (todo, comHora) = doDia.partition { it.diaTodo }
    val ts = tarefas.filter { it.txt("due") == dia.iso }.sortedBy { it.sim("done") }; val cs = contas.filter { AgendaRegras.vencimento(it, m) == dia }
    val hoje = dia == h
    if (doDia.isEmpty() && ts.isEmpty() && cs.isEmpty()) return Vazio(if (hoje) "Nada marcado para hoje" else "Dia livre", "Marque um compromisso quando precisar.", "Novo compromisso", aoTocar = novo)

    if (todo.isNotEmpty()) Column { Secao("Dia todo"); todo.forEachIndexed { i, e -> key(e.id) { Linha(onClick = { abrir(e.id) }, ultima = i == todo.lastIndex) { Box(Modifier.size(12.dp, 2.dp).background(Cor.azul)); Titulo(e.titulo) } } } }
    if (comHora.isNotEmpty() || hoje) Column {
        val prox = if (hoje) AgendaRegras.proximo(comHora, agora) else null
        val onde = if (hoje) comHora.indexOfFirst { it.hora >= agora }.let { if (it < 0) comHora.size else it } else -1
        comHora.forEachIndexed { i, e ->
            if (i == onde) Agora(agora)
            key(e.id) {
                val este = e === prox; val passou = dia < h || (hoje && e.hora < agora && !AgendaRegras.emCurso(e, agora))
                val letra = if (este) Color.White else if (passou) Cor.apagado else Cor.texto
                Linha(if (este) Modifier.background(Cor.azul) else Modifier, onClick = { abrir(e.id) }, ultima = este || i == comHora.lastIndex || i == onde - 1) {
                    T(e.hora, Modifier.widthIn(min = 48.dp), HORA, if (este) Color.White else if (passou) Cor.apagado else Cor.azul, 1)
                    Titulo(e.titulo, letra)
                    if (este) T(if (AgendaRegras.emCurso(e, agora)) "agora" else AgendaRegras.falta(e.hora, agora), Modifier.border(1.dp, Color.White).padding(horizontal = 5.dp, vertical = 1.dp), Letra.miudo, Color.White, 1)
                }
            }
        }
        if (onde == comHora.size) Agora(agora)
    }
    if (ts.isNotEmpty()) Column {
        Secao("Tarefas")
        ts.forEachIndexed { i, t -> key(t.id) { Linha(onClick = { nav.ir(Area.TAREFAS, t.id) }, ultima = i == ts.lastIndex) {
            val feita = t.sim("done")
            Marca(feita, (if (feita) "Desmarcar " else "Concluir ") + t.txt("title"), { concluir(mv, t, it, h) }, Modifier.offset((-10).dp), alta = t.int("prio") == 1)
            T(t.txt("title"), Modifier.weight(1f).offset((-14).dp).padding(vertical = 10.dp), cor = if (feita) Cor.apagado else Cor.texto, linhas = 3, riscado = feita)
        } } }
    }
    if (cs.isNotEmpty()) Column {
        Secao("Contas"); val oculto = mv.prefs.getBoolean("ocultar", false)
        cs.forEachIndexed { i, c -> key(c.id) { Linha(onClick = { nav.ir(Area.FINANCAS, "conta:" + c.id) }, ultima = i == cs.lastIndex) {
            val paga = AgendaRegras.paga(c, m)
            Titulo(c.txt("name"), if (paga) Cor.apagado else Cor.texto)
            if (paga) T("paga", estilo = Letra.miudo, cor = Cor.apagado) else if (!oculto) T(reais(c.num("amount") ?: 0.0), estilo = HORA)
        } } }
    }
}

internal val HORA = Letra.corpo.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium)

@Composable private fun RowScope.Titulo(s: String, cor: Color = LocalCor.current) = T(s, Modifier.weight(1f).padding(vertical = 10.dp), cor = cor, linhas = 3)

@Composable private fun Agora(hora: String) = Row(Modifier.fillMaxWidth().height(24.dp).padding(horizontal = 4.dp).clearAndSetSemantics { contentDescription = "Agora, $hora" }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    T(hora, Modifier.widthIn(min = 48.dp), Letra.miudo, Cor.azul, 1)
    Box(Modifier.weight(1f).height(8.dp).drawBehind { drawRect(Cor.azul, Offset.Zero, Size(size.height, size.height)); drawRect(Cor.azul, Offset(0f, size.height / 2 - 1.dp.toPx()), Size(size.width, 2.dp.toPx())) })
}

@Composable private fun LinhaProximo(e: Evento, ate: String, comData: Boolean, ultima: Boolean, abrir: () -> Unit) = Linha(onClick = abrir, ultima = ultima) {
    if (comData) data(e.dia)?.let { T("${SEMANA[it.dow].take(3)} ${it.dayOfMonth}", Modifier.widthIn(min = 52.dp), HORA, Cor.azul, 1) }
    Titulo(e.titulo)
    T(listOf(e.hora.ifEmpty { "dia todo" }, ate).filter { it.isNotEmpty() }.joinToString(" "), estilo = Letra.miudo, cor = Cor.apagado, linhas = 1)
}

@Composable private fun FolhaMes(mes: YearMonth, h: LocalDate, fechar: () -> Unit, escolher: (YearMonth) -> Unit) {
    var ano by rememberSaveable { mutableIntStateOf(mes.year) }
    Folha("MÊS E ANO", fechar) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Botao(null, { ano-- }, icone = Icone.left, descricao = "Ano anterior")
            T("$ano", Modifier.weight(1f), Letra.titulo, alinhar = TextAlign.Center)
            Botao(null, { ano++ }, icone = Icone.left, giro = Giro.DIREITA, descricao = "Próximo ano")
        }
        for (linha in (1..12).chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (n in linha) { val m = YearMonth.of(ano, n); Botao(MESES[n - 1].take(3).replaceFirstChar(Char::uppercase), { escolher(m) }, Modifier.weight(1f), if (m == YearMonth.from(h)) Tipo.PRINCIPAL else Tipo.NORMAL, apertado = m == mes, descricao = nomeMes(m)) }
        }
    }
}
