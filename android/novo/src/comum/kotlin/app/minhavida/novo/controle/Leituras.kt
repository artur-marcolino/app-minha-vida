package app.minhavida.novo.controle

import androidx.compose.runtime.Immutable
import app.minhavida.novo.base.*
import app.minhavida.nucleo.*
import kotlinx.serialization.json.*
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

/* As partes que o servidor manda por assunto, viradas em coisas com nome. */

internal class Assunto(val id: String, val nome: String, val icone: Ph)
/** A ordem do menu do Controle. Nulo é um respiro. */
internal val ASSUNTOS: List<Assunto?> = listOf(Assunto("geral", "Visão geral", Icone.house), null, Assunto("modelos", "Modelos e raciocínio", Icone.brain), null, Assunto("permissoes", "Permissões e regras", Icone.shieldCheck), Assunto("ferramentas", "Ferramentas", Icone.wrench), Assunto("conexoes", "Conexões", Icone.plugs), null,
    Assunto("skills", "Skills", Icone.bookOpen), Assunto("memoria", "Memória", Icone.notebook), null, Assunto("agentes", "Agentes", Icone.usersThree), Assunto("agendadas", "Tarefas agendadas", Icone.clockClockwise), null, Assunto("saude", "Saúde do sistema", Icone.heartbeat), Assunto("historico", "Histórico", Icone.arrowCounterClockwise), Assunto("avancado", "Avançado", Icone.slidersHorizontal))
internal fun nomeDoAssunto(id: String) = ASSUNTOS.find { it?.id == id }?.nome.orEmpty()
internal val ICONES = mapOf("web" to Icone.globe, "browser" to Icone.browser, "terminal" to Icone.terminalWindow, "file" to Icone.folderOpen, "code_execution" to Icone.code, "vision" to Icone.eye, "image_gen" to Icone.image, "skills" to Icone.bookOpen, "todo" to Icone.checkSquare, "memory" to Icone.notebook, "session_search" to Icone.magnifyingGlass, "connections" to Icone.plugs, "delegation" to Icone.usersThree, "cronjob" to Icone.clockClockwise,
    "computer_use" to Icone.mouseSimple, "clarify" to Icone.question, "tts" to Icone.speakerHigh, "stt" to Icone.microphone, "video" to Icone.videoCamera, "video_gen" to Icone.filmStrip, "x_search" to Icone.xLogo, "kanban" to Icone.kanban)
internal val AUXILIARES = listOf("auxiliary.compression.model", "auxiliary.title_generation.model", "auxiliary.vision.model", "auxiliary.approval.model")
internal val LIMITES = listOf("app.max_agentes", "delegation.max_concurrent_children", "delegation.max_spawn_depth", "agent.max_turns", "delegation.child_timeout_seconds", "agent.gateway_timeout")

/* ---------- skills ---------- */
@Immutable internal data class Skill(val nome: String, val descr: String, val sua: Boolean, val vezes: Int, val uso: Long, val fixa: Boolean, val mudou: Long) { val titulo = bonito(nome) }
/** "pesquisa-de-compras" vira "Pesquisa de compras". */
private val SIGLAS = setOf("pdf", "ia", "poe2", "vm", "api", "tts", "stt", "mcp")
internal fun bonito(t: String) = maiuscula(t.replace('-', ' ').replace('_', ' ').split(' ').joinToString(" ") { if (it.lowercase() in SIGLAS) it.uppercase() else it })
private fun hora(e: JsonElement?): Long = (e as? JsonPrimitive)?.let { p -> p.longOrNull ?: p.doubleOrNull?.let { (it * 1000).toLong() } ?: runCatching { Instant.parse(p.content).toEpochMilli() }.getOrNull() ?: runCatching { java.time.OffsetDateTime.parse(p.content).toInstant().toEpochMilli() }.getOrNull() } ?: 0
internal fun lerSkills(o: JsonObject?): List<Skill>? = o?.get("skills").lista()?.mapNotNull { it.obj() }?.map { Skill(it.txt("nome"), it.txt("descricao"), it.txt("de") == "sua", it.longo("vezes").toInt(), hora(it["uso"]), it.sim("fixa"), it.longo("mudou")) }?.sortedWith(compareByDescending<Skill> { it.sua }.thenByDescending { it.uso }.thenBy { it.titulo })
internal fun usoDaSkill(s: Skill, hoje: LocalDate) = if (s.vezes == 0) "nunca usada" else if (s.uso == 0L) "usada ${s.vezes} vezes" else "usada ${quandoCurto(s.uso, hoje)}"

