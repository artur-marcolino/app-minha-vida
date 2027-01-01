package app.minhavida.nucleo

import kotlinx.serialization.json.*

/**
 * A resposta como linha do tempo, igual a src/client/app/hermes-blocos.js: o histórico (blocosDeMensagem) e o fluxo ao vivo
 * (aplicarEvento) montam os mesmos blocos, e fundir junta os dois. É isso que faz fechar e reabrir o app no meio do trabalho
 * mostrar a mesma tela. Aqui os blocos não mudam: cada função devolve uma lista nova, ou a mesma quando nada mudou.
 */
sealed interface BlocoConversa {
    data class Texto(val texto: String) : BlocoConversa
    data class Pensou(val id: String, val texto: String) : BlocoConversa
    data class Etapa(val id: String, val tool: String, val previa: String = "", val comando: String = "", val saida: String = "", val ini: Long = 0, val fim: Long = 0, val erro: Boolean = false, val fundo: Boolean = false) : BlocoConversa
    data class Lista(val id: String, val itens: List<ItemDaConversa>) : BlocoConversa
    data class Sub(val id: String, val deleg: String, val n: Int, val meta: String, val ini: Long, val fim: Long = 0, val ok: Boolean = true, val estado: String = "", val texto: String = "") : BlocoConversa
    data class Trabalho(val id: String, val trab: String, val titulo: String, val origem: String) : BlocoConversa
    data class Voce(val texto: String) : BlocoConversa
    data class Aprovar(val id: String, val run: String, val comando: String = "", val motivo: String = "", val estado: String = PENDENTE, val ocupado: Boolean = false, val erro: String = "") : BlocoConversa
    data class Nota(val texto: String) : BlocoConversa
    companion object { const val PENDENTE = "pendente"; const val APROVADO = "aprovado"; const val NEGADO = "negado"; const val FECHADO = "fechado" }
}
/** estado: pending, in_progress, completed ou cancelled. */
data class ItemDaConversa(val texto: String, val estado: String)

/* ---------- o que o servidor manda (src/historico.js) ---------- */
data class ResultadoSub(val n: Int, val meta: String, val ok: Boolean, val estado: String, val ms: Long, val texto: String)
data class Delegacao(val id: String, val metas: List<String>, val resultados: List<ResultadoSub>?)
data class Chamada(val id: String, val nome: String, val previa: String, val comando: String, val saida: String, val erro: Boolean, val fim: Long, val fundo: Boolean, val lista: List<ItemDaConversa>?, val sub: Delegacao?, val trabId: String?, val trabTitulo: String)
data class Mensagem(val id: String, val papel: String, val texto: String = "", val com: String? = null, val ferramentas: List<String> = emptyList(), val chamadas: List<Chamada> = emptyList(), val pensamento: String = "", val em: Long? = null, val meio: Boolean = false, val sub: Delegacao? = null, val custo: JsonObject? = null,
    /** a Rami contando o fim de um agente: é uma mensagem nova, não a continuação da resposta anterior */
    val noticia: Boolean = false, /** na conversa por voz com a Boca rápida: sonnet ou opus */ val quem: String = "", /** dita com outra resposta no meio: não é o começo de nenhuma */ val aparte: Boolean = false)

private fun listaDe(e: JsonElement?): List<ItemDaConversa>? = e.lista()?.mapNotNull { it.obj() }?.map { ItemDaConversa(it.txt("texto"), it.txt("estado")) }
private fun delegacaoDe(o: JsonObject?): Delegacao? = o?.let { d ->
    Delegacao(d.txt("id"), d["metas"].lista()?.map { (it as? JsonPrimitive)?.content ?: "" }.orEmpty(),
        d["resultados"].lista()?.mapNotNull { it.obj() }?.map { r -> ResultadoSub(r.int("n"), r.txt("meta"), r.sim("ok"), r.txt("estado"), r.longo("ms"), r.txt("texto")) })
}
private fun chamadaDe(o: JsonObject) = Chamada(o.txt("id"), o.txt("nome"), o.txt("previa"), o.txt("comando"), o.txt("saida"), o.sim("erro"), o.longo("fim"), o.sim("fundo"),
    listaDe(o["tarefas"]), delegacaoDe(o["sub"].obj()), o["trabalho"].obj()?.txt("id"), o["trabalho"].obj()?.txt("titulo").orEmpty())

