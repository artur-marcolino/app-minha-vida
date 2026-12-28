package app.minhavida.novo.controle

import androidx.compose.runtime.Immutable
import app.minhavida.nucleo.*
import kotlinx.serialization.json.*
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/* Controle: o que as telas sabem sobre um ajuste, uma mudança e uma hora marcada. Sem tela e sem rede: tudo aqui se testa sozinho. O contrato do servidor está em docs/nativo/DADOS-CONTROLE.md. */

@Immutable class OpcaoDoAjuste(val v: JsonElement, val nome: String, val nota: String, val perigo: Boolean)
/** Mudou e ainda não vale. */
@Immutable class Espera(val deTexto: String, val vale: String, val valeTexto: String)

@Immutable data class Ajuste(
    val id: String, val area: String, val nome: String, val descr: String, val tipo: String, val valor: JsonElement, val texto: String, val padrao: JsonElement, val padraoTexto: String, val noPadrao: Boolean,
    val vale: String, val valeTexto: String, val risco: String, val tecnico: String, val opcoes: List<OpcaoDoAjuste>, val min: Double, val max: Double, val passo: Double, val unidade: List<String>, val prontas: List<Pair<String, String>>,
    val nota: String, val fixo: String, val confirma: Boolean, val espera: Espera?,
) {
    /** O Hermes está desligado: não há valor para mostrar nem mudar. */
    val semValor get() = valor is JsonNull
    val ligado get() = (valor as? JsonPrimitive)?.booleanOrNull == true
    val numero get() = (valor as? JsonPrimitive)?.doubleOrNull ?: min
    val itens get() = (valor as? JsonArray).orEmpty().map { (it as? JsonPrimitive)?.content ?: it.toString() }
    val muda get() = fixo.isEmpty() && !semValor
    fun nomeDoItem(v: String) = prontas.find { it.first == v }?.second ?: v
    /** O valor em palavras, para mostrar antes de o servidor responder. As palavras são as mesmas de src/controle/catalogo.js. */
    fun emPalavras(v: JsonElement): String = when (tipo) {
        "lig" -> if ((v as? JsonPrimitive)?.booleanOrNull == true) "ligado" else "desligado"
        "num" -> (v as? JsonPrimitive)?.doubleOrNull?.let { n -> val x = curto(n); if (unidade.firstOrNull() == "%") "$x%" else if (unidade.isEmpty()) x else "$x ${if (n == 1.0) unidade[0] else unidade.last()}" }.orEmpty()
        "lista" -> (v as? JsonArray).orEmpty().map { nomeDoItem((it as? JsonPrimitive)?.content.orEmpty()) }.ifEmpty { listOf("nenhum") }.joinToString(", ")
        else -> opcoes.find { it.v == v }?.nome ?: (v as? JsonPrimitive)?.contentOrNull.orEmpty()
    }
    fun com(v: JsonElement) = copy(valor = v, texto = emPalavras(v), noPadrao = v == padrao, espera = when { vale == "H" || vale == "?" -> null; espera != null && espera.deTexto == emPalavras(v) -> null; else -> espera ?: Espera(texto, vale, valeTexto) })
    /** Na linha, uma lista mostra quantos itens tem; o resto mostra o valor. */
    val naLinha get() = if (semValor) "sem leitura" else if (tipo == "lista") itens.size.let { if (it == 0) "nenhum" else if (it == 1) "1 item" else "$it itens" } else if (unidade.firstOrNull() == "%") "${curto(numero)}%" else texto.ifEmpty { "nenhum" }
}
fun curto(n: Double) = if (n == Math.rint(n)) n.toLong().toString() else n.toString().replace('.', ',')
/** "Sonnet 5.6" fica; "Fica só aqui" vira "fica só aqui". */
fun minuscula(s: String) = if (s.isEmpty() || Regex("^(Fable|Opus|Sonnet|Haiku|GPT|Gemini|Claude|YOLO|Rami|Hermes|[A-Z]{2})").containsMatchIn(s)) s else s.replaceFirstChar { it.lowercase() }
fun maiuscula(s: String) = s.replaceFirstChar { it.uppercase() }

