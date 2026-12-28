package app.minhavida.nucleo

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/* Regras das notas: src/client/app/pagina-notas.js, comandos.js (grupos) e eventos.js. NotasTest confere com o original. */

/** Grupos que valem, em ordem alfabética. Ficam no próprio documento das notas, em "groups". */
fun gruposDeNotas(doc: JsonObject?): List<JsonObject> = doc?.get("groups").lista().orEmpty().filterIsInstance<JsonObject>().filter { it.id.isNotEmpty() && it.txt("name").isNotBlank() }.sortedBy { norm(it.txt("name")) }
fun grupoDe(nota: JsonObject, grupos: List<JsonObject>): JsonObject? = nota.txt("grp").takeIf { it.isNotEmpty() }?.let { g -> grupos.find { it.id == g } }
fun nomeDeGrupo(s: String): String = s.trim().replace(Regex("\\s+"), " ").take(40)

fun ordenarNotas(l: List<JsonObject>): List<JsonObject> = l.sortedWith(compareBy<JsonObject> { !it.sim("pinned") }.thenByDescending { it.longo("updated") })

enum class SecaoNotas(val nome: String) { FIXADAS("Fixadas"), HOJE("Hoje"), SEMANA("Esta semana"), ANTES("Antes") }
private fun quando(ms: Long): LocalDateTime? = if (ms <= 0) null else runCatching { Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDateTime() }.getOrNull()
fun secaoDaNota(n: JsonObject, hoje: LocalDate): SecaoNotas {
    if (n.sim("pinned")) return SecaoNotas.FIXADAS
    val d = quando(n.longo("updated"))?.toLocalDate() ?: return SecaoNotas.ANTES
    return if (d >= hoje) SecaoNotas.HOJE else if (d >= hoje.minusDays(hoje.dow.toLong())) SecaoNotas.SEMANA else SecaoNotas.ANTES
}
/** A data curta da linha: hora se foi hoje, dia da semana se foi nesta semana, senão "22 dez". */
fun dataDaNota(ms: Long, secao: SecaoNotas, hoje: LocalDate): String {
    val t = quando(ms) ?: return ""; val d = t.toLocalDate(); val sem = SEMANA[d.dow].take(3).replaceFirstChar { it.uppercase() }
    return when {
        secao == SecaoNotas.HOJE -> "%02d:%02d".format(t.hour, t.minute)
        secao == SecaoNotas.SEMANA -> sem
        secao == SecaoNotas.FIXADAS && d >= hoje -> "Hoje"
        secao == SecaoNotas.FIXADAS && d >= hoje.minusDays(hoje.dow.toLong()) -> sem
        else -> curta(d) + if (d.year != hoje.year) " ${d.year}" else ""
    }
}
fun dataCompletaDaNota(ms: Long, hoje: LocalDate): String = quando(ms)?.let { curta(it.toLocalDate()) + (if (it.year != hoje.year) " ${it.year}" else "") + ", %02d:%02d".format(it.hour, it.minute) } ?: ""

private val BRANCOS = Regex("\\s+")
fun previaDaNota(corpo: String): String = corpo.take(4000).trim().replace(BRANCOS, " ").take(160)
/** Nome do arquivo na barra: "LISTA-DO-MERCADO.TXT". */
fun arquivoDaNota(titulo: String): String = titulo.trim().uppercase(PT).replace(Regex("\\s"), "-").ifEmpty { "SEM-TITULO" } + ".TXT"

enum class Formato { TITULO, LISTA, CAIXA }
private val INI_LISTA = Regex("^(?:- \\[[ xX]\\] |- )"); private val INI_TITULO_CAIXA = Regex("^(?:## |- \\[[ xX]\\] )"); private val INI_TITULO_LISTA = Regex("^(?:## |- )")
private val ITEM = Regex("^- (?!\\[[ xX]\\] )"); private val MARCADA = Regex("^- \\[[xX]\\] ")
/** Põe ou tira a marca na linha do cursor. Devolve o texto e a nova posição do cursor. */
fun formatarLinha(v: String, pos: Int, f: Formato): Pair<String, Int> {
    val ini = if (pos == 0) 0 else v.lastIndexOf('\n', pos - 1) + 1
    val fim = v.indexOf('\n', ini).let { if (it < 0) v.length else it }
    val l = v.substring(ini, fim)
    val n = when (f) {
        Formato.TITULO -> if (l.startsWith("## ")) l.drop(3) else "## " + l.replace(INI_LISTA, "")
        Formato.LISTA -> if (ITEM.containsMatchIn(l)) l.drop(2) else "- " + l.replace(INI_TITULO_CAIXA, "")
        Formato.CAIXA -> if (l.startsWith("- [ ] ")) "- [x] " + l.drop(6) else if (MARCADA.containsMatchIn(l)) l.drop(6) else "- [ ] " + l.replace(INI_TITULO_LISTA, "")
    }
    return v.replaceRange(ini, fim, n) to maxOf(ini, pos + n.length - l.length)
}

class Juncao(val texto: String, /** o mesmo trecho mudou dos dois lados: ficaram as duas versões */ val conflito: Boolean, /** as duas versões de cada trecho desses: a daqui e a de lá */ val trechos: List<Pair<String, String>> = emptyList())

