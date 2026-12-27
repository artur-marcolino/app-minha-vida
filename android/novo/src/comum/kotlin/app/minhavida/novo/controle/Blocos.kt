package app.minhavida.novo.controle

import androidx.compose.animation.*
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.input.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.novo.chat.*
import app.minhavida.novo.pc.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*
import java.time.LocalDateTime

/* O miolo de cada assunto, para as duas versões. Quem arruma na tela é TelasCelular.kt e TelasPc.kt. */

/** Lê o centro e as partes enquanto a tela está à vista, e o centro de novo a cada 15 s: a Rami pode pedir ou mudar algo com ela aberta. cada: de quanto em quanto tempo, em ms. */
@Composable internal fun Leitura(k: EstadoDoControle, vararg qs: String, cada: Long = 0, idade: Long = 4000) { val vida = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(k, *qs) { vida.repeatOnLifecycle(Lifecycle.State.STARTED) { launch { if (System.currentTimeMillis() - k.lidoEm > idade) k.ler(); while (true) { delay(15_000); if (System.currentTimeMillis() - k.lidoEm > 4000) k.ler() } }; do { for (q in qs) k.lerParte(q); delay(cada) } while (cada > 0) } } }
/** Enquanto não há o que mostrar: linhas cinza, ou o que deu errado. */
@Composable internal fun Falta(k: EstadoDoControle, n: Int = 4, altura: Dp = 62.dp) { if (k.erro.isEmpty()) Demorando { Esqueleto(n, altura = altura) } else { val e = rememberCoroutineScope(); Recado(k.erro, "Tentar") { e.launch { k.ler() } } } }
/** Sem rede, ou com o Hermes parado, dá para olhar e não para mudar. */
@Composable internal fun SemMudar(k: EstadoDoControle, modifier: Modifier = Modifier) { val e = rememberCoroutineScope(); val hoje = hojeAgora(); val t = when { !k.temAjustes -> null; k.erro.isNotEmpty() -> "Sem conexão. Mostro o que valia ${quandoFoi(k.lidoEm, hoje)}."; k.hermesFora.isNotEmpty() -> "O Hermes não respondeu. Dá para olhar, não para mudar."; else -> null }
    AbreEFecha(t != null, modifier) { Recado(t ?: remember { "" }, "Tentar", Modifier.padding(vertical = 8.dp), true) { e.launch { k.ler() } } } }

/* ---------- listas que abrem e fecham em altura ---------- */
private class Vivo<X>(val ch: Any, var x: X, val e: MutableTransitionState<Boolean>)
private class Vivos<X> { var l: List<Vivo<X>> = emptyList(); var antes: List<X>? = null }
/** Linha que nasce abre a altura em 280 ms; a que sai fecha em 220. Na primeira vez, tudo já está no lugar. */
@Composable internal fun <X> Nasce(l: List<X>, chave: (X) -> Any, modifier: Modifier = Modifier, conteudo: @Composable (X) -> Unit) { val v = remember { Vivos<X>() }
    if (v.antes != l) { val primeira = v.antes == null; val velhos = v.l.associateBy { it.ch }; val novos = l.map { x -> val ch = chave(x); (velhos[ch] ?: Vivo(ch, x, MutableTransitionState(primeira))).also { it.x = x; it.e.targetState = true } }.toMutableList()
        val ha = novos.mapTo(HashSet()) { it.ch }; v.l.forEachIndexed { i, y -> if (y.ch !in ha && (y.e.currentState || !y.e.isIdle)) { y.e.targetState = false; val antes = v.l.subList(0, i).lastOrNull { it.ch in ha }; novos.add(if (antes == null) 0 else novos.indexOfFirst { it.ch == antes.ch } + 1, y) } }; v.l = novos; v.antes = l }
    Column(modifier) { for (y in v.l) key(y.ch) { AnimatedVisibility(y.e, enter = expandVertically(muda(280)) + fadeIn(some(220)), exit = shrinkVertically(muda()) + fadeOut(some(140))) { conteudo(y.x) } } } }
/** Muda o conteúdo já, e a ordem 170 ms depois: o interruptor termina antes de a linha andar. */
@Composable internal fun <X> devagar(l: List<X>, chave: (X) -> Any): List<X> { val ordem = l.map(chave); var vista by remember { mutableStateOf(ordem) }; LaunchedEffect(ordem) { if (vista != ordem) { if (vista.size == ordem.size) delay(170); vista = ordem } }
    if (vista == ordem || vista.size != ordem.size) return l; val m = l.associateBy(chave); return if (vista.all { it in m }) vista.map { m.getValue(it) } else l }