/** Uma linha de "mensagens", venha de /mensagens ou de /passos. */
fun mensagemDe(o: JsonObject, i: Int = 0): Mensagem {
    val papel = o.txt("papel").let { if (it == "dono" || it == "sistema") it else "hermes" }
    val em = o.num("em")?.toLong()
    return Mensagem(o.txt("id").ifEmpty { "m-$i-${em ?: 0}" }, papel, o.txt("texto"), o.txt("com").ifEmpty { null }, o["ferramentas"].lista()?.mapNotNull { (it as? JsonPrimitive)?.content }.orEmpty(),
        o["chamadas"].lista()?.mapNotNull { it.obj() }?.map(::chamadaDe).orEmpty(), o.txt("pensamento"), em, o.sim("meio"), delegacaoDe(o["sub"].obj()), o["custo"].obj()?.takeIf { it.num("usd") != null }, o.sim("noticia"), o.txt("quem"), o.sim("aparte"))
}

/* ---------- blocos ---------- */
// o \s do JavaScript também conta espaço duro e parecidos
private val ESPACOS = Regex("[\\s\\u00a0\\u1680\\u2000-\\u200a\\u2028\\u2029\\u202f\\u205f\\u3000\\ufeff]+")
fun compacta(t: String): String = t.replace(ESPACOS, " ").trim(' ')
internal fun String.semBordas(): String = trim { it.isWhitespace() || it == '\ufeff' }
private fun ms(v: Double?): Long = if (v != null && v > 0) Math.floor(v * 1000 + .5).toLong() else 0

/** A resposta em si: o texto que vem depois do último passo. O que ela foi contando entre um passo e outro fica na conversa. É também o que o servidor guarda como resposta. */
fun respostaDosBlocos(b: List<BlocoConversa>): String { val f = b.indexOfLast { it is BlocoConversa.Texto && it.texto.isNotBlank() }; var i = f; while (i > 0 && b[i - 1] is BlocoConversa.Texto) i--; return if (f < 0) "" else textoDosBlocos(b.subList(i, f + 1)) }
fun textoDosBlocos(b: List<BlocoConversa>): String = b.filterIsInstance<BlocoConversa.Texto>().map { it.texto.semBordas() }.filter { it.isNotEmpty() }.joinToString("\n\n")

/** Acrescenta a `blocos` o que esta linha do histórico mostra. */
fun blocosDeMensagem(blocos: List<BlocoConversa>, m: Mensagem): List<BlocoConversa> {
    val b = blocos.toMutableList()
    if (m.papel == "dono") { if (m.texto.isNotEmpty()) b += BlocoConversa.Voce(m.texto); return b }
    if (m.papel == "sistema") return if (m.sub != null) entregarSub(b, m.sub, m.em).first else { if (m.texto.isNotEmpty()) b += BlocoConversa.Nota(m.texto); b }
    if (m.pensamento.isNotEmpty()) b += BlocoConversa.Pensou("p-" + m.id, m.pensamento)
    if (m.texto.semBordas().isNotEmpty()) b += BlocoConversa.Texto(m.texto)
    for (c in m.chamadas) when {
        c.lista != null -> {
            val i = b.indexOfFirst { it is BlocoConversa.Lista }
            if (i >= 0) b[i] = (b[i] as BlocoConversa.Lista).copy(itens = c.lista) else if (c.lista.isNotEmpty()) b += BlocoConversa.Lista("lista-" + c.id, c.lista)
        }
        c.nome == "todo_list" && !c.erro -> Unit // a lista entra quando o resultado chegar
        c.trabId != null -> b += BlocoConversa.Trabalho("tb-" + c.trabId, c.trabId, c.trabTitulo, c.id)
        c.sub != null -> c.sub.metas.forEachIndexed { i, meta ->
            val r = c.sub.resultados?.find { it.n == i + 1 }; val ini = m.em?.takeIf { it != 0L } ?: c.fim
            b += BlocoConversa.Sub("${c.id}#${i + 1}", c.sub.id, i + 1, meta, ini, if (r != null) ini + (if (r.ms != 0L) r.ms else 1) else 0, r?.ok ?: true, r?.estado.orEmpty(), r?.texto.orEmpty())
        }
        else -> b += BlocoConversa.Etapa(c.id, c.nome, c.previa, c.comando, c.saida, m.em ?: 0, c.fim, c.erro, c.fundo)
    }
    return b
}