/* ---------- memória ---------- */
@Immutable internal class Guardado(val itens: List<String>, val cheio: Int, val mudou: Long)
@Immutable internal class TextoMaior(val titulo: String, val texto: String, val mudou: Long) { val nome get() = TEXTOS[titulo] ?: titulo }
private val TEXTOS = mapOf("Jeito de ser" to "Jeito de ser da Rami", "Perfil: vida" to "Sua vida e rotina", "Perfil: gostos" to "Seus gostos", "Perfil: financas" to "Seu dinheiro", "Perfil: ia" to "Seus planos e modelos")
/** O que a Rami pede para lembrar ou para mudar numa skill. */
@Immutable internal class PedidoDela(val area: String, val id: String, val em: Long, val poe: List<String>, val tira: List<String>, val skill: String)
internal fun lerGuardado(o: JsonObject?, k: String): Guardado { val m = o?.get("memoria").obj()?.get(k).obj(); return Guardado(m?.get("itens").lista().orEmpty().mapNotNull { (it as? JsonPrimitive)?.content }, m?.let { (it.longo("letras") * 100 / it.longo("limite").coerceAtLeast(1)).toInt().coerceIn(0, 100) } ?: 0, m?.longo("mudou") ?: 0) }
internal fun lerTextos(o: JsonObject?) = o?.get("memoria").obj()?.get("textos").lista().orEmpty().mapNotNull { it.obj() }.map { TextoMaior(it.txt("titulo"), it.txt("texto").trim(), it.longo("mudou")) }
internal fun lerPedidos(o: JsonObject?): List<PedidoDela> = (o?.get("memoria").obj()?.get("pedidos").lista().orEmpty()).mapNotNull { it.obj() }.map { x -> val p = x["pedido"].obj()?.get("payload").obj() ?: JsonObject(emptyMap()); val ops = p["operations"].lista()?.mapNotNull { it.obj() } ?: listOf(p)
    PedidoDela(x.txt("area"), x.id, x.longo("em"), ops.map { it.txt("content").ifEmpty { it.txt("new_string").ifEmpty { it.txt("file_content") } } }.filter { it.isNotEmpty() }, ops.map { it.txt("old_text").ifEmpty { it.txt("old_string") } }.filter { it.isNotEmpty() }, p.txt("name").ifEmpty { ops.firstOrNull()?.txt("name").orEmpty() }) }

/* ---------- agendadas ---------- */
@Immutable internal data class Agendada(val id: String, val nome: String, val pedido: String, val regra: String, val ligada: Boolean, val proxima: Long, val ultima: Long, val falhou: Boolean, val erro: String) { val hora = horaDaRegra(regra); val emPalavras get() = hora?.let(::quandoRoda) ?: regra }
/** Quando ela roda de novo, contado da regra: a hora do servidor só muda na leitura seguinte à mudança. */
private fun seguinte(g: Agendada, agora: LocalDateTime) = if (!g.ligada) Long.MAX_VALUE else g.hora?.let { proximaVez(it, agora).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() } ?: g.proxima.takeIf { it > 0 } ?: Long.MAX_VALUE
internal fun lerAgendadas(o: JsonObject?, agora: LocalDateTime = LocalDateTime.now()): List<Agendada>? = o?.get("agendadas").lista()?.mapNotNull { it.obj() }?.map { Agendada(it.id, it.txt("nome"), it.txt("pedido"), it.txt("regra").ifEmpty { it.txt("quando") }, it.sim("ligada"), it.longo("proxima"), it.longo("ultima"), it["deu_certo"] == JsonPrimitive(false), it.txt("erro")) }?.sortedWith(compareByDescending<Agendada> { it.ligada }.thenBy { seguinte(it, agora) }.thenBy { it.nome })
internal fun quandoSegue(g: Agendada, agora: LocalDateTime): String = g.hora?.let { quandoVai(proximaVez(it, agora), agora.toLocalDate()) } ?: if (g.proxima > 0) quandoVai(g.proxima, agora.toLocalDate()) else "sem hora"

