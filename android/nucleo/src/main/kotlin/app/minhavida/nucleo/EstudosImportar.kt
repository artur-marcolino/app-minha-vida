package app.minhavida.nucleo

import kotlinx.serialization.json.JsonObject

/* Importar e exportar cards em texto: tradução de estudos-importar.js. Um card por linha, "pergunta ; resposta ; etiquetas". */
const val MODELO_IMPORTAR = """# Modelo para importar cards no Minha Vida
# Um card por linha: frente ; verso ; etiquetas (as etiquetas são opcionais)
# Também vale separar com | ou com tab. Linhas que começam com # são ignoradas.
Capital da França ; Paris ; geografia
to look forward to ; estar ansioso por ; inglês
Quem escreveu Dom Casmurro? ; Machado de Assis ; literatura
# Para esconder uma parte do texto, use {{c1::...}} (vira um card de omissão):
O coração humano tem {{c1::quatro}} cavidades
"""

/** t = "c" quando a linha tem omissão; "" quando o tipo é o escolhido na tela. */
data class LinhaImportada(val t: String, val f: String, val b: String, val tags: List<String>)
class Importacao(val itens: List<LinhaImportada>, /** linhasDoTexto sem resposta */ val ruins: List<Int>, val separador: String?)

private val CABECALHO = Regex("^#([a-z ]+):(.*)$", RegexOption.IGNORE_CASE)
private val SEPARADORES = mapOf("tab" to "\t", "semicolon" to ";", "comma" to ",", "pipe" to "|", "space" to " ", "colon" to ":")
private val SOM = Regex("\\[sound:[^\\]]*\\]")
private val COLUNA_FRENTE = Regex("(pergunta|frente|front|question|termo|palavra|word|term)s?")
private val COLUNA_VERSO = Regex("(resposta|verso|back|answer|significado|traducao|definicao|meaning|definition)s?")

private fun linhasDoTexto(s: String, sep: String?, aspas: Boolean): List<List<String>> {
    if (!aspas) return s.split('\n').map { if (sep != null) it.split(sep) else listOf(it) }
    val out = ArrayList<List<String>>(); var row = ArrayList<String>(); val f = StringBuilder(); var i = 0; var dentro = false; var comeco = true
    fun campo() { row.add(f.toString()); f.clear() }
    while (i < s.length) {
        val ch = s[i]
        if (dentro) { if (ch == '"') { if (s.getOrNull(i + 1) == '"') { f.append('"'); i += 2; continue }; dentro = false; i++; continue }; f.append(ch); i++; continue }
        if (comeco && ch == '"' && f.toString().apararJs().isEmpty()) { dentro = true; comeco = false; f.clear(); i++; continue }
        if (sep != null && s.startsWith(sep, i)) { campo(); i += sep.length; comeco = true; continue }
        if (ch == '\n') { campo(); out += row; row = ArrayList(); i++; comeco = true; continue }
        f.append(ch); i++; if (ch != ' ') comeco = false
    }
    if (f.isNotEmpty() || row.isNotEmpty()) { campo(); out += row }
    return out
}

private val ENTIDADES = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ", "ndash" to "–", "mdash" to "—", "hellip" to "…", "ldquo" to "“", "rdquo" to "”", "lsquo" to "‘", "rsquo" to "’", "deg" to "°", "times" to "×", "middot" to "·", "rarr" to "→", "larr" to "←", "ordf" to "ª", "ordm" to "º", "ccedil" to "ç", "Ccedil" to "Ç", "ntilde" to "ñ", "Ntilde" to "Ñ")
private val ACENTUADA = Regex("([A-Za-z])(acute|grave|circ|tilde|uml)")
private val COMBINA = mapOf("acute" to "\u0301", "grave" to "\u0300", "circ" to "\u0302", "tilde" to "\u0303", "uml" to "\u0308")
/** O texto de um campo exportado em HTML pelo Anki. */
internal fun textoDoHtml(s: String): String = s.replace(Regex("<br[$BRANCO_JS]*/?>", RegexOption.IGNORE_CASE), "\n").replace(Regex("</(div|p|li)>", RegexOption.IGNORE_CASE), "\n").replace(Regex("<[^>]*>"), "")
    .replace(Regex("&(#[xX]?[0-9a-fA-F]+|[A-Za-z]+);")) { m ->
        val e = m.groupValues[1]
        if (e[0] == '#') (if (e[1] == 'x' || e[1] == 'X') e.drop(2).toIntOrNull(16) else e.drop(1).toIntOrNull())?.takeIf(Character::isValidCodePoint)?.let { String(Character.toChars(it)) } ?: m.value
        else ENTIDADES[e] ?: ACENTUADA.matchEntire(e)?.let { java.text.Normalizer.normalize(it.groupValues[1] + COMBINA[it.groupValues[2]], java.text.Normalizer.Form.NFC) } ?: m.value
    }.replace(Regex("\n{3,}"), "\n\n").apararJs()