/* ---------- skills ---------- */
@Composable internal fun LinhaDaSkill(k: EstadoDoControle, s: Skill, on: Boolean, modifier: Modifier = Modifier, aoTocar: () -> Unit) { val ligada = s.nome !in k.aj("skills.disabled")?.itens.orEmpty()
    Row(modifier.fillMaxWidth().linha(on, 20.dp, aoTocar).heightIn(min = 62.dp).padding(vertical = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(s.titulo, cor = if (ligada) Cor.tx else Cor.t2, linhas = 1); S("${if (s.sua) "sua" else "de fábrica"}, ${usoDaSkill(s, hojeAgora())}", linhas = 1) }; if (!ligada) S("desligada") } }
internal fun ligarSkill(k: EstadoDoControle, c: Casca, s: Skill, sim: Boolean) { val l = k.aj("skills.disabled")?.itens.orEmpty(); k.mudar(c, "skills.disabled", JsonArray((if (sim) l - s.nome else (l - s.nome) + s.nome).map(::JsonPrimitive))) }
/** Ligada, fixa, dados e volta. */
@Composable internal fun DadosDaSkill(k: EstadoDoControle, s: Skill, chaves: Boolean = true) { val c = LocalCasca.current; val hoje = hojeAgora(); val ligada = s.nome !in k.aj("skills.disabled")?.itens.orEmpty(); var fixa by remember(s) { mutableStateOf(s.fixa) }
    if (chaves) Faixa(if (ligada) "Ligada" else "Desligada", ligada, "Vale na próxima conversa", nome = s.titulo) { ligarSkill(k, c, s, it) }
    if (s.sua) Faixa("Guardar para sempre", fixa, "A faxina não mexe nela", Modifier.padding(top = 8.dp), forte = false) { fixa = it; k.fazer(c, "POST", "/skills/${s.nome}/fixar", objeto("fixar" to it), "skills", falhou = { fixa = !it }) }
    Column(Modifier.padding(top = 14.dp)) { Fato("De quem", if (s.sua) "sua" else "de fábrica"); Fato("Uso", if (s.vezes == 0) "nunca" else "${s.vezes} vezes" + if (s.uso > 0) ", ${quandoCurto(s.uso, hoje)}" else ""); if (s.mudou > 0) Fato("Mudou", quandoFoi(s.mudou, hoje)); Fato("Nome técnico", s.nome) }
    val volta by remember(s.nome) { derivedStateOf { k.hist.firstOrNull { it.tipo == "skill" && it.nome == "Skill ${s.nome}" && !it.volta && !it.desfeita }?.takeIf { it.desfaz } } }; volta?.let { h -> Acao("Voltar à versão anterior", modifier = Modifier.padding(top = 16.dp)) { k.desfazer(c, h.n) } }
}
/** O texto da skill, do jeito que ela lê. O que a Rami quer mudar aparece embaixo, à espera dele. */
@Composable internal fun TextoDaSkill(k: EstadoDoControle, s: Skill, compara: Boolean = false) { val q = "skills/${s.nome}"; LaunchedEffect(s.nome) { k.lerParte(q) }; val t = k.parte(q)?.get("skill").obj()?.txt("texto"); val c = LocalCasca.current
    val antes = k.parte(q)?.get("skill").obj()?.txt("antes").orEmpty(); val mudou = remember(t, antes, compara) { if (compara && t != null && antes.isNotEmpty()) oQueMudou(antes, t) else null }
    if (t == null) Falta(k, 5, 40.dp) else if (mudou == null) TextoFormatado(t.trim(), Modifier.fillMaxWidth()) else Column(Modifier.fillMaxWidth()) { for ((x, y) in mudou) when (x) { Linha3.IGUAL -> TextoFormatado(y, Modifier.fillMaxWidth()); Linha3.NOVA -> Nova { TextoFormatado(y, Modifier.fillMaxWidth()) }; Linha3.SAIU -> T(y, Modifier.padding(vertical = 4.dp), Letra.texto.copy(textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough), Cor.t2) } }
    for (p in lerPedidos(k.parte("memoria")).filter { it.area == "skills" && it.skill == s.nome }) MudancaPedida(k, p, c) }
