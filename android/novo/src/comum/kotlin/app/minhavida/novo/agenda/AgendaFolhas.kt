package app.minhavida.novo.agenda

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.minhavida.dados.abrirLogin
import app.minhavida.novo.base.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/* As folhas da Agenda: o compromisso, quais dias, convidados, agendas, próximas duas semanas, ir para uma data. O mesmo desenho serve à coluna do computador. */

/** Uma linha do compromisso: ícone, texto, apoio e, se leva a algum lugar, a seta. */
@Composable internal fun LinhaDetalhe(icone: Ph?, texto: String, apoio: String = "", modifier: Modifier = Modifier, ponto: androidx.compose.ui.graphics.Color? = null, aoTocar: (() -> Unit)? = null) =
    Row(modifier.fillMaxWidth().then(if (aoTocar != null) Modifier.toqueLinha(aoTocar = aoTocar) else Modifier).heightIn(min = if (apoio.isEmpty()) 52.dp else 64.dp).padding(vertical = 4.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Box(Modifier.width(24.dp), Alignment.Center) { if (ponto != null) PontoDeCor(ponto) else if (icone != null) Ic(icone, 24.dp, Cor.t2) }
        Column(Modifier.weight(1f)) { T(texto, linhas = 3); if (apoio.isNotEmpty()) S(apoio, linhas = 2) }
        if (aoTocar != null) Ic(Icone.caretRight, 18.dp, Cor.t2)
    }
/** Botão redondo neutro, dentro de folha: sem sombra. */
@Composable internal fun RedondoNeutro(icone: Ph, nome: String, modifier: Modifier = Modifier, aoTocar: () -> Unit) { val pc = LocalCasca.current.noPc; if (pc) BotaoIcone(icone, nome, modifier, 22.dp, Cor.t2, aoTocar = aoTocar) else Box(modifier.toque(nome, aoTocar = aoTocar).size(56.dp).background(Cor.bu, CircleShape), Alignment.Center) { Ic(icone) } }

/** O compromisso, para ler. editar e sair: o que fazer com quem mostra. */
@Composable internal fun Detalhe(m: Mesa, e: Evento, titulo: Modifier, resto: Modifier, editar: () -> Unit, sair: () -> Unit) {
    val c = LocalCasca.current; val ctx = LocalContext.current; val pc = c.noPc; val v = vibrador(); val google = e.agenda != AGENDA_APP; val av = m.avisoDe(e); val menu = rememberMenuzinho()
    Column(Modifier.fillMaxWidth()) {
        T(e.titulo, titulo, if (pc) Letra.t1 else Letra.h)
        Column(resto.fillMaxWidth()) {
            T(quandoDe(e, m.hoje), Modifier.padding(top = 4.dp, bottom = if (pc) 10.dp else 18.dp))
            if (e.video.isNotEmpty()) Botao("Entrar na chamada", { if (!abrirFora(ctx, e.video)) c.aviso("Não achei um programa para abrir a chamada.") }, Modifier.fillMaxWidth().padding(bottom = 12.dp), Tom.PRINCIPAL, Icone.videoCamera)
            if (e.local.isNotEmpty()) LinhaDetalhe(Icone.mapPin, e.local) { val l = e.local; if (!(if (l.startsWith("http")) abrirFora(ctx, l) else abrirMapa(ctx, l))) c.aviso("Não achei um aplicativo de mapas.") }
            if (e.podeEditar) { Box(Modifier.prende(menu)) { LinhaDetalhe(if (av == null) Icone.bellSlash else Icone.bell, avisoFalado(e.hora, av), if (av != null && av in 1..1439 && e.hora.isNotEmpty()) textoDoAviso(av) else "") { menu.abre() } }
                menu.Itens(opcoesDeAviso(av, e.hora.isEmpty()).map { n -> Op(if (n == null) Icone.bellSlash else Icone.bell, textoDoAviso(n), n == av) { c.quaisDias(m, e, "mudar", false) { al -> val f = m.viva.mudar(e, objeto("avisos" to avisosJson(n)), al); v(Vibra.LEVE); c.aviso(textoDoAviso(n), desfazer = f.volta) } } }, "Aviso", largura = 230.dp) }
            LinhaDetalhe(null, m.nome(e.agenda) + if (google) ", no Google" else ", fora do Google", if (e.pendente) (if (m.semRede) "Sai quando a rede voltar" else "Indo para o Google") else "", ponto = m.cor(e.agenda))
            if (e.repete != null || e.repetido) LinhaDetalhe(Icone.repeat, repeteFalado(e.repete, e.original.take(10).ifEmpty { e.diaInicio }).let { if (it == "Não repete") "Repete" else it })
            if (e.convidados > 0 || !e.podeEditar) LinhaDetalhe(Icone.users, if (e.convidados > 0) "${e.convidados} ${plural(e.convidados, "convidado")}" else "Convite", if (!e.podeEditar && e.organizador.isNotEmpty()) "Quem organizou foi ${e.organizador}" else if (!e.podeEditar) "Só quem organizou pode mudar" else "")
            if (e.nota.isNotBlank()) androidx.compose.foundation.text.selection.SelectionContainer { T(e.nota, Modifier.padding(top = 14.dp, bottom = 6.dp)) }
            Row(Modifier.fillMaxWidth().padding(top = 18.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                if (e.podeEditar) { Botao("Editar", editar, Modifier.weight(1f), altura = if (pc) 48.dp else 56.dp); RedondoNeutro(Icone.trash, "Apagar") { c.pedeApagar(m, e, sair) } }
                if (google && e.link.isNotEmpty()) { val abre = { if (!abrirFora(ctx, e.link)) c.aviso("Não achei um navegador.") }; if (e.podeEditar) RedondoNeutro(Icone.arrowSquareOut, "Ver no Google", aoTocar = abre) else Botao("Ver no Google", abre, Modifier.weight(1f), icone = Icone.arrowSquareOut) }
            }
        }
    }
}
internal fun opcoesDeAviso(agora: Int?, diaInteiro: Boolean): List<Int?> = (if (diaInteiro) listOf(null, 1440, 10080) else listOf(null, 0, 10, 30, 60, 1440)).let { if (agora in it) it else (it + agora).sortedBy { x -> x ?: -1 } }

/** Abre o compromisso numa folha que sai da linha dele. lugares: para voltar à linha de agora. */
internal fun Casca.abrirEvento(viva: AgendaViva, id: String, dia: String, de: DeOnde?, linhaAgora: () -> DeOnde? = { de }) {
    var form: FormAgenda? = null; val c = this
    folhaQueSai("Compromisso", de, linhaAgora, aoFechar = { form?.let { guardaSolto(viva, it) } }) { q, titulo, resto ->
        val m = aMesa(); val e = m.achar(id, dia); var ultimo by remember { mutableStateOf(e) }; if (e != null) ultimo = e; var editando by remember { mutableStateOf(false) }
        LaunchedEffect(e == null) { if (e == null && !editando) { q.semVolta = true; q.f.fechar(); if (ultimo == null) c.aviso("Este compromisso não está mais na agenda.") } }
        val x = ultimo ?: return@folhaQueSai
        AnimatedContent(editando, Modifier.fillMaxWidth(), { fadeIn(some(200)) togetherWith fadeOut(some(90)) using SizeTransform(false) { _, _ -> muda(280) } }, label = "editar") { ed ->
            if (ed) form?.let { f -> Formulario(m, f, Modifier) { q.semVolta = true; f.salvo = true; q.f.fechar() } } else Detalhe(m, x, titulo, resto, { form = FormAgenda.de(m, x); q.semVolta = true; editando = true }) { q.semVolta = true; q.f.fechar() }
        }
    }
}
/** Saiu do formulário sem salvar: nada se perde, um toque devolve. */
internal fun Casca.guardaSolto(viva: AgendaViva, f: FormAgenda) { if (!f.salvo && f.mudou()) aviso("Não ficou salvo", "Voltar") { abrirForm(viva, f) } }

/** Formulário numa folha: compromisso ou lembrete, novo ou de antes. */
internal fun Casca.abrirForm(viva: AgendaViva, f: FormAgenda, balao: Boolean = false, de: Origem? = null, aoFechar: () -> Unit = {}) { f.salvo = false; folha(if (f.novo) "Novo" else "Editar", if (balao) NoPc.BALAO else NoPc.JANELA, de, larguraPc = 400.dp, aoFechar = { aoFechar(); guardaSolto(viva, f) }) { h -> val m = aMesa(); Formulario(m, f) { f.salvo = true; h.fechar() } } }

/** Repetição: só este, este e os próximos ou todos. Sem repetição, vai direto. mudaRegra: ele trocou a própria repetição, e "só este dia" não faz sentido. comDia: muda dia ou hora. */
internal fun Casca.quaisDias(m: Mesa, e: Evento, verbo: String, comDia: Boolean = true, mudaRegra: Boolean = false, desistiu: () -> Unit = {}, f: (Alcance) -> Unit) {
    if (e.serie.isEmpty()) return f(Alcance.ESTE); var foi = false; val fora = e.repete?.f == "outra" && comDia
    folha("Repetição", larguraPc = 420.dp, aoFechar = { if (!foi) desistiu() }) { h ->
        T("${if (verbo == "apagar") "Apagar" else "Mudar"} quais dias?", estilo = Letra.t1); T("${e.titulo}. ${repeteFalado(e.repete, e.original.take(10).ifEmpty { e.diaInicio })}.", Modifier.padding(top = 6.dp, bottom = 14.dp), cor = Cor.t2)
        for ((a, nome) in listOf(Alcance.ESTE to "Só este dia", Alcance.SEGUINTES to "Este e os próximos", Alcance.TODOS to "Todas as vezes")) { if (a == Alcance.ESTE && mudaRegra || a != Alcance.ESTE && fora) continue
            LinhaLista(nome, fim = { if (a == Alcance.ESTE) S(curtaDe(e.dia, m.hoje)); Ic(Icone.caretRight, 18.dp, Cor.t2) }) { foi = true; h.fechar(); f(a) } }
        if (fora) S("Esta repetição foi feita em outro fuso. Para mudar todas de uma vez, use o Google Agenda.", Modifier.padding(top = 8.dp))
    }
}
internal fun Casca.avisarConvidados(e: Evento, f: (Boolean?) -> Unit) { if (e.convidados == 0 || e.agenda == AGENDA_APP) return f(null)
    folha("Convidados", larguraPc = 420.dp) { h -> T(if (e.convidados > 1) "Avisar os ${e.convidados} convidados?" else "Avisar quem foi convidado?", estilo = Letra.t1); T("O Google manda o e-mail.", Modifier.padding(top = 6.dp, bottom = 20.dp), cor = Cor.t2); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Botao("Avisar", { h.fechar(); f(true) }, Modifier.weight(1f), Tom.PRINCIPAL); Botao("Sem avisar", { h.fechar(); f(false) }, Modifier.weight(1f)) } } }
/** Apaga já, com volta. Só pergunta quando há o que escolher: repetição ou convidado a avisar. */
internal fun Casca.pedeApagar(m: Mesa, e: Evento, sair: () -> Unit) = quaisDias(m, e, "apagar", false) { al -> avisarConvidados(e) { av -> sair(); val f = m.viva.apagar(e, al, av); aviso((if (al == Alcance.TODOS) "Repetição apagada" else "Compromisso apagado") + if (av == true) ", com e-mail aos convidados" else "", ms = 6000, desfazer = f.volta) } }

/** Entrar no Google: o navegador abre e, na volta, a agenda aparece. */
internal fun Casca.conectarGoogle() { folha("Entrar no Google", larguraPc = 420.dp) { h -> val ctx = LocalContext.current; val mv = LocalMv.current
    T("Entrar no Google", estilo = Letra.t1); T("Abre o navegador na página do Google. Na volta, a agenda já aparece aqui.", Modifier.padding(top = 8.dp, bottom = 6.dp)); T("O app vê e muda os seus compromissos. Nada mais da conta.", Modifier.padding(bottom = 22.dp), cor = Cor.t2)
    Botao("Abrir o Google", { h.fechar(); if (!abrirLogin(ctx, mv)) aviso("Este aparelho não tem navegador para conectar.") }, Modifier.fillMaxWidth(), Tom.PRINCIPAL) } }

/** O que falta para a agenda do Google estar em dia: a linha em cima da caixa. */
@Composable internal fun linhaDoGoogle(m: Mesa): LinhaCaixa? {
    val c = LocalCasca.current; val e = rememberCoroutineScope(); val v = vibrador(); val mv = LocalMv.current; var semLista by remember { mutableStateOf(!mv.prefs.getBoolean("novo.agenda.lista", false)) }
    val tenta: () -> Unit = { e.launch { v(if (m.viva.atualizarAgora()) Vibra.LEVE else Vibra.ERRO) } }; val girando = m.viva.buscando
    return when { m.semRede -> LinhaCaixa("Sem conexão", if (girando) "Tentando" else "Tentar", acao = tenta)
        m.s.conexao == ConexaoAgenda.FALHOU -> LinhaCaixa("O Google Agenda não respondeu", if (girando) "Tentando" else "Tentar", acao = tenta)
        m.nunca -> LinhaCaixa("Ver também o Google Agenda?", "Conectar") { c.conectarGoogle() }
        m.s.conexao == ConexaoAgenda.CONECTAR -> LinhaCaixa("A conta do Google saiu", "Entrar", true) { c.conectarGoogle() }
        m.s.faltaPermissao && semLista && m.s.conexao == ConexaoAgenda.OK -> LinhaCaixa("Só a agenda principal aparece", "Entrar", fechar = { semLista = false; mv.prefs.edit().putBoolean("novo.agenda.lista", true).apply() }) { c.conectarGoogle() }
        else -> null }
}

/** Agendas: mostrar, esconder, atualizar, conectar. */
internal fun Casca.abrirAgendas() { folha("Agendas", larguraPc = 440.dp) { h -> val m = aMesa(); val e = rememberCoroutineScope(); val v = vibrador(); val on = m.s.conexao != ConexaoAgenda.CONECTAR
    T("Agendas", Modifier.padding(bottom = 8.dp), Letra.t1); ListaDeAgendas(m)
    var agora by remember { mutableLongStateOf(System.currentTimeMillis()) }; LaunchedEffect(Unit) { while (true) { delay(20_000); agora = System.currentTimeMillis() } }; val quando = m.viva.atualizadaEm; LaunchedEffect(quando) { agora = System.currentTimeMillis() }
    val como = when { m.viva.buscando -> "Atualizando"; m.nunca -> "Não ligado"; !on -> "Pede para entrar de novo"; m.semRede -> "Sem conexão. Mostrando o que já tinha"; m.s.conexao == ConexaoAgenda.FALHOU -> "Não respondeu"; m.s.faltaPermissao -> "Só a principal. Entre de novo para ver as outras"; quando == 0L -> "Ligado"; agora - quando < 60_000 -> "Atualizado agora"; else -> "Atualizado há ${(agora - quando) / 60_000} min" }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 60.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T("Google Agenda"); S(como) }
        if (!on || m.s.faltaPermissao) Botao(if (m.nunca) "Conectar" else "Entrar", { conectarGoogle() }, tom = Tom.PRINCIPAL) else if (m.viva.buscando) Box(Modifier.size(92.dp, 48.dp), Alignment.Center) { Gira(20.dp) } else Botao("Atualizar", { e.launch { v(if (m.viva.atualizarAgora()) Vibra.LEVE else Vibra.ERRO) } }) }
} }
@Composable internal fun ListaDeAgendas(m: Mesa, compacta: Boolean = false) { val pc = LocalCasca.current.noPc
    for (a in m.s.agendas + SO_NO_APP) key(a.id) { val on = a.id !in m.ajustes.ocultas; Row(Modifier.fillMaxWidth().heightIn(min = if (compacta) 44.dp else if (pc) 52.dp else 60.dp), verticalAlignment = Alignment.CenterVertically) { PontoDeCor(m.cor(a.id), modifier = Modifier.padding(start = 2.dp, end = if (compacta) 14.dp else 16.dp)); Column(Modifier.weight(1f)) { T(m.nome(a.id), linhas = 1); if (!compacta) S(if (a.id == AGENDA_APP) a.conta else a.conta.ifEmpty { if (a.principal) a.nome else if (a.feriados) "só leitura" else if (!a.escreve) "só leitura" else a.nome }, linhas = 1) }; Interruptor(on, "Mostrar ${m.nome(a.id)}") { m.viva.mostrar(a.id, it) } } } }