/** Resultado de subagente que chegou depois: preenche o cartão dele ou, com criar, faz um novo. O segundo valor diz se achou. */
fun entregarSub(blocos: List<BlocoConversa>, sub: Delegacao, em: Long?, criar: Boolean = true): Pair<List<BlocoConversa>, Boolean> {
    val b = blocos.toMutableList(); var achou = false; val quando = em?.takeIf { it != 0L }
    for (r in sub.resultados.orEmpty()) {
        fun acha(soAberto: Boolean) = b.indexOfFirst { it is BlocoConversa.Sub && it.deleg == sub.id && it.n == r.n && (!soAberto || it.fim == 0L) }
        val i = acha(true).let { if (it >= 0) it else acha(false) }
        if (i >= 0) {
            achou = true; val s = b[i] as BlocoConversa.Sub
            b[i] = s.copy(ok = r.ok, estado = r.estado, texto = r.texto, meta = s.meta.ifEmpty { r.meta }, fim = if (r.ms != 0L && s.ini != 0L) s.ini + r.ms else quando ?: if (s.ini != 0L) s.ini else 1)
        } else if (criar) b += BlocoConversa.Sub("${sub.id}#${r.n}", sub.id, r.n, r.meta, if (quando != null && r.ms != 0L) quando - r.ms else quando ?: 1, quando ?: 1, r.ok, r.estado, r.texto)
    }
    return b to achou
}