internal fun EstadoDoControle.temAntes(s: Skill) = !parte("skills/${s.nome}")?.get("skill").obj()?.txt("antes").isNullOrEmpty()
/** Linha que ela escreveu: fundo rosa claro. */
@Composable private fun Nova(conteudo: @Composable () -> Unit) { val ac = Cor.ac; val bg = Cor.bg; Box(Modifier.surge().fillMaxWidth().drawBehind { val f = 10.dp.toPx(); drawRoundRect(Cor.mistura(ac, bg, .13f), androidx.compose.ui.geometry.Offset(-f, 0f), androidx.compose.ui.geometry.Size(size.width + 2 * f, size.height), CornerRadius(14.dp.toPx())) }.padding(vertical = 6.dp)) { conteudo() } }
/** Skill nova nasce pela conversa: o texto dela vira ordem para a Rami, e quem confere é ela, com ele. */
internal fun skillNova(k: EstadoDoControle, c: Casca) = c.janela("Skill nova", 520.dp) { f -> val campo = rememberTextFieldState(); val foco = remember { androidx.compose.ui.focus.FocusRequester() }; LaunchedEffect(Unit) { delay(60); runCatching { foco.requestFocus() } }; val vazio by remember { derivedStateOf { campo.text.isBlank() } }
    Titulo("Skill nova"); T("O texto de uma skill vira ordem para a Rami. Ela escreve ou procura uma pronta, confere e mostra a você antes de guardar.", Modifier.padding(bottom = 14.dp), cor = Cor.t2); Campo(campo, "O que ela deve saber fazer?", linhas = 6, foco = foco); Botao("Pedir à Rami", { f.fechar(); c.pedeARami("Quero uma skill nova: ${campo.text.toString().trim()}. Escreva ou procure uma pronta, confira se é segura e me mostre o texto antes de guardar.") }, Modifier.padding(top = 14.dp), Tom.PRINCIPAL, ligado = !vazio) }
@Composable internal fun MudancaPedida(k: EstadoDoControle, p: PedidoDela, c: Casca, titulo: String = "A Rami quer mudar esta skill.") { val ac = Cor.ac; val bg = Cor.bg
    Cartao(Modifier.padding(top = 20.dp)) { T(titulo, estilo = Letra.t1); for (x in p.tira) T(x, Modifier.padding(top = 8.dp), Letra.texto.copy(textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough), Cor.t2, 12)
        for (x in p.poe) Box(Modifier.padding(top = 8.dp).fillMaxWidth().drawBehind { drawRoundRect(Cor.mistura(ac, bg, .13f), cornerRadius = CornerRadius(14.dp.toPx())) }.padding(horizontal = 10.dp, vertical = 6.dp)) { T(x, linhas = 16) }
        Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(6.dp)) { Botao("Guardar", { responderPedido(k, c, p, true) }, tom = Tom.PRINCIPAL); Botao("Descartar", { responderPedido(k, c, p, false) }, tom = Tom.TEXTO) } } }
private fun JsonObject.mexeMemoria(f: (JsonObject) -> JsonObject) = com("memoria" to f(get("memoria").obj() ?: JsonObject(emptyMap())))
internal fun responderPedido(k: EstadoDoControle, c: Casca, p: PedidoDela, sim: Boolean) = k.fazer(c, "POST", "/memoria/pedidos/${p.area}/${p.id}", objeto("resposta" to if (sim) "sim" else "nao"), "memoria", { if (!sim) "Ela não vai guardar isso." else if (p.area == "memory") "Guardado. Vale na próxima conversa." else "A skill mudou. Vale na próxima conversa." }, { o -> o.mexeMemoria { m -> m.com("pedidos" to m["pedidos"].lista().orEmpty().filter { it.obj()?.id != p.id }) } }) { if (p.area == "skills") c.escopo.launch { k.lerParte("skills/${p.skill}"); k.lerParte("skills") } }
/** Escrever por conta própria. */
internal fun escreverSkill(k: EstadoDoControle, c: Casca, s: Skill) { val era = k.parte("skills/${s.nome}")?.get("skill").obj()?.txt("texto") ?: return; c.janela("Escrever", 680.dp) { f -> val campo = rememberTextFieldState(era.trim()); Titulo(s.titulo); S("Título com ##, item com hífen.", Modifier.padding(bottom = 10.dp)); Campo(campo, "Texto da skill", linhas = 14)
    Botao("Guardar", { val t = campo.text.toString().trim(); f.fechar(); if (t.isNotEmpty() && t != era.trim()) k.fazer(c, "PUT", "/skills/${s.nome}", objeto("texto" to t, "era" to era), "skills/${s.nome}", { "${s.titulo} mudou. Vale na próxima conversa." }) }, Modifier.padding(top = 14.dp), Tom.PRINCIPAL) } }