/* ---------- conexões ---------- */
@Immutable internal class Conexao(val grupo: String, val nome: String, val titulo: String, val tecnico: String, val estado: String, val ligado: Boolean?, val descr: String) { val falta get() = estado == "faltando" }
private val CONTAS = mapOf("claude" to ("Claude" to "Quem responde pela Rami e pelos agentes. Usa o seu plano."), "anthropic" to ("Anthropic" to "Conta paga por uso."), "openai-codex" to ("ChatGPT" to "Usa o seu plano. Serve de alternativa para os agentes."), "openai" to ("OpenAI" to "Conta paga por uso."), "google" to ("Google" to "Agenda, e-mail e arquivos."), "google-antigravity" to ("Gemini" to "Usa o seu plano do Google."), "nous" to ("Nous" to "Conta de quem faz o Hermes."))
private val PECAS = mapOf("minha-vida-permissao" to ("Pedir o seu OK" to "É quem pergunta antes de apagar, publicar e mexer em dinheiro."), "google" to ("Google" to "Deixa a Rami usar a sua conta do Google."), "codegraph" to ("Mapa do código" to "Ajuda os agentes a achar coisas no código."), "context-mode" to ("Economia de texto" to "Guarda resultados longos fora da conversa."), "claude-subscription" to ("Plano do Claude" to "Liga a Rami ao seu plano do Claude."))
internal fun lerConexoes(o: JsonObject?): List<Pair<String, List<Conexao>>>? { val c = o?.get("conexoes").obj() ?: return null; fun l(k: String) = c[k].lista().orEmpty().mapNotNull { it.obj() }
    fun peca(g: String, k: String, d: String) = l(k).map { val n = it.txt("nome"); val p = PECAS[n]; Conexao(g, n, p?.first ?: bonito(n), n, if (it.sim("ligado")) "ligado" else "desligado", it.sim("ligado"), p?.second ?: d) }
    return listOf("Contas" to l("contas").map { val n = it.txt("nome"); val p = CONTAS[n]; Conexao("contas", n, p?.first ?: bonito(n), n, it.txt("estado"), null, p?.second ?: "Conta usada pela Rami.") },
        "Chaves guardadas" to l("chaves").map { it.txt("nome") to it.txt("estado") }.filter { Regex("(KEY|TOKEN)$").containsMatchIn(it.first) && !it.first.startsWith("API_SERVER") }.map { (n, e) -> Conexao("chaves", n, bonito(n.replace(Regex("_?(API)?_?(KEY|TOKEN)$"), "").lowercase()).ifEmpty { n }, n, e, null, "Chave de um serviço que a Rami usa.") },
        "Programas ligados" to peca("programas", "programas", "Dá ferramentas novas à Rami."), "Complementos" to peca("complementos", "complementos", "Muda um pedaço do Hermes."), "Conversar por outros apps" to l("canais").map { Conexao("canais", it.txt("nome"), bonito(it.txt("nome")), it.txt("nome"), if (it.sim("ligado")) "ligado" else "desligado", null, "Outro app por onde dá para falar com ela.") }).filter { it.second.isNotEmpty() } }

/* ---------- testar um comando ---------- */
@Immutable internal class Veredito(val titulo: String, val regra: String, val yolo: String, val agendada: String)
/** O teste é do próprio Hermes, que não conhece as três regras de "Sempre pede": quem as aplica é o complemento do app. */
internal fun lerVeredito(o: JsonObject?, agendadaPode: Boolean): Veredito? { val r = o?.get("resultado").obj() ?: return null; val regra = r.txt("rule")
    return when (val v = r.txt("verdict")) { "" -> null; "allow" -> if ("command_allowlist" in r.txt("detail")) Veredito("Rodaria sem perguntar.", "Está em Pode sem perguntar", "igual", "igual") else if ("bypass" in r.txt("detail")) Veredito("Rodaria sem perguntar.", "O modo do terminal é YOLO", "igual", "igual") else Veredito("Rodaria sem perguntar.", "Nenhuma regra pega isso", "igual", "igual")
        "ask-approval" -> Veredito("Pediria o seu OK.", REGRA.firstOrNull { it.first.containsMatchIn(regra) }?.second ?: regra.ifEmpty { "Comando perigoso" }, "rodaria sem perguntar", if (agendadaPode) "rodaria" else "seria barrado"); "user-deny" -> Veredito("Nunca rodaria.", "Está em Nunca pode: $regra", "barrado também", "barrado")
        else -> Veredito("Nunca rodaria.", if (v == "scan-incomplete-deny") "Não deu para ler o comando inteiro" else REGRA.firstOrNull { it.first.containsMatchIn(regra) }?.second ?: regra, "barrado também", "barrado") } }