/** Junta duas edições do mesmo texto, linha por linha, a partir de como ele era. Nada do que foi escrito some. */
fun juntarTexto(base: String, meu: String, deles: String): Juncao {
    if (meu == deles || deles == base) return Juncao(meu, false)
    if (meu == base) return Juncao(deles, false)
    val b = base.split('\n'); val m = meu.split('\n'); val d = deles.split('\n')
    val bm = pares(b, m); val bd = pares(b, d)
    val out = ArrayList<String>(); val trechos = ArrayList<Pair<String, String>>(); var i = 0; var j = 0; var k = 0
    fun trecho(fi: Int, fj: Int, fk: Int) {
        val x = b.subList(i, fi); val y = m.subList(j, fj); val z = d.subList(k, fk)
        when { y == z || z == x -> out += y; y == x -> out += z; else -> { trechos += y.joinToString("\n") to z.joinToString("\n"); out += y; out += z } }
    }
    for (l in b.indices) {
        val y = bm[l]; val z = bd[l]
        if (y < j || z < k) continue // esta linha não sobreviveu dos dois lados
        trecho(l, y, z); out += b[l]; i = l + 1; j = y + 1; k = z + 1
    }
    trecho(b.size, m.size, d.size)
    return Juncao(out.joinToString("\n"), trechos.isNotEmpty(), trechos)
}
/** Para cada linha de a, a linha igual de b na maior sequência comum; -1 se não ficou. */
private fun pares(a: List<String>, b: List<String>): IntArray {
    val r = IntArray(a.size) { -1 }
    var p = 0; while (p < a.size && p < b.size && a[p] == b[p]) { r[p] = p; p++ }
    var fa = a.size; var fb = b.size; while (fa > p && fb > p && a[fa - 1] == b[fb - 1]) { fa--; fb--; r[fa] = fb }
    val n = fa - p; val m = fb - p
    if (n == 0 || m == 0 || n.toLong() * m > 4_000_000) return r // texto enorme e todo diferente: o miolo conta como mudado
    val t = Array(n + 1) { IntArray(m + 1) }
    for (x in n - 1 downTo 0) for (y in m - 1 downTo 0) t[x][y] = if (a[p + x] == b[p + y]) t[x + 1][y + 1] + 1 else maxOf(t[x + 1][y], t[x][y + 1])
    var x = 0; var y = 0
    while (x < n && y < m) if (a[p + x] == b[p + y]) { r[p + x] = p + y; x++; y++ } else if (t[x + 1][y] >= t[x][y + 1]) x++ else y++
    return r
}
/** Onde o cursor fica quando o texto troca por baixo dele. */
fun cursorDepois(antes: String, depois: String, pos: Int): Int = if (antes.commonPrefixWith(depois).length >= pos) pos else (depois.length - (antes.length - pos)).coerceIn(0, depois.length)

/**
 * Grava uma edição na lista. base = o que o editor tinha lido; só o que mudou em relação a ela é gravado, e o texto é
 * juntado com o que estiver guardado agora. Nota que ainda não existe só entra se tiver algo escrito.
 */
class Gravada(val itens: List<JsonObject>, val titulo: String, val corpo: String, val conflito: Boolean)
fun gravarNota(itens: List<JsonObject>, id: String, baseTitulo: String, baseCorpo: String, titulo: String, corpo: String, agora: Long, seNova: JsonObject?): Gravada {
    val n = itens.find { it.id == id }
    if (n == null) {
        if (seNova == null || (titulo.isBlank() && corpo.isBlank())) return Gravada(itens, titulo, corpo, false)
        return Gravada(listOf(seNova.com("id" to id, "title" to titulo, "body" to corpo, "updated" to agora)) + itens, titulo, corpo, false)
    }
    val t0 = n.txt("title"); val c0 = n.txt("body")
    val t = if (titulo == baseTitulo) t0 else titulo
    val j = juntarTexto(baseCorpo, corpo, c0)
    val conflito = j.conflito || (titulo != baseTitulo && t0 != baseTitulo && t0 != titulo)
    if (t == t0 && j.texto == c0) return Gravada(itens, t, j.texto, conflito)
    val novo = n.com(*listOfNotNull(("title" to t).takeIf { t != t0 }, ("body" to j.texto).takeIf { j.texto != c0 }).toTypedArray(), "updated" to agora, "ex" to null).let { comConflitos(it, j, n.longo("updated"), agora) }
    return Gravada(itens.map { if (it === n) novo else it }, t, j.texto, conflito)
}

/** Apaga o grupo; as notas ficam, sem grupo. */
fun apagarGrupo(doc: JsonObject, id: String): JsonObject = doc.com(
    "groups" to JsonArray(doc["groups"].lista().orEmpty().filter { it.obj()?.id != id }),
    "items" to JsonArray(doc["items"].lista().orEmpty().map { n -> n.obj()?.takeIf { it.txt("grp") == id }?.com("grp" to null) ?: n }))
/** Devolve o grupo e as notas que eram dele e continuam sem grupo. */
fun devolverGrupo(doc: JsonObject, grupo: JsonObject, notas: Set<String>): JsonObject {
    val gs = doc["groups"].lista().orEmpty()
    return doc.com("groups" to JsonArray(if (gs.any { it.obj()?.id == grupo.id }) gs else gs + grupo),
        "items" to JsonArray(doc["items"].lista().orEmpty().map { n -> n.obj()?.takeIf { it.id in notas && it.txt("grp").isEmpty() }?.com("grp" to grupo.id) ?: n }))
}