fun lerAjuste(o: JsonObject): Ajuste = Ajuste(o.id, o.txt("area"), o.txt("nome"), o.txt("descr"), o.txt("tipo"), o["valor"] ?: JsonNull, o.txt("texto"), o["padrao"] ?: JsonNull, o.txt("padrao_texto"), o.sim("no_padrao"), o.txt("vale"), o.txt("vale_texto"), o.txt("risco"), o.txt("tecnico"),
    o["opcoes"].lista().orEmpty().mapNotNull { it.obj() }.map { OpcaoDoAjuste(it["v"] ?: JsonPrimitive(""), it.txt("nome").ifEmpty { "automático" }, it.txt("nota"), it.sim("perigo")) }, o["min"].num() ?: 0.0, o["max"].num() ?: 0.0, o["passo"].num()?.takeIf { it > 0 } ?: 1.0, o["unidade"].lista().orEmpty().mapNotNull { (it as? JsonPrimitive)?.content },
    o["prontas"].lista().orEmpty().mapNotNull { it.obj() }.map { it.txt("v") to it.txt("nome") }, o.txt("nota"), o.txt("fixo"), o.sim("confirma"), o["espera"].obj()?.let { Espera(it.txt("de_texto"), it.txt("vale"), it.txt("vale_texto")) })
private fun JsonElement?.num() = (this as? JsonPrimitive)?.doubleOrNull

/** O que se lê embaixo do nome. inteira: no computador cabe também quando vale. */
fun apoioDo(a: Ajuste, inteira: Boolean): String { val e = a.espera
    return when { a.semValor -> "O Hermes não respondeu"; e != null -> (if (e.vale == "R") "Espera reiniciar" else "Vale ${e.valeTexto}") + if (inteira) ". Até lá, ${minuscula(e.deTexto)}" else ""
        a.fixo.isNotEmpty() -> a.fixo; a.tipo == "lista" -> a.nota.ifEmpty { a.descr }
        else -> (if (a.noPadrao) "É o padrão" else "Padrão ${minuscula(a.padraoTexto)}") + if (inteira) ". ${fraseVale(a)}" else "" } }
fun fraseVale(a: Ajuste) = if (a.vale == "?") "Não confirmei quando vale" else "Vale ${a.valeTexto}"

/* ---------- histórico ---------- */
@Immutable data class Mudanca(val n: Long, val chave: String, val em: Long, val tipo: String, val ajuste: String, val nome: String, val de: String, val para: String, val quem: String, val porque: String, val vale: String, val valeTexto: String, val valeu: Long, val espera: Boolean, val desfeita: Boolean, val volta: Boolean, val desfaz: Boolean)
fun lerMudanca(o: JsonObject, chave: String = "n${o.longo("n")}") = Mudanca(o.longo("n"), chave, o.longo("em"), o.txt("tipo"), o.txt("ajuste"), o.txt("nome"), o.txt("de"), o.txt("para"), o.txt("quem"), o.txt("porque"), o.txt("vale"), o.txt("vale_texto"), o.longo("valeu"), o.sim("espera"), o.longo("desfeita") > 0, o.longo("volta") > 0, o.sim("desfaz"))
fun quemMudou(q: String) = when (q) { "dono" -> "Você"; "rami" -> "Rami"; "fora" -> "Fora do app"; else -> maiuscula(q) }
/** "Você, 11:02, faltou memória, vale depois de reiniciar" */
fun apoioDaMudanca(h: Mudanca, comHora: Boolean) = listOfNotNull(quemMudou(h.quem), horaDe(h.em).takeIf { comHora }, h.porque.ifEmpty { null }, "voltou atrás".takeIf { h.volta }, "desfeito".takeIf { h.desfeita }, "vale ${h.valeTexto}".takeIf { h.espera && !h.desfeita }).joinToString(", ")
/** As mudanças separadas por dia, na ordem em que vieram. */
fun porDia(l: List<Mudanca>, hoje: LocalDate): List<Pair<String, List<Mudanca>>> = l.groupBy { diaDe(it.em) }.map { (d, x) -> tituloDoDia(d, hoje) to x }

