package app.minhavida.novo.controle

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import app.minhavida.dados.Conversas
import app.minhavida.novo.base.*
import app.minhavida.novo.chat.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject

/* O Controle no celular: uma linha por assunto; a linha vira a tela; o ajuste abre em folha; a caixa de baixo muda de função em cada tela. */

@Composable private fun TituloVivo(texto: String) = Row(Modifier.fillMaxWidth().padding(top = 6.dp, start = if (LocalCasca.current.noPc) 0.dp else 52.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) { Rola(texto, Modifier.weight(1f).semantics { heading() }, Letra.al, linhas = 2) }
private fun LazyListScope.secao(nome: String, id: String = nome, topo: Dp = 26.dp, direita: (@Composable () -> Unit)? = null, conteudo: @Composable ColumnScope.() -> Unit) = item(id, "secao") { Column(Modifier.padding(top = topo)) { Row(Modifier.padding(bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) { T(nome, Modifier.weight(1f).semantics { heading() }, Letra.t1); direita?.invoke() }; conteudo() } }
private fun LazyListScope.ajustes(k: EstadoDoControle, vararg ids: String) = items(ids.toList(), { it }, { "ajuste" }) { LinhaAj(k, it) }
private fun LazyListScope.titulo(texto: String) = item("t:$texto", "titulo") { T(texto, Modifier.padding(top = 26.dp, bottom = 2.dp).semantics { heading() }, Letra.t1) }
private fun LazyListScope.rede(k: EstadoDoControle) = item("rede", "rede") { SemMudar(k, Modifier.padding(top = 8.dp)) }

/* ---------- busca no lugar da página ---------- */
/** Com duas letras ou mais na caixa, a página vira o resultado. Muda ali mesmo. */
@Composable private fun ComBusca(t: TelaViva, k: EstadoDoControle, caixa: Caixa, pagina: @Composable () -> Unit) { val c = t.casca; val q by remember { derivedStateOf { t.escrito.text.toString().trim() } }; val busca by remember { derivedStateOf { BuscaDeAjuste(k.todos().filter { it.id != "skills.disabled" }) } }; val nada = q.length < 2
    val achados = if (nada) emptyList() else busca.acha(q); t.AoVoltar(!nada) { t.escreve(""); true }; LaunchedEffect(nada) { if (!nada && k.chaves.isEmpty()) k.lerChaves() }
    t.UsaCaixa(Caixa(caixa.texto, { achados.firstOrNull()?.let { c.abrirAjuste(k, it.id) }; false }, botoes = caixa.botoes, iconeEnviar = Icone.arrowRight))
    if (nada) pagina() else { val ch = remember(q, k.chaves) { val n = norm(q); k.chaves.filter { it.ajuste.isEmpty() && n in it.busca }.take(8) }
        Pagina("Buscar") { item("topo") { Spacer(Modifier.height(10.dp)) }; items(achados, { it.id }, { "ajuste" }) { a -> LinhaAj(k, a.id, animado(), apoio = nomeDoAssunto(a.area)) }
            if (ch.isNotEmpty()) { titulo("Sem tela própria"); items(ch, { "c:" + it.chave }, { "chave" }) { LinhaTecnica(k, Tecnica("", it, it.busca), animado()) } }
            if (achados.isEmpty() && ch.isEmpty()) item("vazio") { Vazio("Nenhum ajuste com esse nome.", "Tente o que ele faz: “senha”, “resumo”, “quantos agentes”.", Modifier.padding(top = 12.dp)) }
            item("pede") { Column(Modifier.padding(top = 20.dp)) { S("Pedir para a Rami", estilo = Letra.sForte); Row(Modifier.fillMaxWidth().linha { t.escreve(""); c.pedeARami(q) }.heightIn(min = 56.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Ic(Icone.chatCircle, 22.dp, Cor.t2); T("“$q”", linhas = 2) } } } } } }

/* ---------- visão geral ---------- */
@Composable internal fun Geral(t: TelaViva) { val k = controle(); val c = t.casca; val hoje = hojeAgora(); val v = vibrador(); Leitura(k); VigiaDoReinicio(k); LaunchedEffect(k) { delay(400); k.lerSeVelho("saude", "conexoes", "skills", "memoria", "agendadas") }
    val pausado = k.pausa > 0; val r by remember(hoje) { derivedStateOf { resumo(k, hoje) } }
    ComBusca(t, k, Caixa("O que quer mudar?", botoes = listOf(BotaoCaixa(if (pausado) Icone.play else Icone.pause, if (pausado) "Soltar a pausa" else "Pausar tudo") { v(if (pausado) Vibra.PRONTO else Vibra.MEDIO); k.pausar(c, !pausado) }))) {
        Pagina { item("titulo", "titulo") { TituloVivo(r.first) }; item("resumo") { Rola(r.second, Modifier.padding(top = 8.dp, bottom = 16.dp), cor = Cor.t2, linhas = 3) }
            for (p in k.pedidos) item("p:" + p.id, "pedido") { PedidoDeAjuste(k, p, animado()) }
            if (!k.temAjustes) item("falta") { Falta(k, 8, 50.dp) } else ASSUNTOS.drop(1).forEachIndexed { i, a -> if (a == null) { if (i > 0) item("v$i", "vao") { Spacer(Modifier.height(10.dp)) } } else item(a.id, "assunto") { LinhaDoAssunto(k, a) } } } } }
@Composable private fun LinhaDoAssunto(k: EstadoDoControle, a: Assunto) { val hoje = hojeAgora(); val x by remember(a.id, hoje) { derivedStateOf { agora(k, a.id, hoje) } }; val total by remember(a.id) { derivedStateOf { if (a.id == "avancado") k.grupos.sumOf { it.second }.let { if (it > 0) "$it" else "" } else "" } }
    Row(Modifier.fillMaxWidth().abre("controle/${a.id}", fora = 14.dp).heightIn(min = 50.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Ic(a.icone, 22.dp); T(a.nome, Modifier.weight(1f), linhas = 1); Rola(x.first.ifEmpty { total }, Modifier.widthIn(max = 150.dp), if (x.second) Letra.sForte else Letra.s, if (x.second) Cor.ac else Cor.t2, fim = true) } }
/** A Rami pediu para mudar um ajuste e espera a resposta. */
@Composable internal fun PedidoDeAjuste(k: EstadoDoControle, p: JsonObject, modifier: Modifier = Modifier) { val c = LocalCasca.current; Cartao(modifier.padding(bottom = 14.dp)) { S("A Rami quer mudar um ajuste"); T(p.txt("nome").ifEmpty { k.aj(p.txt("ajuste"))?.nome.orEmpty() }, estilo = Letra.t1); Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { T(p.txt("de"), cor = Cor.t2); Ic(Icone.arrowRight, 15.dp, Cor.t2); T(p.txt("para"), estilo = Letra.forte) }; p.txt("porque").ifEmpty { null }?.let { S(it, Modifier.padding(top = 4.dp)) }
    Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(6.dp)) { Botao("Pode", { k.responder(c, p.id, true) }, tom = Tom.PRINCIPAL); Botao("Deixa assim", { k.responder(c, p.id, false) }, tom = Tom.TEXTO) } } }

/* ---------- modelos, permissões, ferramentas ---------- */
@Composable internal fun Modelos(t: TelaViva) { val k = controle(); Leitura(k, "modelos"); ComBusca(t, k, Caixa("Buscar ajuste")) { Pagina("Modelos e raciocínio") { rede(k); if (!k.temAjustes) item("falta") { Falta(k) } else { ajustes(k, "rami.modelo", "rami.raciocinio", "agentes.modelo", "agentes.raciocinio"); titulo("Se falhar"); ajustes(k, "fallback_providers"); titulo("Os outros"); ajustes(k, "delegation.model", "model.default", "agent.reasoning_effort"); titulo("Tarefas de apoio"); ajustes(k, *AUXILIARES.toTypedArray()) } } } }
/** O teste espera ele parar de escrever: cada um chama o Hermes. */
@Composable internal fun veredito(k: EstadoDoControle, texto: String, espera: Long = 550): Veredito? { var r by remember { mutableStateOf<Pair<String, Veredito?>?>(null) }; val pode = k.aj("approvals.cron_mode")?.ligado == true; LaunchedEffect(texto) { if (texto.length < 2) { r = null; return@LaunchedEffect }; delay(espera); r = texto to runCatching { lerVeredito(k.chamar("POST", "/testar", objeto("comando" to texto)), pode) }.getOrNull() }; return r?.takeIf { texto.length > 1 }?.second }
@Composable internal fun ColumnScope.OQueAconteceria(k: EstadoDoControle, comando: String, r: Veredito, feito: () -> Unit = {}) { val c = LocalCasca.current; Rola(r.titulo, estilo = Letra.t1, linhas = 2); Column(Modifier.padding(top = 10.dp)) { Fato("Regra", r.regra); Fato("Em YOLO", r.yolo); Fato("Agendada", r.agendada) }; S("Vale para o Hermes. O que está em Sempre pede continua pedindo.", Modifier.padding(top = 6.dp))
    fun junta(id: String) { feito(); val a = k.aj(id) ?: return; if (comando in a.itens) c.aviso("Já está em ${a.nome}.") else k.mudar(c, id, kotlinx.serialization.json.JsonArray((a.itens + comando).map { kotlinx.serialization.json.JsonPrimitive(it) })) }
    Row(Modifier.padding(top = 18.dp), Arrangement.spacedBy(8.dp)) { Acao("Liberar sempre") { junta("command_allowlist") }; Acao("Nunca deixar") { junta("approvals.deny") } } }
@Composable internal fun Permissoes(t: TelaViva) { val k = controle(); val c = t.casca; Leitura(k, "permissoes")
    t.UsaCaixa(Caixa("Testar um comando", { x -> c.janela("Testar") { f -> val r = veredito(k, x, 0); S("Nada rodou. $x", Modifier.padding(bottom = 4.dp), linhas = 3); if (r == null) Row(Modifier.heightIn(min = 64.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Gira(24.dp); T("Perguntando ao Hermes") } else OQueAconteceria(k, x, r) { f.fechar() } }; true }, previa = { x -> val r = veredito(k, x.trim()); Column(Modifier.fillMaxWidth().padding(start = 20.dp, top = 16.dp, end = 20.dp)) { Rola(r?.titulo ?: "Testando", estilo = Letra.forte); S(if (r == null) "Nada roda" else "${r.regra}. Nada roda", Modifier.padding(bottom = 2.dp), linhas = 1) } }, iconeEnviar = Icone.arrowRight))
    Pagina("Permissões e regras") { rede(k); if (!k.temAjustes) item("falta") { Falta(k) } else { item("modo") { ModoDeNascenca(k) }; titulo("As três listas"); ajustes(k, "regras.sempre", "command_allowlist", "approvals.deny"); titulo("Sem você por perto"); ajustes(k, "approvals.cron_mode", "approvals.timeout", "approvals.mode"); titulo("Quem mexe nos ajustes"); ajustes(k, "controle.rami"); titulo("Sigilo"); ajustes(k, "security.redact_secrets", "security.website_blocklist") } } }
@Composable private fun ModoDeNascenca(k: EstadoDoControle) { val a = k.aj("conversa.modo") ?: return; val c = LocalCasca.current; Column(Modifier.padding(top = 14.dp)) { T("Conversa nova começa em", Modifier.padding(bottom = 8.dp), Letra.forte); if (a.muda) Abas(a.opcoes.map { it.nome }, a.opcoes.indexOfFirst { it.v == a.valor }.coerceAtLeast(0)) { k.mudar(c, a.id, a.opcoes[it].v) } } }

/** Ligadas primeiro. A linha atravessa para o outro grupo depois que o interruptor termina. */
internal class Ferramentas(val on: List<Ajuste>, val off: List<Ajuste>)
@Composable internal fun ferramentas(k: EstadoDoControle, q: String): Ferramentas { val l by remember { derivedStateOf { k.ids("ferramentas").filter { it.startsWith("fer.") }.mapNotNull { k.aj(it) } } }; val n = norm(q.trim()); val certo = l.associate { it.id to it.ligado }; var vista by remember { mutableStateOf(certo) }; LaunchedEffect(certo) { if (vista != certo) { if (vista.keys == certo.keys) delay(170); vista = certo } }
    val f = if (n.isEmpty()) l else l.filter { norm(it.nome + " " + it.tecnico + " " + it.descr).contains(n) }; return Ferramentas(f.filter { vista[it.id] ?: it.ligado }, f.filter { !(vista[it.id] ?: it.ligado) }) }
@Composable internal fun LinhaDaFerramenta(k: EstadoDoControle, a: Ajuste, modifier: Modifier = Modifier) { val c = LocalCasca.current; val on by remember(a.id) { derivedStateOf { k.aoLado == a.id } }
    Row(modifier.fillMaxWidth().linha(on, 20.dp) { c.abrirAjuste(k, a.id) }.heightIn(min = 54.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Ic(ICONES[a.id.removePrefix("fer.")] ?: Icone.wrench, 22.dp, Cor.pl); Column(Modifier.weight(1f)) { T(a.nome, linhas = 1); AbreEFecha(a.espera != null) { S("na próxima mensagem") } }; if (a.semValor) S("sem leitura") else Interruptor(a.ligado, a.nome) { k.mudar(c, a.id, kotlinx.serialization.json.JsonPrimitive(it)) } } }
@Composable internal fun TelaFerramentas(t: TelaViva) { val k = controle(); Leitura(k, "ferramentas"); t.UsaCaixa(Caixa("Buscar ferramenta", simples = true)); val q by remember { derivedStateOf { t.escrito.text.toString() } }; val f = ferramentas(k, q)
    Pagina("Ferramentas") { item("quando") { T("Valem na próxima mensagem.", Modifier.padding(top = 8.dp, bottom = 14.dp), cor = Cor.t2) }; rede(k); if (!k.temAjustes) item("falta") { Falta(k, 8, 54.dp) } else {
        if (f.on.isNotEmpty()) item("on", "grupo") { T("Ligadas", animado().padding(bottom = 4.dp), Letra.t1) }; items(f.on, { it.id }, { "fer" }) { LinhaDaFerramenta(k, it, animado()) }
        if (f.off.isNotEmpty()) item("off", "grupo") { T("Desligadas", animado().padding(top = 26.dp, bottom = 4.dp), Letra.t1) }; items(f.off, { it.id }, { "fer" }) { LinhaDaFerramenta(k, it, animado()) }
        if (f.on.isEmpty() && f.off.isEmpty()) item("vazio") { Vazio("Nenhuma ferramenta com esse nome.") }; if (q.isBlank()) { item("como") { T("Como elas trabalham", animado().padding(top = 26.dp, bottom = 2.dp), Letra.t1) }; items(listOf("terminal.timeout", "terminal.backend", "browser.profile", "web.backend"), { it }, { "ajuste" }) { LinhaAj(k, it, animado()) } } } } }

/* ---------- skills ---------- */
@Composable internal fun Skills(t: TelaViva) { val k = controle(); val c = t.casca; Leitura(k, "skills", "memoria"); t.UsaAlto(BotaoAlto(Icone.plus, "Skill nova") { skillNova(k, c) }); var f by remember { mutableIntStateOf(0) }; val l = remember(k.parte("skills")) { lerSkills(k.parte("skills")) }; val vistas = l?.filter { f == 0 || it.sua == (f == 1) }; val pedidos = lerPedidos(k.parte("memoria")).filter { it.area == "skills" }
    Pagina("Skills") { rede(k); item("abas") { Abas(listOf("Todas", "Suas", "De fábrica"), f, Modifier.padding(top = 16.dp, bottom = 8.dp)) { f = it } }; for (p in pedidos) item("p:" + p.id) { Column(animado()) { MudancaPedida(k, p, c, "A Rami quer mudar ${bonito(p.skill)}.") } }
        if (vistas == null) item("falta") { Falta(k, 6) } else items(vistas, { it.nome }, { "skill" }) { s -> LinhaDaSkill(k, s, false, animado()) { c.ir("controle/skill", "nome" to s.nome) } }
        item("cuidar") { T("Cuidar delas", animado().padding(top = 26.dp, bottom = 2.dp), Letra.t1) }; ajustes(k, "skills.write_approval", "curator.interval_hours") } }
@Composable internal fun UmaSkill(t: TelaViva) { val k = controle(); val c = t.casca; val cs = Conversas.de(LocalContext.current); Leitura(k, "skills"); val s = remember(k.parte("skills")) { lerSkills(k.parte("skills"))?.find { it.nome == t.txt("nome") } }
    if (s == null) { if (k.parte("skills") != null) NaoExisteMais("Esta skill") else Pagina { item("falta") { Falta(k) } }; return }
    var compara by remember { mutableStateOf(false) }
    fun pede(x: String) = c.pedeARami("Mude a skill ${s.nome}: $x");
         val dit = ditadoNaCaixa(t, cs, remember { cs.aberta("controle-skill") }, ::pede); t.UsaCaixa(Caixa("Pedir uma mudança", { x -> pede(x); true }, mic = dit.mic, modo = dit.modo))
    t.UsaAlto(BotaoAlto(Icone.dotsThree, "Opções da skill") { c.folha("Opções da skill") { f -> Titulo(s.titulo); DadosDaSkill(k, s, false); if (k.temAntes(s)) LinhaIc("Ver o que mudou", Icone.clockCounterClockwise) { f.fechar(); compara = !compara }; LinhaIc("Escrever eu mesmo", Icone.pencilSimple) { f.fechar(); escreverSkill(k, c, s) } } })
    val ligada = s.nome !in k.aj("skills.disabled")?.itens.orEmpty(); Pagina { item("titulo", "titulo") { Box(Modifier.padding(end = 48.dp)) { TituloVivo(s.titulo) } }; item("uso") { T(s.descr, Modifier.padding(top = 8.dp, bottom = 10.dp), cor = Cor.t2) }; rede(k); item("liga") { Faixa(if (ligada) "Ligada" else "Desligada", ligada, modifier = Modifier.padding(bottom = 14.dp), nome = s.titulo) { ligarSkill(k, c, s, it) } }; item("texto") { TextoDaSkill(k, s, compara) } } }

/* ---------- memória, conexões ---------- */
@Composable internal fun Memoria(t: TelaViva) { val k = controle(); val c = t.casca; val cs = Conversas.de(LocalContext.current); Leitura(k, "memoria"); fun anota(x: String) = anotar(k, c, "voce", x);
     val dit = ditadoNaCaixa(t, cs, remember { cs.aberta("controle-memoria") }, ::anota); t.UsaCaixa(Caixa("Anotar", { x -> anota(x); true }, mic = dit.mic, modo = dit.modo))
    Pagina("Memória") { rede(k); if (k.parte("memoria") == null) item("falta") { Falta(k, 6) } else { item("pede") { PedidosDeMemoria(k, false) }; item("voce") { Box(Modifier.padding(top = 22.dp)) { Lembrancas(k, "voce") } }; item("trabalho") { Box(Modifier.padding(top = 26.dp)) { Lembrancas(k, "trabalho") } }; secao("Textos maiores") { TextosMaiores(k) } }
        titulo("Como ela lembra"); ajustes(k, "memory.memory_enabled", "memory.write_approval", "memory.memory_char_limit"); titulo("Conversa longa"); ajustes(k, "compression.enabled", "compression.threshold") } }
@Composable internal fun Conexoes(t: TelaViva) { val k = controle(); Leitura(k, "conexoes"); val l = remember(k.parte("conexoes")) { lerConexoes(k.parte("conexoes")) }
    Pagina("Conexões") { rede(k); if (l == null) item("falta") { Falta(k, 6) } else l.forEachIndexed { i, (nome, xs) -> secao(nome, topo = if (i == 0) 16.dp else 22.dp) { for (x in xs) key(x.nome) { LinhaDaConexao(k, x) } } }; item("nova") { Column(Modifier.padding(top = 14.dp)) { S("Programa novo se liga pela conversa: ele roda no seu computador, e a Rami confere antes.", Modifier.padding(bottom = 10.dp)); Acao("Pedir à Rami") { t.casca.pedeARami("Quero ligar um programa novo (servidor MCP). Me pergunte qual é e confira se é seguro antes de instalar.") } } } } }

/* ---------- agendadas, agentes ---------- */
@Composable internal fun Agendadas(t: TelaViva) { val k = controle(); val c = t.casca; val cs = Conversas.de(LocalContext.current); val v = vibrador(); Leitura(k, "agendadas"); val l = remember(k.parte("agendadas")) { lerAgendadas(k.parte("agendadas")) }?.let { x -> devagar(x) { it.id } }
    fun cria(x: String) { val e = entende(x); val d = e.dias; val h = e.hora; if (e.completo && d != null && h != null) { v(Vibra.PRONTO); agendar(k, c, e, Hora(d, h)) } else novaAgendada(k, c, x) }; val dit = ditadoNaCaixa(t, cs, remember { cs.aberta("controle-agendada") }, ::cria); t.UsaCaixa(Caixa("Agendar algo", { x -> cria(x); true }, previa = { PreviaDaAgendada(it) }, mic = dit.mic, modo = dit.modo))
    Pagina("Tarefas agendadas") { rede(k); item("topo") { Spacer(Modifier.height(14.dp)) }; if (l == null) item("falta") { Falta(k, 3, 74.dp) } else if (l.isEmpty()) item("vazio") { Vazio("Nada agendado.", "Escreva embaixo o que ela deve fazer e quando.") } else items(l, { it.id }, { "agendada" }) { LinhaDaAgendada(k, it, animado()) }
        item("todas") { T("Valem para todas", animado().padding(top = 26.dp, bottom = 2.dp), Letra.t1) }; ajustes(k, "cron.catch_up_missed", "cron.allow_agent_scheduling", "approvals.cron_mode"); if (k.parte("agendadas")?.get("relogios").lista() != null) secao("Do servidor") { Relogios(k) } } }
/** A lista de agentes é uma só, a do menu. Aqui ficam os limites. */
@Composable internal fun Agentes(t: TelaViva) { val k = controle(); Leitura(k, "saude", cada = 15_000); val n = k.parte("saude")?.get("saude").obj()?.get("trabalhando").obj()?.get("agentes").lista()?.size
    Pagina("Agentes") { rede(k); item("lista") { Linha("Ver os agentes", if (n == null) "Quem trabalha e o que já fez" else if (n == 0) "Ninguém trabalhando agora" else if (n == 1) "Um trabalhando agora" else "$n trabalhando agora", Modifier.padding(top = 10.dp)) { t.ir("chat/agentes") } }; titulo("Limites"); ajustes(k, *LIMITES.toTypedArray()) } }

/* ---------- saúde, histórico, avançado ---------- */
@Composable internal fun SaudeDoSistema(t: TelaViva) { val k = controle(); val hoje = hojeAgora(); Leitura(k, "saude", cada = 10_000); VigiaDoReinicio(k); val r by remember(hoje) { derivedStateOf { resumo(k, hoje) } }
    Pagina("Saúde do sistema") { item("resumo") { Rola(if (r.first == "Tudo funcionando.") r.second.substringBefore('.') + ", sem defeito." else "${r.first} ${r.second}", Modifier.padding(top = 8.dp, bottom = 16.dp), cor = Cor.t2, linhas = 3) }; rede(k); item("pausa") { CartaoDaPausa(k) }; secao("Reiniciar") { Reiniciar(k) }; secao("Computador") { Computador(k) }; secao("Cópia de segurança") { Copias(k) }; secao("Versão") { Versao(k) }; secao("Por dentro") { PorDentro(k) }; secao("Conversas e uso") { ConversasEUso(k) } } }
internal fun LazyListScope.historico(k: EstadoDoControle, l: List<Mudanca>, hoje: java.time.LocalDate, estreita: Boolean, q: String, semDia: Boolean = false) { val g = porDia(l, hoje); if (g.isEmpty()) item("vazio") { Vazio("Nada por aqui.", if (q.isBlank()) "Quando alguém mudar um ajuste, ele aparece aqui." else "Nenhuma mudança com “${q.trim()}”.", Modifier.padding(top = 8.dp)) }
    g.forEachIndexed { i, (dia, x) -> if (!semDia) item("d:$dia", "dia") { T(dia, animado().padding(top = if (i == 0) 0.dp else 26.dp, bottom = 4.dp).semantics { heading() }, Letra.t1) }; items(x, { it.chave }, { "mudanca" }) { LinhaHist(k, it, estreita, animado()) } }; if (k.histTem) item("mais") { LaunchedEffect(k.hist.size) { k.maisHist() }; Box(Modifier.height(60.dp)) } }
@Composable internal fun Historico(t: TelaViva) { val k = controle(); val hoje = hojeAgora(); Leitura(k, idade = 300); var f by remember { mutableIntStateOf(0) }; t.UsaCaixa(Caixa("Buscar mudança", simples = true)); val q by remember { derivedStateOf { t.escrito.text.toString() } }; val l = remember(k.hist, f, q) { filtrar(k.hist, f, q) }
    Pagina("Histórico") { rede(k); item("abas") { Abas(listOf("Tudo", "Você", "Rami"), f, Modifier.padding(top = 16.dp, bottom = 18.dp)) { f = it } }; if (k.lidoEm == 0L && k.hist.isEmpty()) item("falta") { Falta(k, 5, 84.dp) } else historico(k, l, hoje, true, q) } }
@Composable internal fun Avancado(t: TelaViva) { val k = controle(); Leitura(k); LaunchedEffect(k) { k.lerChaves() }; var f by remember { mutableStateOf(Quais.MUDADAS) }; t.UsaCaixa(Caixa("Nome simples ou técnico", simples = true)); val q by remember { derivedStateOf { t.escrito.text.toString() } }; val l = listaTecnica(k, f, "", q); val tres = listOf(Quais.MUDADAS, Quais.TODAS, Quais.REINICIO); val total = k.grupos.sumOf { it.second }
    Pagina("Avançado") { rede(k); item("abas") { Abas(listOf("Mudadas", if (total > 0) "Todas, $total" else "Todas", "Reinício"), tres.indexOf(f), Modifier.padding(top = 16.dp, bottom = 8.dp)) { f = tres[it] } }
        if (l == null || k.chaves.isEmpty() && f == Quais.TODAS) item("falta") { Falta(k, 6, 68.dp) } else if (l.isEmpty()) item("vazio") { Vazio(if (q.isBlank()) "Tudo no padrão." else "Nenhuma chave com esse nome.", modifier = Modifier.padding(top = 8.dp)) } else items(l, { it.id }, { if (it.aj.isEmpty()) "chave" else "nome" }) { LinhaTecnica(k, it) } } }