private val REGRA = listOf("delete|remove|rm " to "Apagar arquivo ou dado", "format|mkfs|dd |disk" to "Mexer no disco", "sudo|root" to "Mandar no computador inteiro", "push|publish|deploy" to "Publicar", "kill|stop|shutdown|reboot" to "Parar ou desligar", "drop|truncate|sql" to "Apagar do banco de dados", "curl|wget|pipe" to "Rodar algo baixado da internet", "chmod|chown|permission" to "Mudar permissão de arquivo").map { Regex(it.first, RegexOption.IGNORE_CASE) to it.second }

/* ---------- a frase do alto ---------- */
internal fun resumo(k: EstadoDoControle, hoje: LocalDate): Pair<String, String> { val s = k.parte("saude")?.get("saude").obj(); val h = s?.get("hermes").obj(); val n = s?.get("trabalhando").obj()?.get("agentes").lista()?.size ?: 0; val desde = h?.longo("desde") ?: 0
    val quem = listOf("Nenhum agente trabalhando", "Um agente trabalhando", "Dois agentes trabalhando", "Três agentes trabalhando").getOrElse(n) { "$n agentes trabalhando" }
    return when { !k.temAjustes -> (if (k.erro.isEmpty()) "Controle" else "Sem leitura.") to k.erro.ifEmpty { "Lendo os ajustes." }; k.erro.isNotEmpty() -> "Sem conexão." to "Mostro o que valia ${quandoFoi(k.lidoEm, hoje)}. Para mudar, precisa de rede."
        k.fase == "reiniciando" -> "Reiniciando." to "Leva perto de 1 minuto."; k.pausa > 0 -> "Tudo pausado." to "Desde ${horaDe(k.pausa)}. Nada novo começa."; k.hermesFora.isNotEmpty() || h?.get("no_ar") == JsonPrimitive(false) -> "A Rami está fora do ar." to "Os ajustes dela não respondem. O resto do app funciona."
        else -> "Tudo funcionando." to if (desde > 0) "Ligado ${haQuanto(System.currentTimeMillis() - desde)}. $quem." else "$quem." } }
/** O valor que cada assunto mostra na lista. Verdadeiro: pede ele. */
internal fun agora(k: EstadoDoControle, id: String, hoje: LocalDate): Pair<String, Boolean> = when (id) {
    "modelos" -> k.aj("rami.modelo")?.let { if (it.texto.startsWith("Padrão")) "Padrão" else it.texto }.orEmpty() to false; "permissoes" -> k.aj("conversa.modo")?.texto.orEmpty() to false; "ferramentas" -> k.ids("ferramentas").count { it.startsWith("fer.") && k.aj(it)?.ligado == true }.let { if (it == 0) "" to false else "$it ligadas" to false }
    "conexoes" -> lerConexoes(k.parte("conexoes")).let { l -> if (l == null) "" to false else l.sumOf { g -> g.second.count { it.falta } }.let { if (it == 0) "em ordem" to false else "$it faltando" to true } }
    "skills" -> k.parte("skills")?.get("skills").lista()?.let { "${it.size - (k.aj("skills.disabled")?.itens?.size ?: 0)}" to false } ?: ("" to false)
    "memoria" -> k.parte("memoria").let { o -> val n = lerPedidos(o).size; if (o == null) "" to false else if (n > 0) "$n ${if (n == 1) "pedido" else "pedidos"}" to true else "${lerGuardado(o, "trabalho").cheio}% cheia" to false }
    "agentes" -> (k.parte("saude")?.get("saude").obj()?.get("trabalhando").obj()?.get("agentes").lista()?.size)?.let { if (it == 0) "nenhum" to false else "$it" to false } ?: ("" to false)
    "agendadas" -> lerAgendadas(k.parte("agendadas")).let { l -> if (l == null) "" to false else (l.firstOrNull { it.ligada }?.let { quandoSegue(it, LocalDateTime.now()) } ?: "nenhuma") to false }
    "saude" -> (if (k.pausa > 0) "pausado" else if (k.fase in setOf("esperando", "reiniciando")) "reiniciando" else if (k.hermesFora.isNotEmpty()) "fora do ar" else if (k.temAjustes) "ligado" else "") to false; "historico" -> (k.hist.firstOrNull()?.let { quandoFoi(it.em, hoje) }.orEmpty()) to false
    else -> "" to false }