private val SP: ZoneId = ZoneId.of("America/Sao_Paulo")
fun diaDe(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(SP).toLocalDate()
fun horaDe(ms: Long): String = Instant.ofEpochMilli(ms).atZone(SP).toLocalTime().let { "%02d:%02d".format(it.hour, it.minute) }
val DIA = listOf("domingo", "segunda", "terça", "quarta", "quinta", "sexta", "sábado"); val DIA_CURTO = listOf("dom", "seg", "ter", "qua", "qui", "sex", "sáb")
private fun daSemana(d: LocalDate) = d.dayOfWeek.value % 7
fun tituloDoDia(d: LocalDate, hoje: LocalDate) = when (d) { hoje -> "Hoje"; hoje.minusDays(1) -> "Ontem"; else -> maiuscula(DIA[daSemana(d)]) + ", ${d.dayOfMonth}" + if (d.month != hoje.month || d.year != hoje.year) " de ${MES[d.monthValue - 1]}" else "" }
private val MES = listOf("janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho", "agosto", "setembro", "outubro", "novembro", "dezembro")
/** "hoje, 11:02", "ontem, 22:10", "dom, 10" */
fun quandoFoi(ms: Long, hoje: LocalDate): String { if (ms <= 0) return "nunca"; val d = diaDe(ms); return when (d) { hoje -> "hoje, ${horaDe(ms)}"; hoje.minusDays(1) -> "ontem, ${horaDe(ms)}"; else -> if (d.isAfter(hoje.minusDays(60))) "${DIA_CURTO[daSemana(d)]}, ${d.dayOfMonth}" + if (d.month != hoje.month) " de ${MES[d.monthValue - 1].take(3)}" else "" else "${d.dayOfMonth} de ${MES[d.monthValue - 1]}" + if (d.year != hoje.year) " de ${d.year}" else "" } }
/** "3 dias", "2 h", "agora há pouco" */
fun haQuanto(ms: Long): String { val m = ms / 60_000; return when { m < 5 -> "agora há pouco"; m < 60 -> "há $m min"; m < 48 * 60 -> "há ${m / 60} h"; else -> "há ${m / 1440} dias" } }
fun tamanhoCurto(b: Long): String = when { b >= 1L shl 30 -> "%.1f GB".format(b / 1073741824.0).replace('.', ','); b >= 1L shl 20 -> "${b shr 20} MB"; else -> "${maxOf(1, b shr 10)} kB" }

/* ---------- agendar escrevendo ---------- */
@Immutable data class Hora(val dias: List<Int>, val hora: String) { val regra get() = "${hora.takeLast(2).toInt()} ${hora.take(2).toInt()} * * ${if (dias.size == 7) "*" else dias.joinToString(",")}" }
@Immutable class Entendido(val dias: List<Int>?, val hora: String?, val pedido: String, val nome: String) { val completo get() = dias != null && hora != null && pedido.isNotEmpty() }
fun horaCurta(h: String) = "${h.take(2).toInt()}h" + h.takeLast(2).let { if (it == "00") "" else it }
fun quandoRoda(h: Hora): String { val d = h.dias; val s = when { d.size == 7 -> "todo dia"; d == listOf(1, 2, 3, 4, 5) -> "dia útil"; d == listOf(0, 6) -> "fim de semana"; d.size == 1 -> DIA[d[0]]; else -> d.joinToString(", ") { DIA_CURTO[it] } }; return "$s, ${horaCurta(h.hora)}" }
/** A regra do relógio, se é das que a tela sabe mudar: dias da semana numa hora. O resto (a cada 5 minutos, dia 5) aparece como veio. */
fun horaDaRegra(regra: String): Hora? { val m = Regex("^(\\d{1,2}) (\\d{1,2}) \\* \\* (\\*|[0-7](?:[,-][0-7])*)$").find(regra.trim()) ?: return null; val (mi, h, d) = m.destructured; if (mi.toInt() > 59 || h.toInt() > 23) return null
    val dias = if (d == "*") (0..6).toList() else d.split(',').flatMap { p -> val x = p.split('-').map { it.toInt() }; if (x.size == 2) (x[0]..x[1]).toList() else x }.map { it % 7 }.distinct().sorted(); return Hora(dias, "%02d:%02d".format(h.toInt(), mi.toInt())).takeIf { dias.isNotEmpty() } }
fun proximaVez(h: Hora, agora: LocalDateTime): LocalDateTime { val (a, b) = h.hora.split(':').map { it.toInt() }; for (i in 0L..7) { val d = agora.toLocalDate().plusDays(i); val q = d.atTime(a, b); if (daSemana(d) in h.dias && q.isAfter(agora)) return q }; return agora }
/** "hoje, 23h", "amanhã, 8h", "sex, 15, 8h" */
fun quandoVai(q: LocalDateTime, hoje: LocalDate): String { val d = q.toLocalDate(); val h = horaCurta("%02d:%02d".format(q.hour, q.minute)); return when (d) { hoje -> "hoje, $h"; hoje.plusDays(1) -> "amanhã, $h"; else -> "${DIA_CURTO[daSemana(d)]}, ${d.dayOfMonth}, $h" } }
fun quandoVai(ms: Long, hoje: LocalDate) = quandoVai(LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), SP), hoje)
fun somaMinutos(h: String, d: Int): String { val m = Math.floorMod(h.take(2).toInt() * 60 + h.takeLast(2).toInt() + d, 1440); return "%02d:%02d".format(m / 60, m % 60) }

