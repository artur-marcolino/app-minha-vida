package app.minhavida.nucleo

/*
 * Resposta digitada: compara com o verso com a tolerância do baralho (tradução de tyJudge, em estudos-sessao.js).
 * e: exata (só ignora maiúsculas); n: normal (acento, pontuação, alternativas e erros pequenos); f: flexível (também ordem das palavras,
 * artigos e alternativas com "ou"). Quem dá a nota é sempre a pessoa: a comparação só escolhe com qual resposta comparar e o que destacar.
 */
data class Comparacao(/** vazia, igual, aceita, quase ou diferente */ val tipo: String, /** a resposta mais próxima do que foi digitado */ val resposta: String)

private const val ALGARISMO = "[0-9]"
private val DIGITO_JS = Regex(ALGARISMO)
private val ASPAS = Regex("['’`´]")
private val FORA = Regex("[^\\p{L}\\p{N}]+")
private val LETRAS_JS = Regex("\\p{L}")
private val PARENTESE = Regex("[$BRANCO_JS]*\\([^)]*\\)[$BRANCO_JS]*")
private val BORDAS = Regex("^[$BRANCO_JS,;/.]+|[$BRANCO_JS,;/.]+\\z")
private val PARTES = Regex("[$BRANCO_JS]*;[$BRANCO_JS]*|,[$BRANCO_JS]+")
private val BARRA = Regex("[$BRANCO_JS]*/[$BRANCO_JS]*")
private val OU = Regex("[$BRANCO_JS]+(?:ou|or)[$BRANCO_JS]+", RegexOption.IGNORE_CASE)
private val TO = Regex("^to[$BRANCO_JS]+(?=[^$BRANCO_JS])", RegexOption.IGNORE_CASE)
private val VAZIAS = "o a os as um uma uns umas the an to el la los las un una le les une".split(' ').toSet()

private fun junto(s: String) = s.apararJs().replace(ESPACOS_JS, " ")
private fun chaveDigitada(s: String) = norm(s).replace(ASPAS, "").replace(FORA, " ").apararJs()
private fun semArtigos(s: String) = s.split(' ').filter { it !in VAZIAS }.joinToString(" ").ifEmpty { s }

private fun distancia(x: String, y: String, max: Int): Int {
    if (Math.abs(x.length - y.length) > max) return max + 1
    val a = x.take(200); val b = y.take(200); var p2: IntArray? = null; var p = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        val c = IntArray(b.length + 1); c[0] = i; var lo = i
        for (j in 1..b.length) {
            var v = minOf(p[j] + 1, c[j - 1] + 1, p[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) v = minOf(v, p2!![j - 2] + 1)
            c[j] = v; if (v < lo) lo = v
        }
        if (lo > max) return max + 1
        p2 = p; p = c
    }
    return p[b.length]
}
private fun palavra(a: String, b: String, f: Boolean): Boolean {
    if (a == b) return true
    if (DIGITO_JS.containsMatchIn(a + b)) return false
    val n = b.length
    if (n <= 4) return a.length == n && distancia(a, b, 1) == 1 && a.toList().sorted() == b.toList().sorted()
    val k = if (n <= 7) 1 else if (n <= 11) 2 else Math.round(n * if (f) .22 else .18).toInt()
    return distancia(a, b, k) <= k
}
private fun perto(t: String, e: String, f: Boolean): Boolean {
    if (t.isEmpty() || e.isEmpty()) return false
    if (t == e || t.replace(" ", "") == e.replace(" ", "")) return true
    val a = t.split(' '); val b = e.split(' ')
    return a.size == b.size && b.indices.all { palavra(a[it], b[it], f) }
}
private fun alternativas(bruto: String, f: Boolean): List<String> {
    val out = arrayListOf(junto(bruto))
    fun mais(x: String) { val s = junto(x).replace(BORDAS, ""); if (s.isNotEmpty() && chaveDigitada(s).length >= 2 && s !in out) out += s }
    val linhasDoTexto = bruto.split('\n').map { it.apararJs() }.filter { it.isNotEmpty() }; if (linhasDoTexto.size > 1) mais(linhasDoTexto[0])
    for (base in out.toList()) {
        mais(base.replace(PARENTESE, " "))
        val p = base.split(PARTES); if (p.size > 1) for (x in p) { mais(x); mais(x.replace(PARENTESE, " ")) }
        val b = base.split(BARRA); if (b.size > 1 && b.all { !DIGITO_JS.containsMatchIn(it) && LETRAS_JS.findAll(it).count() >= 2 }) b.forEach(::mais)
        if (f) { val o = base.split(OU); if (o.size > 1) o.forEach(::mais) }
    }
    for (a in out.toList()) if (TO.containsMatchIn(a)) mais(a.replace(TO, ""))
    return out
}

