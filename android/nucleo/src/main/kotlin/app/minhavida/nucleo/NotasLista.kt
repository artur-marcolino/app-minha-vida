package app.minhavida.nucleo

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/* A lista de notas do app novo: prévia, datas, seções por mês, busca com o trecho, ordem dos grupos e o conflito. Tradução de notas/regras.js do protótipo. */
private val MULTI = RegexOption.MULTILINE
private val P_CERCA = Regex("^\\s*```.*$", MULTI); private val P_SEPARA = Regex("^[\\s|:-]+$", MULTI); private val P_TABELA = Regex("^\\s*\\|(.*)\\|\\s*$", MULTI); private val P_BARRA = Regex("\\s*\\|\\s*"); private val P_RECUO = Regex("^\\s+", MULTI); private val P_NUM = Regex("^(\\d+[.)]|>) ", MULTI)
private val P_TITULO = Regex("^#{1,6} ", MULTI); private val P_CAIXA = Regex("^- \\[[ xX]\\] ", MULTI); private val P_ITEM = Regex("^- ", MULTI); private val P_IMG = Regex("!\\[([^\\]]*)\\]\\([^)]*\\)"); private val P_LINK = Regex("\\[([^\\]]+)\\]\\([^)]*\\)"); private val FIM_FRASE = Regex("[.:;?!]$")
/** O texto sem as marcas do markdown. */
fun textoPuro(md: String): String = md.replace(P_CERCA, "").replace(P_SEPARA, "").replace(P_TABELA) { it.groupValues[1].trim().replace(P_BARRA, ", ") }.replace(P_RECUO, "").replace(P_NUM, "").replace("~~", "").replace(P_TITULO, "").replace(P_CAIXA, "").replace(P_ITEM, "").replace(P_IMG, "$1").replace("**", "").replace(P_LINK, "$1")
/** A segunda linha da lista: o começo do texto, sem os títulos. */
fun previaLimpa(corpo: String): String { val c = corpo.take(4000); return textoPuro(c.split('\n').filter { it.isNotBlank() && !it.startsWith("#") }.joinToString("\n").ifEmpty { c }).split('\n').joinToString(" ") { if (FIM_FRASE.containsMatchIn(it)) it else "$it." }.replace(Regex("^\\.$"), "").take(160) }

private fun momento(ms: Long): LocalDateTime? = if (ms <= 0) null else runCatching { Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDateTime() }.getOrNull()
/** "hoje", "ontem", "seg, 11", "9 jan", "22 dez 26". */
fun quandoDaNota(ms: Long, hoje: LocalDate): String { val d = momento(ms)?.toLocalDate() ?: return ""; val k = ChronoUnit.DAYS.between(d, hoje)
    return if (k <= 0) "hoje" else if (k == 1L) "ontem" else if (k < 7) "${SEMANA[d.dow].take(3)}, ${d.dayOfMonth}" else "${d.dayOfMonth} ${MESES[d.monthValue - 1].take(3)}" + if (d.year != hoje.year) " ${"%02d".format(d.year % 100)}" else "" }
/** "hoje às 10:40", embaixo do título. */
fun quandoCompleto(ms: Long, hoje: LocalDate): String = momento(ms)?.let { "${quandoDaNota(ms, hoje)} às %02d:%02d".format(it.hour, it.minute) } ?: ""
/** "Hoje", "Esta semana" (de domingo para cá), "Janeiro", "Dezembro de 2026". Use quando houver mais de 14 notas; as fixadas vêm antes, à parte. */
fun secaoPorMes(ms: Long, hoje: LocalDate): String { val d = momento(ms)?.toLocalDate() ?: return "Sem data"; val k = ChronoUnit.DAYS.between(d, hoje)
    return if (k <= 0) "Hoje" else if (k <= hoje.dow) "Esta semana" else MESES[d.monthValue - 1].replaceFirstChar { it.uppercase() } + if (d.year != hoje.year) " de ${d.year}" else "" }

class NotaAchada(val nota: JsonObject, /** o pedaço do texto onde achou, ou a prévia */ val trecho: String)
/** A nota pronta para procurar. Tirar as marcas de trezentas notas a cada letra digitada custava três quadros; assim custa só na primeira. */
private class Pronta(val titulo: String, val texto: String, val semAcento: String)
private val prontas = java.util.Collections.synchronizedMap(java.util.WeakHashMap<JsonObject, Pronta>())
private fun pronta(n: JsonObject): Pronta = prontas[n] ?: Normalizer.normalize(textoPuro(n.txt("body")), Normalizer.Form.NFC).replace(LINHAS, " · ").let { p -> Pronta(norm(Normalizer.normalize(n.txt("title"), Normalizer.Form.NFC)), p, norm(p)) }.also { prontas[n] = it }
private val LINHAS = Regex("\\n+")
/** Título que começa com o que ele escreveu, depois título que contém, depois texto. Sem acento nem maiúscula. */
fun procurarNotas(notas: List<JsonObject>, q: String): List<NotaAchada> {
    val k = norm(q.trim()); if (k.isEmpty()) return emptyList()
    return notas.mapNotNull { n ->
        val x = pronta(n); val p = x.texto; val i = x.titulo.indexOf(k); val j = x.semAcento.indexOf(k); if (i < 0 && j < 0) return@mapNotNull null
        val trecho = if (j < 0) previaLimpa(n.txt("body")) else { val a = maxOf(0, j - 22); val ini = if (a > 0) p.indexOf(' ', a).let { if (it < 0) a else it + 1 } else 0; (if (ini > 0) "… " else "") + p.substring(minOf(ini, j, p.length), minOf(j + k.length + 60, p.length)) }
        (if (i == 0) 0 else if (i > 0) 1 else 2) to NotaAchada(n, trecho)
    }.sortedBy { it.first }.map { it.second }
}
/** Onde o que ele procura aparece no texto, para acender. */
fun acharEm(s: String, q: String): List<IntRange> { val k = norm(q.trim()); if (k.isEmpty()) return emptyList(); val a = norm(s); return buildList { var j = a.indexOf(k); while (j >= 0 && j + k.length <= s.length) { add(j until j + k.length); j = a.indexOf(k, j + k.length) } } }