private val DIAS_ESCRITOS = Regex(",?\\s*(?:e\\s+)?((?:tod[oa]s?(?: os| as)?|n[oa]s?|cada|de|às|as|à)\\s+)?(dias? (?:úteis|útil|uteis|util)|dias?|domingos?|segundas?(?:-feira)?|terças?(?:-feira)?|tercas?(?:-feira)?|quartas?(?:-feira)?|quintas?(?:-feira)?|sextas?(?:-feira)?|sábados?|sabados?|fim de semana|durante a semana)(?![a-zà-ú])", RegexOption.IGNORE_CASE)
private val HORA_ESCRITA = Regex(",?\\s*((?:às|as|à|de|pela|ao)\\s+)?(\\d{1,2}\\s*(?:h|:)\\s*\\d{0,2}|meio[- ]dia|manhã|manha|tarde|noite|cedo)(?![a-zà-ú])", RegexOption.IGNORE_CASE)
/** "Todo domingo às 23h, revise a memória": separa o quando do que fazer. Não entende "todo dia 5" nem "a cada duas horas": aí falta o dia, e a tela pergunta. */
fun entende(s: String): Entendido {
    val t = norm(s); val dias = when { Regex("dias? ut(il|eis)|durante a semana").containsMatchIn(t) -> listOf(1, 2, 3, 4, 5); "fim de semana" in t -> listOf(0, 6); Regex("tod[oa]s? (os )?dias?\\b(?! \\d)|diariamente").containsMatchIn(t) -> (0..6).toList(); else -> DIA.indices.filter { Regex("\\b${norm(DIA[it])}").containsMatchIn(t) }.ifEmpty { null } }
    val m = Regex("(\\d{1,2})\\s*(?:h|:)\\s*(\\d{2})?").find(t); val hora = when { m != null && m.groupValues[1].toInt() < 24 && m.groupValues[2].let { it.isEmpty() || it.toInt() < 60 } -> "%02d:%s".format(m.groupValues[1].toInt(), m.groupValues[2].ifEmpty { "00" }); Regex("meio.dia").containsMatchIn(t) -> "12:00"; Regex("de manha|cedo").containsMatchIn(t) -> "08:00"; Regex("a tarde|de tarde").containsMatchIn(t) -> "15:00"; Regex("a noite|de noite").containsMatchIn(t) -> "20:00"; else -> null }
    var r = s; if (dias != null) r = r.replace(DIAS_ESCRITOS, " "); if (hora != null) r = r.replace(HORA_ESCRITA, " ")
    r = r.replace(Regex("\\s{2,}"), " ").replace(Regex("^[\\s,.;:]+|[\\s,;:]+$"), "").replace(Regex("^e\\s+", RegexOption.IGNORE_CASE), "").replace(Regex("^(me\\s+)?(lembr\\w*|avis\\w*)\\s+(de|que)\\s+", RegexOption.IGNORE_CASE), "").trim()
    val nome = r.split(Regex("[,.;]"))[0].split(' ').take(5).joinToString(" ").replace(Regex("\\s+(o|a|os|as|de|do|da|e|em|na|no|que|um|uma)$", RegexOption.IGNORE_CASE), "")
    return Entendido(dias, hora, maiuscula(r), maiuscula(nome))
}