/** Próximas duas semanas, sem o que se repete. */
@Composable internal fun DuasSemanas(m: Mesa, abrir: (Evento) -> Unit) {
    val l = remember(m) { AgendaRegras.importantes(m.porDia.filterKeys { it > somaDias(m.hoje, -29) && it < somaDias(m.hoje, 29) }.values.flatten().filter { it.repete == null && !it.repetido }, data(m.hoje)!!) }
    if (l.isEmpty()) T("Nada fora da rotina.", Modifier.padding(top = 8.dp), cor = Cor.t2)
    for ((d, es) in l.groupBy { it.evento.dia }) { S(if (d == somaDias(m.hoje, 1)) "Amanhã" else curtaDe(d, m.hoje), Modifier.padding(top = 18.dp, bottom = 2.dp), estilo = Letra.sForte)
        for (x in es) { val e = x.evento; Row(Modifier.fillMaxWidth().toqueLinha { abrir(e) }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.width(colunaDaHora())) { if (!e.noAlto) T(e.hora, cor = Cor.t2, linhas = 1); if (e.agenda != m.padraoPrincipal()) PontoDeCor(m.cor(e.agenda), 8.dp, Modifier.align(Alignment.CenterEnd).padding(end = 8.dp)) }; T(e.titulo, Modifier.weight(1f).padding(vertical = 4.dp), linhas = 2); if (e.diaFim > e.dia) S("até ${sem3(e.diaFim)}, ${diaDe(e.diaFim)}", Modifier.padding(start = 10.dp), linhas = 1) } } }
}
internal fun Casca.abrirDuasSemanas(abrir: (Evento) -> Unit) { folha("Próximas duas semanas", larguraPc = 440.dp) { h -> val m = aMesa(); T("Próximas duas semanas", estilo = Letra.t1); S("Sem o que se repete."); DuasSemanas(m) { h.fechar(); abrir(it) } } }