/** A caixa "Anotar": a primeira linha é o título; frase comprida vira texto, com as seis primeiras palavras de título. Devolve título e corpo. */
fun lerAnotacao(escrito: String): Pair<String, String> { val s = escrito.trim(); if (s.isEmpty()) return "" to ""; val l = s.split('\n'); val t = l[0].trim()
    return if (t.length > 70) t.split(Regex("\\s+")).take(6).joinToString(" ") to s else t.replaceFirstChar { it.uppercase(PT) } to l.drop(1).joinToString("\n").trim() }

/* ---------- grupos na ordem dele: "ord" dentro do grupo ---------- */
/** Os que ele arrumou, na ordem; os outros depois, em ordem alfabética. */
fun gruposEmOrdem(doc: JsonObject?): List<JsonObject> = gruposDeNotas(doc).sortedBy { it.num("ord") ?: 1e9 }
fun arrumarGrupos(doc: JsonObject, ids: List<String>): JsonObject = doc.com("groups" to JsonArray(doc["groups"].lista().orEmpty().map { g -> g.obj()?.let { o -> ids.indexOf(o.id).takeIf { it >= 0 }?.let { o.com("ord" to it) } } ?: g }))

/* ---------- dois aparelhos mudaram o mesmo trecho ---------- */
/**
 * As duas versões ficam no texto, uma embaixo da outra (a 1.7.0 e a web mostram assim), e o campo "conf" da nota diz quais trechos são:
 * [{ a, b, em }] = a de um aparelho, a do outro e a hora da outra. Resolver tira o que ele não quis.
 */
class ConflitoNota(val indice: Int, /** onde o trecho começa no corpo */ val inicio: Int, val fim: Int, val a: String, val b: String, /** quando a versão b foi escrita */ val em: Long, /** quando a versão a foi escrita; 0 = não se sabe */ val quandoA: Long = 0, /** em que aparelho a versão a foi escrita (ESTE_APARELHO de lá); vazio = não se sabe */ val aparelhoA: String = "")
/** "celular" ou "computador": vai escrito no conflito, para dizer de onde veio cada versão. */
@Volatile var ESTE_APARELHO = ""
enum class Escolha { A, B, OS_DOIS }
private fun lugar(corpo: String, a: String, b: String): Int { val x = "$a\n$b"; var i = corpo.indexOf(x); while (i >= 0) { if ((i == 0 || corpo[i - 1] == '\n') && (i + x.length == corpo.length || corpo[i + x.length] == '\n')) return i; i = corpo.indexOf(x, i + 1) }; return -1 }
/** Os que ainda dá para escolher: se ele já mexeu no trecho, considera-se resolvido. */
fun conflitosDaNota(nota: JsonObject): List<ConflitoNota> = nota["conf"].lista().orEmpty().mapIndexedNotNull { i, v -> val c = v.obj() ?: return@mapIndexedNotNull null; val a = c.txt("a"); val b = c.txt("b"); val p = lugar(nota.txt("body"), a, b); if (p < 0) null else ConflitoNota(i, p, p + a.length + 1 + b.length, a, b, c.longo("em"), c.longo("ea"), c.txt("de")) }
fun resolverConflito(nota: JsonObject, c: ConflitoNota, escolha: Escolha, agora: Long): JsonObject {
    val body = nota.txt("body"); val fica = when (escolha) { Escolha.A -> c.a; Escolha.B -> c.b; Escolha.OS_DOIS -> null }; val resto = nota["conf"].lista().orEmpty().filterIndexed { i, _ -> i != c.indice }
    return nota.com("body" to if (fica == null) body else body.replaceRange(c.inicio, c.fim, fica), "conf" to resto.ifEmpty { null }, "updated" to agora)
}
internal fun comConflitos(nota: JsonObject, j: Juncao, em: Long, meu: Long = 0): JsonObject { val novos = j.trechos.filter { (a, b) -> a.isNotEmpty() && b.isNotEmpty() }.map { (a, b) -> objeto("a" to a, "b" to b, "em" to em).com("ea" to meu.takeIf { it > 0 }, "de" to ESTE_APARELHO.ifEmpty { null }) }; return if (novos.isEmpty()) nota else nota.com("conf" to JsonArray(nota["conf"].lista().orEmpty() + novos)) }
/** Na sincronização: onde os dois lados mudaram o texto da mesma nota, junta linha por linha em vez de ficar com um só. */
internal fun juntarNotas(base: JsonObject?, meu: JsonObject, deles: JsonObject, junto: JsonObject): JsonObject {
    fun porId(d: JsonObject?) = d?.get("items").lista().orEmpty().mapNotNull { it.obj() }.associateBy { it.id }
    val b = porId(base); val m = porId(meu); val t = porId(deles)
    return junto.com("items" to JsonArray(junto["items"].lista().orEmpty().map { x -> val n = x.obj() ?: return@map x; val nm = m[n.id]; val nt = t[n.id]; if (nm == null || nt == null) return@map x
        val cb = b[n.id]?.txt("body").orEmpty(); val cm = nm.txt("body"); val ct = nt.txt("body"); if (cm == ct || cm == cb || ct == cb) return@map x
        val j = juntarTexto(cb, cm, ct); comConflitos(n.com("body" to j.texto), j, nt.longo("updated"), nm.longo("updated")) }))
}