/* ---------- busca: nome simples, sinônimo ou nome técnico ---------- */
private val SINONIMOS = mapOf("rami.modelo" to "modelo da rami claude ia", "rami.raciocinio" to "raciocinio esforco", "agentes.modelo" to "agente ia", "agentes.raciocinio" to "esforco", "delegation.model" to "subagente", "model.default" to "padrao do hermes", "agent.reasoning_effort" to "esforco", "fallback_providers" to "reserva falhar cair fallback", "auxiliary.compression.model" to "apoio", "auxiliary.title_generation.model" to "apoio nome", "auxiliary.vision.model" to "apoio foto", "auxiliary.approval.model" to "apoio permissao", "conversa.modo" to "permissao aprovacao ok", "approvals.mode" to "permissao aprovacao fora", "regras.sempre" to "regra aprovacao", "command_allowlist" to "regra liberar", "approvals.deny" to "regra barrar proibir", "approvals.cron_mode" to "cron", "approvals.timeout" to "expira prazo", "security.redact_secrets" to "sigilo segredo", "security.website_blocklist" to "site internet", "controle.rami" to "sozinha autonomia", "terminal.timeout" to "demora", "terminal.backend" to "docker isolado", "browser.profile" to "site conta", "web.backend" to "internet google", "skills.write_approval" to "guia", "curator.interval_hours" to "arquivar limpar", "memory.memory_enabled" to "lembrar", "memory.write_approval" to "guardar", "memory.memory_char_limit" to "tamanho limite", "compression.enabled" to "conversa longa compressao", "compression.threshold" to "conversa longa compressao", "cron.catch_up_missed" to "cron atrasada", "cron.allow_agent_scheduling" to "cron", "app.max_agentes" to "quantos agentes limite simultaneo", "delegation.max_concurrent_children" to "quantos agentes subagentes limite", "delegation.max_spawn_depth" to "niveis subagentes", "agent.max_turns" to "limite acoes", "delegation.child_timeout_seconds" to "travado subagente", "agent.gateway_timeout" to "travado tempo", "copia.fora" to "backup nuvem senha", "logging.level" to "log", "checkpoints.enabled" to "voltar arquivo", "sessions.auto_prune" to "apagar antigas", "agent.service_tier" to "rapido", "tool_loop_guardrails.enabled" to "loop", "memory.provider" to "nuvem", "hooks" to "automatico", "webhooks" to "site")
private val VAZIAS = setOf("de", "da", "do", "que", "os", "as", "um", "uma", "para", "como", "quantos", "quanto", "qual", "e", "o", "a")
/** Guarda os textos já sem acento: a busca roda a cada letra. */
class BuscaDeAjuste(l: List<Ajuste>) {
    private class Ficha(val a: Ajuste, val nome: String, val tec: String, val resto: String)
    private val fichas = l.map { Ficha(it, norm(it.nome), norm(it.tecnico + " " + it.id), norm("${SINONIMOS[it.id].orEmpty()} ${it.descr} ${if (it.id.startsWith("fer.")) "ferramenta" else ""}")) }
    private fun peso(alvo: String, p: String): Double { var i = alvo.indexOf(p); while (i >= 0) { if (i == 0 || !alvo[i - 1].isLetterOrDigit()) return 2.0; i = alvo.indexOf(p, i + 1) }; val s = p.removeSuffix("s").removeSuffix("e"); return if (s.length > 2 && s != p && peso(alvo, s) > 0) 1.6 else 0.0 }
    fun acha(q: String, max: Int = 7): List<Ajuste> { val ps = palavras(q); if (ps.isEmpty()) return emptyList()
        return fichas.mapNotNull { f -> var s = 0.0; for (p in ps) { val x = maxOf(peso(f.nome, p) * 3, peso(f.tec, p) * 2, peso(f.resto, p)); if (x == 0.0) return@mapNotNull null; s += x + if (f.nome.startsWith(p)) 2 else 0 }; f.a to s }.sortedByDescending { it.second }.take(max).map { it.first } }
    companion object { fun palavras(q: String) = norm(q).split(Regex("[\\s.,;]+")).filter { it.length > 1 && it !in VAZIAS } }
}