/* ---------- memória ---------- */
private val ONDE = mapOf("voce" to "O que ela sabe de você", "trabalho" to "O que ela sabe do trabalho")
@Composable internal fun PedidosDeMemoria(k: EstadoDoControle, larga: Boolean) { val c = LocalCasca.current; val l = lerPedidos(k.parte("memoria")).filter { it.area == "memory" }
    Nasce(l, { it.id }) { p -> val botoes: @Composable () -> Unit = { Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { Botao("Pode lembrar", { responderPedido(k, c, p, true) }, tom = Tom.PRINCIPAL); Botao("Não", { responderPedido(k, c, p, false) }, tom = Tom.TEXTO) } }; val texto = p.poe.joinToString("\n").ifEmpty { p.tira.joinToString("\n") { "Esquecer: $it" } }; val quer = if (p.poe.isEmpty()) "A Rami quer esquecer" else if (p.tira.isEmpty()) "A Rami quer lembrar" else "A Rami quer corrigir"
        Box(Modifier.padding(top = 10.dp, bottom = 14.dp)) { if (larga) Row(Modifier.fillMaxWidth().solta().padding(horizontal = 22.dp, vertical = 16.dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { S(quer); T(texto, estilo = Letra.t1) }; botoes() } else Cartao { S(quer); T(texto, Modifier.padding(bottom = 14.dp), Letra.t1); botoes() } } } }
internal fun anotar(k: EstadoDoControle, c: Casca, onde: String, texto: String) = k.fazer(c, "POST", "/memoria", objeto("onde" to onde, "acao" to "por", "texto" to texto), "memoria", { "Anotado. Vale na próxima conversa." }, { o -> o.mexeMemoria { m -> val g = m[onde].obj() ?: JsonObject(emptyMap()); m.com(onde to g.com("itens" to g["itens"].lista().orEmpty() + JsonPrimitive(texto))) } })
@Composable internal fun Lembrancas(k: EstadoDoControle, onde: String) { val g = remember(k.parte("memoria")) { lerGuardado(k.parte("memoria"), onde) }; val c = LocalCasca.current; val pc = LocalPc.current; var escreve by remember { mutableStateOf(false) }
    Column { Row(verticalAlignment = Alignment.CenterVertically) { T(if (onde == "voce") "De você" else "Do trabalho", Modifier.weight(1f).semantics { heading() }, Letra.t1); Rola("${g.cheio}% do espaço", estilo = Letra.s.coluna(), cor = Cor.t2, fim = true) }; Progresso(g.cheio / 100f, Modifier.padding(top = 12.dp, bottom = 8.dp), cor = if (g.cheio >= 90) Cor.ac else Cor.pl)
        if (g.itens.isEmpty()) T(if (onde == "voce") "Ainda nada sobre você." else "Ainda nada do trabalho.", Modifier.padding(vertical = 12.dp), cor = Cor.t2)
        Nasce(g.itens, { it }) { x -> Box(Modifier.fillMaxWidth().linha(canto = 20.dp) { corrigir(k, c, onde, x) }.heightIn(min = 52.dp).padding(vertical = 8.dp), Alignment.CenterStart) { T(x, linhas = 5) } }
        if (pc) { if (escreve) Juntar("Ela deve lembrar que…", Modifier.padding(vertical = 4.dp), Icone.check, true) { anotar(k, c, onde, it); escreve = false; true } else Row(Modifier.fillMaxWidth().linha(canto = 20.dp) { escreve = true }.heightIn(min = 54.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Ic(Icone.plus, 18.dp, Cor.t2); T("Anotar", cor = Cor.t2) } } } }
private fun corrigir(k: EstadoDoControle, c: Casca, onde: String, era: String) = c.janela("Anotação", 480.dp) { f -> val campo = rememberTextFieldState(era); Titulo("Anotação"); S(ONDE.getValue(onde), Modifier.padding(bottom = 10.dp)); Campo(campo, "Anotação", linhas = 8); S("Vale na próxima conversa.", Modifier.padding(top = 12.dp, bottom = 16.dp))
    fun faz(acao: String, texto: String?, aviso: String) { f.fechar(); k.fazer(c, "POST", "/memoria", objeto("onde" to onde, "acao" to acao, "era" to era, "texto" to texto), "memoria", { aviso }, { o -> o.mexeMemoria { m -> val g = m[onde].obj() ?: JsonObject(emptyMap()); m.com(onde to g.com("itens" to g["itens"].lista().orEmpty().mapNotNull { if (it != JsonPrimitive(era)) it else texto?.let(::JsonPrimitive) })) } }) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Botao("Guardar", { val t = campo.text.toString().trim(); if (t.isEmpty() || t == era) f.fechar() else faz("trocar", t, "Anotação corrigida.") }, tom = Tom.PRINCIPAL); Botao("Esquecer", { faz("tirar", null, "Ela esqueceu isso.") }, tom = Tom.TEXTO) } }
@Composable internal fun TextosMaiores(k: EstadoDoControle) { val l = remember(k.parte("memoria")) { lerTextos(k.parte("memoria")) }; val c = LocalCasca.current; val hoje = hojeAgora()
    Column { for (x in l) key(x.titulo) { Linha(x.nome, alto = 54.dp, fim = { S(quandoCurto(x.mudou, hoje)); Ic(Icone.caretRight, 16.dp, Cor.t2) }) { c.janela(x.nome, 680.dp) { f -> val campo = rememberTextFieldState(x.texto); Titulo(x.nome); S("Mudou ${quandoFoi(x.mudou, hoje)}", Modifier.padding(bottom = 12.dp)); Campo(campo, x.nome, linhas = 14); S("Vale na próxima conversa. A versão de antes fica guardada.", Modifier.padding(top = 12.dp, bottom = 16.dp))
        Botao("Guardar", { val t = campo.text.toString().trim(); f.fechar(); if (t.isNotEmpty() && t != x.texto) k.fazer(c, "PUT", if (x.titulo.startsWith("Perfil: ")) "/skills/perfil-${x.titulo.substringAfter(": ")}" else "/memoria/jeito", objeto("texto" to t, "era" to x.texto), "memoria", { "${x.nome}: guardado." }) }, tom = Tom.PRINCIPAL) } } } } }

/* ---------- conexões ---------- */
@Composable internal fun LinhaDaConexao(k: EstadoDoControle, x: Conexao, on: Boolean = false) { val c = LocalCasca.current
    Row(Modifier.fillMaxWidth().linha(on, 20.dp) { abrirConexao(k, c, x) }.heightIn(min = 62.dp).padding(vertical = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(x.titulo); Rola(x.estado, estilo = Letra.s, cor = if (x.falta) Cor.ac else Cor.t2) }; if (x.ligado != null) Interruptor(x.ligado, x.titulo) { ligarConexao(k, c, x, it) } else Ic(Icone.caretRight, 16.dp, Cor.t2) } }
private fun ligarConexao(k: EstadoDoControle, c: Casca, x: Conexao, sim: Boolean) = k.fazer(c, "POST", "/conexoes", objeto("grupo" to x.grupo, "nome" to x.nome, "ligar" to sim), "conexoes", { "${x.titulo} ${if (sim) "ligado" else "desligado"}." }, { o -> val m = o["conexoes"].obj() ?: JsonObject(emptyMap()); o.com("conexoes" to m.com(x.grupo to m[x.grupo].lista().orEmpty().map { y -> y.obj()?.let { if (it.txt("nome") == x.nome) it.com("ligado" to sim) else it } ?: y })) })
internal fun abrirConexao(k: EstadoDoControle, c: Casca, x0: Conexao) { if (c.noPc) k.aoLado = "cx:${x0.nome}"; c.janela(x0.titulo, lado = true, aoFechar = { if (k.aoLado == "cx:${x0.nome}") k.aoLado = "" }) { f -> val x = lerConexoes(k.parte("conexoes"))?.flatMap { it.second }?.find { it.grupo == x0.grupo && it.nome == x0.nome } ?: x0
    Titulo(x.titulo); T(x.descr, Modifier.padding(bottom = 14.dp), cor = Cor.t2)
    if (x.ligado != null) { Faixa(if (x.ligado) "Ligado" else "Desligado", x.ligado, nome = x.titulo) { ligarConexao(k, c, x, it) }; S("Não confirmei se vale sem reiniciar.", Modifier.padding(top = 12.dp)) }
    if (x.grupo == "chaves") { Chave(k, c, x); S("Depois de guardada, a chave não aparece mais em lugar nenhum. Nem aqui.", Modifier.padding(top = 10.dp)) }
    Column(Modifier.padding(top = 14.dp)) { Fato("Estado", x.estado); Fato("Nome técnico", x.tecnico) }
    if (x.grupo == "contas") { S("Entrar e sair acontece no computador, na página oficial. O app só vê se deu certo.", Modifier.padding(top = 8.dp, bottom = 14.dp)); Acao("Pedir à Rami") { f.fechar(); c.pedeARami("Preciso entrar de novo na conta ${x.titulo}. Me diga o que fazer.") } }
    if (x.grupo == "canais") S("Ligar outro app pede senha dele e reinício. É pelo computador.", Modifier.padding(top = 8.dp)) } }
@Composable private fun Chave(k: EstadoDoControle, c: Casca, x: Conexao) { val campo = rememberTextFieldState(); val vazio by remember { derivedStateOf { campo.text.isEmpty() } }; val dica = if (x.falta) "Colar a chave" else "Trocar a chave"; val tx = Cor.tx
    fun guarda() { val v = campo.text.toString().trim(); if (v.isEmpty()) return; campo.clearText(); k.fazer(c, "PUT", "/conexoes/chave", objeto("nome" to x.nome, "valor" to v), "conexoes", { "Chave guardada." }) }
    BasicSecureTextField(campo, Modifier.fillMaxWidth().semantics { contentDescription = dica }, textStyle = Letra.texto.copy(color = tx), cursorBrush = SolidColor(Cor.ac), keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(autoCorrectEnabled = false, keyboardType = androidx.compose.ui.text.input.KeyboardType.Password, imeAction = androidx.compose.ui.text.input.ImeAction.Done), onKeyboardAction = { guarda() }, decorator = { dentro -> Row(Modifier.background(Cor.bu, androidx.compose.foundation.shape.RoundedCornerShape(18.dp)).heightIn(min = 52.dp).padding(start = 18.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f), Alignment.CenterStart) { if (vazio) T(dica, cor = Cor.t2, linhas = 1); dentro() }; BotaoIcone(Icone.check, "Guardar", tamanho = 20.dp) { guarda() } } }) }

/* ---------- agendadas ---------- */
internal fun ligarAgendada(k: EstadoDoControle, c: Casca, g: Agendada, sim: Boolean) = k.fazer(c, "POST", "/agendadas/${g.id}/ligar", objeto("ligar" to sim), "agendadas", { if (sim) "${g.nome} ligada. A próxima é ${quandoSegue(g, LocalDateTime.now())}." else "${g.nome} pausada." }, { o -> o.com("agendadas" to o["agendadas"].lista().orEmpty().map { y -> y.obj()?.let { if (it.id == g.id) it.com("ligada" to sim) else it } ?: y }) })
@Composable internal fun LinhaDaAgendada(k: EstadoDoControle, g: Agendada, modifier: Modifier = Modifier) { val c = LocalCasca.current; val pc = LocalPc.current; val on by remember(g.id) { derivedStateOf { k.aoLado == "ag:${g.id}" } }; val roda = k.rodando == g.id
    Row(modifier.fillMaxWidth().linha(on, 20.dp) { abrirAgendada(k, c, g.id) }.heightIn(min = 74.dp).padding(vertical = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { if (pc) Ic(Icone.clock, 22.dp, Cor.pl); Column(Modifier.weight(1f)) { T(g.nome, cor = if (g.ligada) Cor.tx else Cor.t2, linhas = 2); Rola(if (roda) "rodando agora" else if (g.ligada && g.falhou) "falhou da última vez" else if (g.ligada) g.emPalavras else "pausada", estilo = Letra.s, cor = if (g.falhou && g.ligada) Cor.ac else Cor.t2) }
        if (pc && g.ligada) S(quandoSegue(g, LocalDateTime.now()), linhas = 1); Interruptor(g.ligada, g.nome) { ligarAgendada(k, c, g, it) } } }
private val INICIAIS = listOf("D", "S", "T", "Q", "Q", "S", "S")
/** Os sete dias e a hora, de meia em meia hora. */
@Composable internal fun Quando(h: Hora, apoio: String, mudou: (Hora) -> Unit) { val v = vibrador(); val alto = if (LocalPc.current) 44.dp else 48.dp; var dir by remember { mutableIntStateOf(1) }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) { for (i in 0..6) { val on = i in h.dias; val f by androidx.compose.animation.animateColorAsState(if (on) Cor.tx else Cor.bu, some(), label = "dia"); val t by androidx.compose.animation.animateColorAsState(if (on) Cor.bg else Cor.tx, some(), label = "letra")
        Box(Modifier.weight(1f).toque(DIA[i]) { val n = if (on) h.dias - i else (h.dias + i).sorted(); if (n.isNotEmpty()) { v(Vibra.LEVE); mudou(h.copy(dias = n)) } }.semantics { selected = on }.height(alto).drawBehind { drawRoundRect(f, cornerRadius = CornerRadius(size.height / 2)) }, Alignment.Center) { T(INICIAIS[i], Modifier.clearAndSetSemantics { }, if (on) Letra.forte else Letra.texto, t) } } }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { fun anda(d: Int) { v(Vibra.LEVE); dir = d; mudou(h.copy(hora = somaMinutos(h.hora, 30 * d))) }
        Row(Modifier.background(Cor.bu, Forma.pilula), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.toque("Meia hora antes", .88f) { anda(-1) }.size(alto), Alignment.Center) { Ic(Icone.minus, 16.dp) }; Box(Modifier.widthIn(min = 58.dp), Alignment.Center) { Rola(h.hora, estilo = Letra.forte.coluna(), dir = dir) }; Box(Modifier.toque("Meia hora depois", .88f) { anda(1) }.size(alto), Alignment.Center) { Ic(Icone.plus, 16.dp) } }
        Rola(apoio, Modifier.weight(1f), Letra.s, Cor.t2, linhas = 2) } }
internal fun abrirAgendada(k: EstadoDoControle, c: Casca, id: String) { val nome = lerAgendadas(k.parte("agendadas"))?.find { it.id == id }?.nome ?: return; if (c.noPc) k.aoLado = "ag:$id"; c.janela(nome, lado = true, aoFechar = { if (k.aoLado == "ag:$id") k.aoLado = "" }) { f -> DetalheDaAgendada(k, id, f) } }
@Composable private fun ColumnScope.DetalheDaAgendada(k: EstadoDoControle, id: String, f: FolhaViva) { val c = LocalCasca.current; val v = vibrador(); val hoje = hojeAgora(); val g = remember(k.parte("agendadas")) { lerAgendadas(k.parte("agendadas"))?.find { it.id == id } } ?: return T("Esta agendada não existe mais.", cor = Cor.t2)
    val q = "agendadas/$id/vezes"; LaunchedEffect(id) { k.lerParte(q) }; val campo = rememberTextFieldState(g.pedido); val mudou by remember(g.pedido) { derivedStateOf { campo.text.toString().trim() != g.pedido.trim() } }; val roda = k.rodando == id
    // o que ele mexe na hora vai junto, um pouco depois do último toque; fechar antes disso manda na saída
    var h by remember(g.regra) { mutableStateOf(g.hora) }; val manda = { n: Hora, avisa: Boolean -> k.fazer(c, "PATCH", "/agendadas/$id", objeto("dias" to n.dias, "hora" to n.hora), "agendadas", { if (avisa) "${g.nome}: ${quandoRoda(n)}." else "" }) }; val foi = remember { arrayOfNulls<Hora>(1) }; val apagou = remember { booleanArrayOf(false) }; val pendente = rememberUpdatedState(h?.takeIf { it != g.hora }); LaunchedEffect(h) { val n = h; if (n != null && n != g.hora) { delay(900); foi[0] = n; manda(n, false) } }; DisposableEffect(Unit) { onDispose { pendente.value?.let { if (!apagou[0] && it != foi[0]) manda(it, true) } } }
    Titulo(g.nome); Campo(campo, "O pedido", linhas = 8); AbreEFecha(mudou) { Acao("Guardar o pedido", modifier = Modifier.padding(top = 8.dp)) { k.fazer(c, "PATCH", "/agendadas/$id", objeto("pedido" to campo.text.toString().trim()), "agendadas") } }
    Sub("Quando"); val x = h; if (x != null) Quando(x, if (g.ligada) "Próxima: ${quandoVai(proximaVez(x, LocalDateTime.now()), hoje)}" else "Pausada") { h = it } else { T(g.regra, estilo = Letra.forte); S("Esta regra não cabe em dias da semana e hora. Peça à Rami para mudar.") }
    Column(Modifier.padding(top = 14.dp)) { Fato("Quem faz", k.aj("model.default")?.let { "o modelo das agendadas, ${it.texto}" }.orEmpty()); Fato("Avisa", "fica guardado aqui") }
    Sub("Últimas vezes"); if (roda) Row(Modifier.surge().heightIn(min = 52.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { S("agora", Modifier.width(92.dp)); Gira(20.dp); T("rodando") }
    val l = k.parte(q)?.get("vezes").lista()?.mapNotNull { it.obj() }; if (l == null && !roda) S("Lendo.") else if (l.isNullOrEmpty()) { if (!roda) T("Ainda não rodou.", cor = Cor.t2) } else for (y in l.take(4)) key(y.longo("em")) { val texto = y.txt("texto"); Row(Modifier.fillMaxWidth().then(if (texto.isEmpty()) Modifier else Modifier.linha(canto = 16.dp) { c.janela("O que ela contou", 640.dp) { Titulo(g.nome); S(quandoFoi(y.longo("em"), hoje), Modifier.padding(bottom = 10.dp)); TextoFormatado(texto) } }).heightIn(min = 44.dp).padding(vertical = 6.dp), Arrangement.spacedBy(12.dp)) { S(quandoFoi(y.longo("em"), hoje), Modifier.width(92.dp).padding(top = 2.dp), estilo = Letra.s.coluna()); T(y.txt("contou").ifEmpty { "terminou, sem nada a contar" }, Modifier.weight(1f), linhas = 2) } }
    if (g.falhou && g.erro.isNotEmpty()) S(g.erro, Modifier.padding(top = 8.dp), cor = Cor.ac, linhas = 4)
    Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) { Acao("Rodar agora", ligado = !roda) { k.rodarAgendada(c, id, g.nome) { v(Vibra.PRONTO) } }; Spacer(Modifier.weight(1f)); BotaoIcone(Icone.trash, "Apagar ${g.nome}", tamanho = 22.dp, cor = Cor.t2) { apagou[0] = true; f.fechar(); k.fazer(c, "DELETE", "/agendadas/$id", null, "agendadas", { "${g.nome} apagada." }, { o -> o.com("agendadas" to o["agendadas"].lista().orEmpty().filter { it.obj()?.id != id }) }) } }
}
internal fun agendar(k: EstadoDoControle, c: Casca, e: Entendido, h: Hora) = k.fazer(c, "POST", "/agendadas", objeto("nome" to e.nome, "pedido" to e.pedido, "dias" to h.dias, "hora" to h.hora), "agendadas", { "Agendado. A próxima é ${quandoVai(proximaVez(h, LocalDateTime.now()), java.time.LocalDate.now())}." })
/** O que ela entendeu, a cada letra. */
@Composable internal fun PreviaDaAgendada(t: String) { val e = remember(t) { entende(t) }; Column(Modifier.fillMaxWidth().padding(start = 20.dp, top = 16.dp, end = 20.dp)) { S("Entendi"); T(e.nome.ifEmpty { "O que ela faz?" }, Modifier.padding(top = 2.dp), Letra.forte, linhas = 1); val d = e.dias; val h = e.hora
    T((if (d == null) "Em que dia?" else quandoRoda(Hora(d, h ?: "08:00")).substringBeforeLast(", ")) + ", " + if (h == null) "a que horas?" else horaCurta(h), Modifier.padding(bottom = 4.dp), cor = if (d == null || h == null) Cor.ac else Cor.tx, linhas = 1) } }
internal fun novaAgendada(k: EstadoDoControle, c: Casca, texto: String = "") = c.janela("Agendar", lado = true) { f -> val campo = rememberTextFieldState(texto); var h by remember { mutableStateOf(entende(texto).let { Hora(it.dias ?: listOf(1), it.hora ?: "08:00") }) }; val e by remember { derivedStateOf { entende(campo.text.toString()) } }; val hoje = hojeAgora(); val v = vibrador(); val foco = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(e) { h = Hora(e.dias ?: h.dias, e.hora ?: h.hora) }; if (texto.isEmpty()) LaunchedEffect(Unit) { delay(60); runCatching { foco.requestFocus() } }
    Titulo("Agendar"); Campo(campo, "Todo domingo às 23h, revise a memória", linhas = 4, foco = foco); Sub("O que ela faz"); T(e.pedido.ifEmpty { "Escreva em cima, como se falasse com ela." }, cor = if (e.pedido.isEmpty()) Cor.t2 else Cor.tx); Sub("Quando"); Quando(h, "A próxima: ${quandoVai(proximaVez(h, LocalDateTime.now()), hoje)}") { h = it }
    S("Roda no modo que você escolheu para agendadas: ação perigosa ${if (k.aj("approvals.cron_mode")?.ligado == true) "liberada" else "barrada"}.", Modifier.padding(top = 18.dp, bottom = 14.dp)); Botao("Agendar", { v(Vibra.PRONTO); f.fechar(); agendar(k, c, e, h) }, Modifier.fillMaxWidth(), Tom.PRINCIPAL, ligado = e.pedido.isNotEmpty()) }
@Composable internal fun Relogios(k: EstadoDoControle) { val agora = System.currentTimeMillis(); val hoje = hojeAgora(); val l = k.parte("agendadas")?.get("relogios").lista().orEmpty().mapNotNull { it.obj() }
    Column { for (x in l) Row(Modifier.fillMaxWidth().heightIn(min = 46.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { T(x.txt("titulo"), Modifier.weight(1f), cor = Cor.t2); val p = x.longo("proximo"); T(if (p <= 0) if (agora - x.longo("ultimo") < 600_000) "agora" else "parado" else if (p - agora < 3_600_000) "em ${maxOf(1, (p - agora) / 60_000)} min" else quandoVai(p, hoje), cor = Cor.t2) }; S("Só para ver. Não passam pela Rami.", Modifier.padding(top = 4.dp)) } }