/** Ir para uma data: o mês; "Outro mês ou ano" mostra os doze do ano. */
internal fun Casca.irParaData(d: String, vai: (String) -> Unit) { folha("Ir para uma data", larguraPc = 400.dp) { h -> val hoje = hojeAgora().iso; var ano by remember { mutableStateOf(false) }; var y by remember { mutableIntStateOf(d.take(4).toInt()) }; var m by remember { mutableStateOf(d) }
    Paginas(ano, { if (it) 1 else 0 }) { a -> if (a) {
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) { BotaoIcone(Icone.caretLeft, "Ano anterior", tamanho = 20.dp) { y-- }; T("$y", Modifier.weight(1f), Letra.t1, alinhar = androidx.compose.ui.text.style.TextAlign.Center); BotaoIcone(Icone.caretRight, "Próximo ano", tamanho = 20.dp) { y++ } }
        for (l in MESES.chunked(3)) Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) { for (n in l) { val k = "$y-%02d-01".format(MESES.indexOf(n) + 1); val on = k.take(7) == m.take(7); Box(Modifier.weight(1f).toque("$n de $y") { m = k; ano = false }.height(52.dp).background(if (on) Cor.tx else Cor.bu, CircleShape).then(if (!on && k.take(7) == hoje.take(7)) Modifier.border(1.75.dp, Cor.t2, CircleShape) else Modifier), Alignment.Center) { T(n.take(3), estilo = if (on) Letra.forte else Letra.texto, cor = if (on) Cor.bg else Cor.tx) } } }
    } else { MesPequeno(m, hoje, aoMes = { m = it }) { h.fechar(); vai(it) }; Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(8.dp)) { Botao("Outro mês ou ano", { y = m.take(4).toInt(); ano = true }, Modifier.weight(1f)); Botao("Hoje", { h.fechar(); vai(hoje) }, Modifier.weight(.6f)) } } }
} }