fun comparar(digitado: String, verso: String, tolerancia: String): Comparacao {
    val t = junto(digitado); val e = junto(verso)
    if (t.isEmpty()) return Comparacao("vazia", e)
    if (t.lowercase() == e.lowercase()) return Comparacao("igual", e)
    if (tolerancia == "e") return Comparacao("diferente", e)
    val f = tolerancia == "f"; val alts = alternativas(verso, f); val tn = chaveDigitada(t)
    for (a in alts) { val an = chaveDigitada(a); if (an.isNotEmpty() && (an == tn || an.replace(" ", "") == tn.replace(" ", ""))) return Comparacao("aceita", a) }
    if (f) for (a in alts) { val x = semArtigos(chaveDigitada(a)); val y = semArtigos(tn); if (x.isNotEmpty() && (x == y || x.split(' ').sorted() == y.split(' ').sorted())) return Comparacao("aceita", a) }
    var melhor = e; var md = 1_000_000_000
    for (a in alts) {
        val an = chaveDigitada(a)
        if (perto(tn, an, f) || (f && perto(semArtigos(tn), semArtigos(an), f))) return Comparacao("quase", a)
        val d = distancia(tn, an, 80); if (d < md) { md = d; melhor = a }
    }
    return Comparacao("diferente", melhor)
}

/** Letra a letra: o que há em cada texto e não no outro. true = igual nos dois. */
class Diferenca(val digitado: List<Pair<String, Boolean>>, val certo: List<Pair<String, Boolean>>)
fun diferenca(digitado: String, certo: String): Diferenca {
    fun letras(s: String): List<String> { val o = ArrayList<String>(); var i = 0; while (i < s.length && o.size < 300) { val n = Character.charCount(s.codePointAt(i)); o += s.substring(i, i + n); i += n }; return o }
    val a = letras(junto(digitado)); val b = letras(junto(certo)); val d = Array(a.size + 1) { IntArray(b.size + 1) }
    fun mesma(i: Int, j: Int) = a[i].lowercase() == b[j].lowercase()
    for (i in a.indices.reversed()) for (j in b.indices.reversed()) d[i][j] = if (mesma(i, j)) d[i + 1][j + 1] + 1 else maxOf(d[i + 1][j], d[i][j + 1])
    val x = ArrayList<Pair<String, Boolean>>(); val y = ArrayList<Pair<String, Boolean>>(); var i = 0; var j = 0
    while (i < a.size || j < b.size) {
        if (i < a.size && j < b.size && mesma(i, j)) { x += a[i++] to true; y += b[j++] to true }
        else if (j < b.size && (i >= a.size || d[i][j + 1] >= d[i + 1][j])) y += b[j++] to false
        else x += a[i++] to false
    }
    fun unir(l: List<Pair<String, Boolean>>) = l.fold(ArrayList<Pair<String, Boolean>>()) { o, p -> if (o.isNotEmpty() && o.last().second == p.second) o[o.lastIndex] = o.last().first + p.first to p.second else o += p; o }
    return Diferenca(unir(x), unir(y))
}