fun lerImportacao(texto: String, csv: Boolean = false): Importacao {
    val txt = texto.removePrefix("\ufeff").replace(Regex("\r\n?"), "\n"); val ls = txt.split('\n')
    var i = 0; var sep: String? = null; var html = false; var cab = false; var colTags = 0
    while (i < ls.size) {
        val l = ls[i].apararJs(); val m = CABECALHO.find(l)
        if (m == null) { if (l.startsWith("#") || l.isEmpty()) { i++; continue }; break }
        val v = m.groupValues[2].apararJs(); cab = true
        when (m.groupValues[1].apararJs().lowercase()) { "separator" -> sep = SEPARADORES[v.lowercase()] ?: v.takeIf { it.length == 1 }; "html" -> html = v == "true"; "tags column" -> colTags = Regex("^[+-]?[0-9]+").find(v)?.value?.toIntOrNull() ?: 0 }
        i++
    }
    val resto = ls.drop(i).joinToString("\n"); var possiveis: List<String>? = null
    if (sep == null) {
        val amostra = resto.split('\n').filter { it.apararJs().isNotEmpty() && !it.apararJs().startsWith("#") }.take(80)
        possiveis = listOf("\t", ";", "|", " = ", " - ", " – ") + if (csv) listOf(",") else emptyList()
        var melhor = 0; for (c in possiveis) { val n = amostra.count { c in it }; if (n > melhor) { melhor = n; sep = c } }
    }
    // sem cabeçalho, cada linha usa o separador que tiver: dá para misturar ; e | no mesmo texto
    val rows = if (possiveis != null && sep != null && sep != ",") resto.split('\n').map { l -> (if (sep in l) sep else possiveis.find { it != "," && it in l })?.let { l.split(it) } ?: listOf(l) } else linhasDoTexto(resto, sep, cab || sep == ",")
    val itens = ArrayList<LinhaImportada>(); val ruins = ArrayList<Int>()
    rows.forEachIndexed { ri, r ->
        var fs = r.map { (if (html) textoDoHtml(it) else it.replace(SOM, "")).apararJs() }
        if (fs.all { it.isEmpty() } || fs[0].startsWith("#")) return@forEachIndexed
        if (ri == 0 && fs.size > 1 && COLUNA_FRENTE.matches(norm(fs[0])) && COLUNA_VERSO.matches(norm(fs[1]))) return@forEachIndexed
        var tags = emptyList<String>()
        if (colTags > 0 && colTags <= fs.size) { tags = fs[colTags - 1].split(ESPACOS_JS).filter { it.isNotEmpty() }; fs = fs.filterIndexed { k, _ -> k != colTags - 1 } }
        val f = fs.getOrElse(0) { "" }; val b = fs.getOrElse(1) { "" }; val tg = fs.getOrElse(2) { "" }
        if (colTags == 0 && tg.isNotEmpty()) tags = lerTags(tg, limpar = false)
        tags = tags.map { it.removePrefix("#").take(30) }.take(12)
        if (temOmissao(f)) itens += LinhaImportada("c", f, b, tags) else if (f.isNotEmpty() && b.isNotEmpty()) itens += LinhaImportada("", f, b, tags) else ruins += ri + 1 + i
    }
    return Importacao(itens, ruins, sep)
}

/** "verbos, #unidade-3" vira [verbos, unidade-3]. */
fun lerTags(s: String, limpar: Boolean = true): List<String> = s.split(Regex("[$BRANCO_JS,]+")).let { l -> if (limpar) l.map { it.removePrefix("#").take(30) }.filter { it.isNotEmpty() }.distinct().take(12) else l.filter { it.isNotEmpty() } }

fun frenteComparavel(f: String) = norm(semMarcas(f))

/** O que a importação faz no baralho: as notas novas e quantas já existiam. */
class PlanoImportar(val notas: List<JsonObject>, val repetidas: Int) { val cards get() = notas.sumOf { it.cards.size } }
fun planejarImportacao(imp: Importacao, tipo: String, baralho: String, cards: List<JsonObject>, agora: Long): PlanoImportar {
    val tem = cards.filter { it.txt("deck") == baralho }.mapTo(HashSet()) { frenteComparavel(it.txt("f")) }; var rep = 0; val out = ArrayList<JsonObject>()
    imp.itens.forEachIndexed { i, x ->
        if (!tem.add(frenteComparavel(x.f))) { rep++; return@forEachIndexed }
        out += comCards(objeto("id" to novoId() + i.toString(36), "deck" to baralho, "t" to x.t.ifEmpty { tipo }, "f" to x.f.take(4000), "b" to x.b.take(4000), "tags" to x.tags, "cr" to agora + i))
    }
    return PlanoImportar(out, rep)
}

/** O baralho em texto separado por tab, que o Anki também abre. */
fun exportarBaralho(id: String, cards: List<JsonObject>): String {
    fun q(v: String) = if (v.any { it == '\t' || it == '\n' || it == '"' }) "\"" + v.replace("\"", "\"\"") + "\"" else v
    return "#separator:tab\n#html:false\n#tags column:3\n" + cards.filter { it.txt("deck") == id }.joinToString("\n") { n -> listOf(n.txt("f"), n.txt("b"), textosDe(n["tags"]).joinToString(" ")).joinToString("\t", transform = ::q) } + "\n"
}
fun textosDe(v: kotlinx.serialization.json.JsonElement?): List<String> = v.lista().orEmpty().mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
fun nomeDeArquivo(nome: String) = (nome.replace(Regex("[\\\\/:*?\"<>|]+"), " ").apararJs().ifEmpty { "baralho" }) + ".txt"