/** Um evento do fluxo ao vivo. Devolve a mesma lista quando nada muda. */
fun aplicarEvento(blocos: List<BlocoConversa>, ev: String, d: JsonObject, agora: Long = System.currentTimeMillis()): List<BlocoConversa> {
    val ult = blocos.lastOrNull()
    fun texto(k: String) = (d[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
    val seq = (d["seq"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content ?: blocos.size.toString()
    val tool = d.txt("tool").ifEmpty { d.txt("name") }
    when (ev) {
        "message.delta" -> {
            val delta = texto("delta") ?: texto("text") ?: ""
            if (delta.isEmpty()) return blocos
            if (ult is BlocoConversa.Texto) return blocos.dropLast(1) + BlocoConversa.Texto(ult.texto + delta)
            return if (delta.semBordas().isEmpty()) blocos else blocos + BlocoConversa.Texto(delta.trimStart { it.isWhitespace() || it == '\ufeff' })
        }
        "message.interim" -> {
            val t = d.txt("text").semBordas()
            // already_streamed: o mesmo texto já veio em message.delta
            if (t.isEmpty() || d.sim("already_streamed") || (ult is BlocoConversa.Texto && compacta(ult.texto).endsWith(compacta(t)))) return blocos
            return blocos + BlocoConversa.Texto(t)
        }
        "reasoning.available" -> {
            val t = d.txt("text").semBordas()
            if (t.isEmpty() || blocos.any { it is BlocoConversa.Pensou && compacta(it.texto).startsWith(compacta(t)) }) return blocos
            return blocos + BlocoConversa.Pensou("pv-$seq", t)
        }
        "tool.started" -> {
            val nome = tool.ifEmpty { "ferramenta" }; val id = d.txt("tool_call_id").ifEmpty { "sem-id-$seq" }
            // a lista de tarefas aparece como lista, não como etapa; o conteúdo vem do histórico logo em seguida
            if (nome == "todo_list" || blocos.any { val i = idDe(it); i == id || (it is BlocoConversa.Trabalho && it.origem == id) || i?.startsWith("$id#") == true }) return blocos
            return blocos + BlocoConversa.Etapa(id, nome, compacta(d.txt("preview")).take(160), ini = ms(d.num("timestamp")).takeIf { it != 0L } ?: agora)
        }
        "tool.completed", "tool.failed" -> {
            val id = d.txt("tool_call_id")
            // sem id (Hermes antigo) sobra o nome: fecha a mais antiga ainda aberta
            val i = blocos.indexOfFirst { it is BlocoConversa.Etapa && if (id.isNotEmpty()) it.id == id else it.fim == 0L && it.tool == tool }
            if (i < 0) return blocos
            val b = blocos[i] as BlocoConversa.Etapa; val e = d["error"] as? JsonPrimitive
            return blocos.toMutableList().also {
                it[i] = b.copy(fim = ms(d.num("timestamp")).takeIf { x -> x != 0L } ?: agora, erro = ev == "tool.failed" || (e != null && (e.booleanOrNull == true || (e.isString && e.content.isNotEmpty()))),
                    saida = if (b.saida.isEmpty()) d.txt("preview").take(700) else b.saida)
            }
        }
    }
    return blocos
}

private fun idDe(b: BlocoConversa): String? = when (b) {
    is BlocoConversa.Pensou -> b.id; is BlocoConversa.Etapa -> b.id; is BlocoConversa.Lista -> b.id; is BlocoConversa.Sub -> b.id; is BlocoConversa.Trabalho -> b.id; is BlocoConversa.Aprovar -> b.id
    is BlocoConversa.Texto, is BlocoConversa.Voce, is BlocoConversa.Nota -> null
}

/**
 * Junta o que já foi gravado com o que chegou ao vivo. O gravado manda na ordem e nos detalhes; do vivo sobra o que ainda
 * não foi gravado e o que só existe nele (pedidos de aprovação).
 */
fun fundir(gravados: List<BlocoConversa>, vivos: List<BlocoConversa>): List<BlocoConversa> {
    if (gravados.isEmpty()) return vivos
    val out = gravados.toMutableList()
    fun casa(v: BlocoConversa): Int = when (v) {
        is BlocoConversa.Texto -> {
            val t = compacta(v.texto)
            // reaberto no meio de uma frase, o fluxo traz só o final dela: também vale estar contido
            if (t.isEmpty()) -1 else out.indexOfLast { h -> h is BlocoConversa.Texto && compacta(h.texto).let { g -> g.startsWith(t) || t.startsWith(g) || (t.length > 3 && g.contains(t)) } }
        }
        is BlocoConversa.Pensou -> compacta(v.texto).take(80).let { t -> out.indexOfFirst { it is BlocoConversa.Pensou && compacta(it.texto).startsWith(t) } }
        is BlocoConversa.Voce -> compacta(v.texto).let { t -> out.indexOfFirst { it is BlocoConversa.Voce && compacta(it.texto) == t } }
        is BlocoConversa.Nota -> out.indexOfFirst { it == v }
        is BlocoConversa.Lista -> out.indexOfFirst { it is BlocoConversa.Lista }
        else -> idDe(v)!!.let { id -> out.indexOfFirst { h -> val i = idDe(h); i == id || (h is BlocoConversa.Trabalho && h.origem == id) || i?.startsWith("$id#") == true || (h is BlocoConversa.Lista && h.id == "lista-$id") } }
    }
    var pos = 0
    for (v in vivos) {
        val i = casa(v)
        if (i < 0) { out.add(pos, v); pos++; continue }
        val h = out[i]
        if (h is BlocoConversa.Etapa && v is BlocoConversa.Etapa) out[i] = h.copy(fim = if (h.fim == 0L) v.fim else h.fim, erro = h.erro || v.erro, saida = h.saida.ifEmpty { v.saida }, ini = if (v.ini != 0L) v.ini else h.ini)
        if (h is BlocoConversa.Sub && v is BlocoConversa.Sub && h.fim == 0L && v.fim != 0L) out[i] = v
        if (h is BlocoConversa.Texto && v is BlocoConversa.Texto && v.texto.length > h.texto.length) out[i] = v
        // os cartões de uma delegação entram todos no lugar da etapa que os criou
        var f = i
        if (h is BlocoConversa.Sub) while ((out.getOrNull(f + 1) as? BlocoConversa.Sub)?.deleg == h.deleg) f++
        pos = maxOf(pos, f + 1)
    }
    return out
}

/* ---------- desenho ---------- */
/** Ações e raciocínios seguidos viram um grupo que se recolhe; o resto fica sozinho. */
sealed interface ParteConversa { data class Um(val b: BlocoConversa) : ParteConversa; data class Grupo(val id: String, val itens: List<BlocoConversa>) : ParteConversa }
fun agrupar(blocos: List<BlocoConversa>): List<ParteConversa> {
    val out = mutableListOf<ParteConversa>()
    for (b in blocos) {
        if (b !is BlocoConversa.Etapa && b !is BlocoConversa.Pensou) { out += ParteConversa.Um(b); continue }
        val g = out.lastOrNull()
        if (g is ParteConversa.Grupo) out[out.lastIndex] = g.copy(itens = g.itens + b) else out += ParteConversa.Grupo(idDe(b)!!, listOf(b))
    }
    return out
}

fun duracaoCurta(v: Long): String {
    val s = Math.floor(v / 1000.0 + .5).toLong()
    return when {
        s < 1 -> ""
        s < 60 -> "$s s"
        s < 3600 -> "${s / 60} min" + if (s % 60 != 0L && s < 600) " ${s % 60} s" else ""
        else -> "${s / 3600} h ${s % 3600 / 60} min"
    }
}
/** "12 etapas, 3 min, 1 falhou" */
fun resumoGrupo(itens: List<BlocoConversa>): String {
    val et = itens.filterIsInstance<BlocoConversa.Etapa>()
    if (et.isEmpty()) return "Raciocínio"
    val ini = et.mapNotNull { it.ini.takeIf { x -> x != 0L } }.minOrNull(); val fim = et.maxOf { it.fim }; val falhas = et.count { it.erro }
    return listOf("${et.size} ${plural(et.size, "etapa")}", if (ini != null && fim > ini) duracaoCurta(fim - ini) else "", if (falhas > 0) "$falhas ${plural(falhas, "falhou", "falharam")}" else "").filter { it.isNotEmpty() }.joinToString(", ")
}

// [fazendo, feito]; o detalhe (arquivo, busca, comando) vai ao lado
private val VERBOS: Map<String, Pair<String, String>> = mapOf(
    "read_file" to ("Lendo" to "Leu"), "write_file" to ("Escrevendo" to "Escreveu"), "patch" to ("Editando" to "Editou"), "edit_file" to ("Editando" to "Editou"),
    "search_files" to ("Procurando" to "Procurou"), "list_files" to ("Listando" to "Listou"),
    "web_search" to ("Pesquisando" to "Pesquisou"), "web_extract" to ("Lendo a página" to "Leu a página"), "fetch" to ("Consultando" to "Consultou"),
    "browser_exec" to ("Usando o navegador" to "Usou o navegador"), "browser_navigate" to ("Abrindo" to "Abriu"), "browser_snapshot" to ("Lendo a página" to "Leu a página"),
    "browser_click" to ("Clicando na página" to "Clicou na página"), "browser_cdp" to ("Conferindo a página" to "Conferiu a página"), "browser_vault" to ("Preenchendo o login" to "Preencheu o login"),
    "terminal" to ("Rodando" to "Rodou"), "execute_code" to ("Processando dados" to "Processou os dados"), "process_manage" to ("Acompanhando o processo" to "Acompanhou o processo"),
    "skill_view" to ("Consultando o guia" to "Consultou o guia"), "skills_list" to ("Vendo os guias" to "Viu os guias"), "skill_manage" to ("Atualizando um guia" to "Atualizou um guia"),
    "memory" to ("Atualizando a memória" to "Atualizou a memória"), "session_search" to ("Procurando em conversas antigas" to "Procurou em conversas antigas"),
    "delegate_task" to ("Chamando subagentes" to "Chamou subagentes"), "vision_analyze" to ("Olhando a imagem" to "Olhou a imagem"), "computer_use" to ("Usando o computador" to "Usou o computador"),
    "cronjob_manage" to ("Agendando" to "Agendou"), "schedule_cronjob" to ("Agendando" to "Agendou"), "tool_search" to ("Procurando a ferramenta certa" to "Procurou a ferramenta certa"),
    "tool_describe" to ("Preparando a ferramenta" to "Preparou a ferramenta"), "text_to_speech" to ("Gerando áudio" to "Gerou o áudio"), "todo_list" to ("Atualizando a lista" to "Atualizou a lista"),
)
private val SEM_DETALHE = setOf("memory", "browser_click", "browser_snapshot", "browser_cdp", "browser_vault", "delegate_task", "vision_analyze", "computer_use", "tool_describe", "tool_search", "process_manage", "skills_list", "todo_list")
private val SO_NOME = Regex("minha_vida\\.py[\"']?\\s+(?:agente|anotar)\\b")
private val COMANDOS: List<Pair<Regex, Pair<String, String>>> = listOf(
    Regex("minha_vida\\.py[\"']?\\s+agente\\s+criar\\b") to ("Chamando um agente" to "Chamou um agente"),
    Regex("minha_vida\\.py[\"']?\\s+agente\\s+corrigir\\b") to ("Corrigindo o agente" to "Corrigiu o agente"),
    Regex("minha_vida\\.py[\"']?\\s+agente\\s+parar\\b") to ("Parando o agente" to "Parou o agente"),
    Regex("minha_vida\\.py[\"']?\\s+agente\\s+(?:ver|listar)\\b") to ("Vendo os agentes" to "Viu os agentes"),
    Regex("minha_vida\\.py[\"']?\\s+anotar\\b") to ("Anotando sobre você" to "Anotou sobre você"),
    Regex("minha_vida\\.py[\"']?\\s+agenda-criar\\b", RegexOption.IGNORE_CASE) to ("Agendando o compromisso" to "Agendou o compromisso"),
    Regex("minha_vida\\.py[\"']?\\s+agenda\\b", RegexOption.IGNORE_CASE) to ("Consultando a agenda" to "Consultou a agenda"),
    Regex("arquivo transcrever\\b", RegexOption.IGNORE_CASE) to ("Transcrevendo o áudio" to "Transcreveu o áudio"),
    Regex("arquivo enviar\\b", RegexOption.IGNORE_CASE) to ("Enviando o arquivo" to "Enviou o arquivo"),
    Regex("arquivo baixar\\b", RegexOption.IGNORE_CASE) to ("Abrindo o anexo" to "Abriu o anexo"),
    Regex("\\blistar tasks\\b", RegexOption.IGNORE_CASE) to ("Conferindo as tarefas" to "Conferiu as tarefas"),
    Regex("\\blistar notes\\b", RegexOption.IGNORE_CASE) to ("Lendo as notas" to "Leu as notas"),
    Regex("\\blistar (tx|bills)\\b", RegexOption.IGNORE_CASE) to ("Conferindo as finanças" to "Conferiu as finanças"),
    Regex("\\bcriar tasks\\b", RegexOption.IGNORE_CASE) to ("Criando a tarefa" to "Criou a tarefa"),
    Regex("\\bcriar notes\\b", RegexOption.IGNORE_CASE) to ("Salvando a nota" to "Salvou a nota"),
    Regex("\\b(?:npm (?:run )?test|pytest|node --test)\\b") to ("Rodando os testes" to "Rodou os testes"),
    Regex("\\bnpm run build\\b") to ("Montando o app" to "Montou o app"),
    Regex("\\b(?:npm run deploy|wrangler deploy)\\b") to ("Publicando o app" to "Publicou o app"),
    Regex("\\bgit (?:commit|push)\\b") to ("Guardando as mudanças" to "Guardou as mudanças"),
    Regex("\\bgit (?:status|diff|log)\\b") to ("Conferindo as mudanças" to "Conferiu as mudanças"),
    Regex("\\bff(?:mpeg|probe)\\b") to ("Analisando a mídia" to "Analisou a mídia"),
)
private val DO_APP = mapOf(
    "resumo_do_dia" to ("Vendo o seu dia" to "Viu o seu dia"), "consultar" to ("Consultando o app" to "Consultou o app"), "agenda" to ("Consultando a agenda" to "Consultou a agenda"),
    "criar_evento" to ("Criando o evento" to "Criou o evento"), "criar_tarefa" to ("Anotando a tarefa" to "Anotou a tarefa"), "passar_ao_hermes" to ("Passando ao Hermes" to "Passou ao Hermes"),
)
private val MCP = listOf("codegraph" to ("Consultando o mapa do código" to "Consultou o mapa do código"), "context_mode" to ("Processando dados" to "Processou os dados"))
private val PAGINA = Regex("^web_extract|^fetch|^browser_navigate"); private val ENDERECO = Regex("^https?://(www\\.)?"); private val DEPOIS = Regex("[?#].*$")
private val FERRAMENTA_APP = Regex("^mcp__app__(\\w+)$"); private val TRACOS = Regex("_+")

/** "Lendo" + "hermes.js", "Rodando os testes" + "npm test". */
fun nomeDaEtapa(b: BlocoConversa.Etapa): Pair<String, String> {
    var par = VERBOS[b.tool]; var detalhe = b.previa
    if (b.tool == "terminal" || b.tool == "bash" || b.tool == "shell") {
        par = COMANDOS.firstOrNull { it.first.containsMatchIn(b.comando.ifEmpty { detalhe }) }?.second ?: VERBOS["terminal"]
        if (SO_NOME.containsMatchIn(b.comando.ifEmpty { detalhe })) detalhe = ""
        if (b.fundo) par = "Deixando em segundo plano" to "Deixou em segundo plano"
    }
    FERRAMENTA_APP.find(b.tool)?.let { DO_APP[it.groupValues[1]] }?.let { par = it; detalhe = "" }
    val p = par ?: MCP.firstOrNull { b.tool.startsWith("mcp__" + it.first) }?.second ?: b.tool.removePrefix("mcp__").replace(TRACOS, " ").let { "Usando $it" to "Usou $it" }
    if (b.tool in SEM_DETALHE) detalhe = ""
    if (PAGINA.containsMatchIn(b.tool)) detalhe = detalhe.replace(ENDERECO, "").replace(DEPOIS, "")
    if (b.tool == "web_search" || b.tool == "search_files") detalhe = if (detalhe.isEmpty()) "" else "“$detalhe”"
    return (if (b.fim != 0L || b.erro) p.second else p.first) to detalhe
}
fun frase(e: BlocoConversa.Etapa): String = nomeDaEtapa(e).let { (n, d) -> if (d.isEmpty()) n else "$n $d" }

/** O que a faixa "trabalhando" diz agora. */
fun fazendoAgora(blocos: List<BlocoConversa>): String {
    val abertas = blocos.filterIsInstance<BlocoConversa.Etapa>().filter { it.fim == 0L }
    if (abertas.isNotEmpty()) return frase(abertas.last()) + if (abertas.size > 1) " e mais ${abertas.size - 1}" else ""
    return if (blocos.lastOrNull() is BlocoConversa.Texto) "Escrevendo" else "Pensando"
}
fun subsAbertos(blocos: List<BlocoConversa>): List<BlocoConversa.Sub> = blocos.filterIsInstance<BlocoConversa.Sub>().filter { it.fim == 0L }