/** Uma chave do Avançado, das que o Hermes aceita. */
@Immutable class Chave(val chave: String, val grupo: String, val tipo: String, val valor: JsonElement, val padrao: JsonElement, val mudada: Boolean, val muda: Boolean, val vale: String, val valeTexto: String, val opcoes: List<JsonElement>, val ajuste: String) {
    val senha get() = tipo == "senha"; val busca = norm(chave)
    fun com(v: JsonElement) = Chave(chave, grupo, tipo, v, padrao, v != padrao, muda, vale, valeTexto, opcoes, ajuste)
}
fun lerChave(o: JsonObject) = Chave(o.txt("chave"), o.txt("grupo"), o.txt("tipo"), o["valor"] ?: JsonNull, o["padrao"] ?: JsonNull, o.sim("mudada"), o.sim("muda"), o.txt("vale"), o.txt("vale_texto"), o["opcoes"].lista().orEmpty(), o.txt("ajuste"))
fun emTexto(v: JsonElement): String = when (v) { is JsonNull -> "automático"; is JsonPrimitive -> if (v.isString) v.content.ifEmpty { "automático" } else v.booleanOrNull?.let { if (it) "ligado" else "desligado" } ?: v.content; is JsonArray -> if (v.isEmpty()) "nenhum" else v.joinToString(", ") { emTexto(it) }; is JsonObject -> if (v.isEmpty()) "nenhum" else "${v.size} dentro" }

/* ---------- o que mudou num texto ---------- */
enum class Linha3 { IGUAL, NOVA, SAIU }
/** Linha por linha, juntando as vizinhas do mesmo tipo. */
fun oQueMudou(antes: String, agora: String): List<Pair<Linha3, String>> { val a = antes.trim().lines(); val b = agora.trim().lines(); val n = a.size; val m = b.size; val t = Array(n + 1) { IntArray(m + 1) }
    // o número de um item da lista muda quando outro entra antes dele: não conta como mudança
    fun chave(x: String) = x.trim().replace(Regex("^\\d+[.)] "), "");
         val ca = a.map(::chave); val cb = b.map(::chave)
    for (i in n - 1 downTo 0) for (j in m - 1 downTo 0) t[i][j] = if (ca[i] == cb[j]) t[i + 1][j + 1] + 1 else maxOf(t[i + 1][j], t[i][j + 1])
    val r = ArrayList<Pair<Linha3, String>>(); var i = 0; var j = 0
    fun poe(q: Linha3, x: String) { val u = r.lastOrNull(); if (u?.first == q) r[r.size - 1] = q to u.second + "\n" + x else r += q to x }
    while (i < n || j < m) if (i < n && j < m && ca[i] == cb[j]) { poe(Linha3.IGUAL, b[j]); i++; j++ } else if (i < n && (j == m || t[i + 1][j] >= t[i][j + 1])) { poe(Linha3.SAIU, a[i]); i++ } else { poe(Linha3.NOVA, b[j]); j++ }
    return r.filter { it.second.isNotBlank() } }
/** "ontem", "sex, 8": só o dia, para o fim de uma linha. */
fun quandoCurto(ms: Long, hoje: LocalDate) = if (ms <= 0) "nunca" else when (diaDe(ms)) { hoje -> "hoje"; hoje.minusDays(1) -> "ontem"; else -> quandoFoi(ms, hoje) }
