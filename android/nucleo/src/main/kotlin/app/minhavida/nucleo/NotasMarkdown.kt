package app.minhavida.nucleo

/*
 * Leitor de markdown, tradução de src/client/app/markdown.js (GFM). Em vez de HTML devolve blocos; NotasTest monta o HTML
 * do original a partir deles e compara. Só aceita links http, https e mailto: o resto vira texto.
 */
/** Um pedaço de texto com um estilo só. */
data class Trecho(val texto: String, val negrito: Boolean = false, val italico: Boolean = false, val riscado: Boolean = false, val codigo: Boolean = false, val link: String? = null)

enum class Alinhar { NENHUM, ESQUERDA, CENTRO, DIREITA }
sealed interface Bloco
class Titulo(val nivel: Int, val texto: List<Trecho>) : Bloco
/** As quebras de linha do texto ficam como \n. */
class Paragrafo(val texto: List<Trecho>) : Bloco
class Codigo(val lingua: String, val texto: String) : Bloco
class Citacao(val blocos: List<Bloco>) : Bloco
class Tabela(val alinhar: List<Alinhar>, val cabeca: List<List<Trecho>>, val linhas: List<List<List<Trecho>>>) : Bloco
class Lista(val numerada: Boolean, val inicio: Int) : Bloco { val itens = ArrayList<ItemLista>() }
/** caixa = marcada ou não (null: item comum); indice = a ordem dela entre as caixas do texto todo; linha = a linha no texto. */
class ItemLista(val caixa: Boolean?, val indice: Int, val linha: Int) { var texto: List<Trecho> = emptyList(); val filhas = ArrayList<Lista>() }
data object Divisoria : Bloco

private val URL_SEGURA = Regex("^(?:https?://|mailto:)", RegexOption.IGNORE_CASE)
private val COM_BRANCO = Regex("[\\s\\x00-\\x1f]")
fun linkSeguro(u: String): Boolean = u.isNotEmpty() && !COM_BRANCO.containsMatchIn(u) && URL_SEGURA.containsMatchIn(u)

private val TITULO_CONVERSA = Regex("[ \\t]*\\[\\[\\s*t[íi]tulo\\s*:[^\\]\\n]*\\]\\][ \\t]*", RegexOption.IGNORE_CASE)
private val TITULO_PARCIAL = Regex("\\[\\[(?:\\s*t(?:[íi](?:t(?:u(?:l(?:o(?:\\s*:[^\\]\\n]*\\]?)?)?)?)?)?)?)?$", RegexOption.IGNORE_CASE)
/** Para a conversa: tira o [[titulo: ...]] que a Rami põe no fim da resposta, mesmo pela metade. */
fun semTitulo(s: String): String = s.replace(TITULO_CONVERSA, "").replace(TITULO_PARCIAL, "").trimEnd()

/* ---------- dentro da linha ---------- */
// Marcas de um caractere no lugar das tags do original: abre e fecha negrito, itálico e riscado.
private const val N1 = '\u0002'; private const val N2 = '\u0003'; private const val I1 = '\u0004'; private const val I2 = '\u0005'; private const val R1 = '\u0006'; private const val R2 = '\u0007'
private val CONTROLES = Regex("[\\x00-\\x07]")
private val RISCADO = Regex("~~(?=\\S)(.+?)(?<=\\S)~~")
private val FORTE_ITALICO = Regex("\\*\\*\\*(?=\\S)(.+?)(?<=\\S)\\*\\*\\*")
private val FORTE = Regex("\\*\\*(?=\\S)(.+?)(?<=\\S)\\*\\*")
private val FORTE_SUB = Regex("(^|[^A-Za-z0-9_])__(?=\\S)(.+?)(?<=\\S)__(?=$|[^A-Za-z0-9_])")
private val ITALICO = Regex("(^|[^*])\\*(?!\\s|\\*)([^*\\n]+?)(?<!\\s)\\*(?!\\*)")
private val ITALICO_SUB = Regex("(^|[^A-Za-z0-9_])_(?!\\s|_)([^_\\n]+?)(?<!\\s)_(?=$|[^A-Za-z0-9_])")
private fun enfase(s: String): String = s.replace(RISCADO, "$R1$1$R2").replace(FORTE_ITALICO, "$N1$I1$1$I2$N2").replace(FORTE, "$N1$1$N2").replace(FORTE_SUB, "$1$N1$2$N2").replace(ITALICO, "$1$I1$2$I2").replace(ITALICO_SUB, "$1$I1$2$I2")

private val COD = Regex("``([^`\\n]+(?:`[^`\\n]+)*)``|`([^`\\n]+)`")
private val SOLTA = Regex("(?:https?://|mailto:)[^\\s<>\"'\\x01]+", RegexOption.IGNORE_CASE)
private val FICHA = Regex("\\x01T(\\d+)\\x01")

private class Ficha(val codigo: String? = null, val rotulo: String = "", val url: String = "")

private fun fechaDe(s: String, de: Int, abre: Char, fecha: Char): Int {
    var n = 0; var i = de
    while (i < s.length) { val c = s[i]; if (c == '\\' && i + 1 < s.length) { i += 2; continue }; if (c == abre) n++ else if (c == fecha && --n == 0) return i; i++ }
    return -1
}
private fun alvo(bruto: String): String { val u = bruto.trim().let { t -> t.indexOfFirst(Char::isWhitespace).let { if (it > 0) t.take(it) else t } }; return if (u.startsWith("<") && u.endsWith(">")) u.drop(1).dropLast(1) else u }
/** Pontuação colada no fim de um endereço solto não faz parte dele. */
private fun semSobra(url: String): String {
    var u = url
    while (u.isNotEmpty()) {
        val c = u.last()
        if (c in ".,;:!?") u = u.dropLast(1)
        else if (c == ')' && u.count { it == ')' } > u.count { it == '(' } || c == ']' && u.count { it == ']' } > u.count { it == '[' }) u = u.dropLast(1)
        else break
    }
    return u
}

fun lerLinha(linha: String): List<Trecho> {
    if (linha.isEmpty()) return emptyList()
    val fichas = ArrayList<Ficha>()
    fun guardar(f: Ficha): String { fichas += f; return "\u0001T${fichas.size - 1}\u0001" }
    var s = COD.replace(linha) { m -> guardar(Ficha(m.groups[1]?.value?.trim() ?: m.groupValues[2])) }
    val b = StringBuilder(); var i = 0
    while (i < s.length) {
        val img = s[i] == '!' && s.getOrNull(i + 1) == '['
        if (img || s[i] == '[') {
            val a = if (img) i + 1 else i; val f = fechaDe(s, a, '[', ']')
            if (f > a && s.getOrNull(f + 1) == '(') {
                val p = fechaDe(s, f + 1, '(', ')')
                if (p > f + 1) {
                    val rot = s.substring(a + 1, f); val url = alvo(s.substring(f + 2, p))
                    b.append(if (linkSeguro(url)) guardar(Ficha(rotulo = enfase(rot).ifEmpty { url }, url = url)) else if (img) rot.ifEmpty { url } else enfase(rot))
                    i = p + 1; continue
                }
            }
        }
        b.append(s[i++])
    }
    s = SOLTA.replace(b.toString()) { m -> val u = semSobra(m.value); if (!linkSeguro(u)) m.value else guardar(Ficha(rotulo = if (u.startsWith("mailto:")) u.drop(7) else u, url = u)) + m.value.drop(u.length) }
    s = enfase(s)

    val out = ArrayList<Trecho>(); val t = StringBuilder(); var n = 0; var it = 0; var r = 0
    fun soltar(link: String?) { if (t.isNotEmpty()) { out += Trecho(t.toString(), n > 0, it > 0, r > 0, false, link); t.clear() } }
    fun percorrer(x: String, link: String?, fundo: Int) {
        var k = 0
        while (k < x.length) {
            when (val c = x[k]) {
                N1, N2, I1, I2, R1, R2 -> { soltar(link); when (c) { N1 -> n++; N2 -> n--; I1 -> it++; I2 -> it--; R1 -> r++; else -> r-- } }
                '\u0001' -> {
                    val m = FICHA.matchAt(x, k)
                    if (m == null) { k++; continue }
                    soltar(link)
                    val f = fichas[m.groupValues[1].toInt()]
                    if (f.codigo != null) out += Trecho(f.codigo, n > 0, it > 0, r > 0, true, link) else if (fundo < 3) percorrer(f.rotulo, f.url, fundo + 1)
                    k = m.range.last + 1; continue
                }
                else -> t.append(c)
            }
            k++
        }
        soltar(link)
    }
    percorrer(s, null, 0)
    return out
}

/* ---------- blocos ---------- */
private class L(val t: String, /** linha no texto original */ val n: Int)
private class Cerca(val c: Char, val n: Int, val lingua: String)

private val CERCA = Regex("^ {0,3}(`{3,}|~{3,})(.*)$"); private val FIM_CERCA = Regex("^ {0,3}(`{3,}|~{3,})\\s*$")
private val CABECA = Regex("^ {0,3}(#{1,6})\\s+(.*?)(?:\\s+#+)?\\s*$"); private val E_CABECA = Regex("^ {0,3}#{1,6}\\s+")
private val E_CITACAO = Regex("^ {0,3}>"); private val TIRA_CITACAO = Regex("^ {0,3}> ?")
private val RISCO = Regex("^ {0,3}(?:(?:-\\s*){3,}|(?:\\*\\s*){3,}|(?:_\\s*){3,})$")
private val SEPARA = Regex("^:?-+:?$"); private val BRANCO = Regex("\\s+")
private val PONTO = Regex("^( *)([-*+])\\s+(.*)$"); private val CAIXA = Regex("^\\[([ xX])\\]\\s+(.*)$"); private val NUMERO = Regex("^( *)(\\d{1,9})[.)]\\s+(.*)$")
private val FIM_DUPLO = Regex("  $")

private fun abreCerca(l: String): Cerca? { val m = CERCA.find(l) ?: return null; val c = m.groupValues[1][0]; val info = m.groupValues[2].trim(); return if (c == '`' && '`' in info) null else Cerca(c, m.groupValues[1].length, info.split(BRANCO)[0].take(30)) }
private fun fechaCerca(l: String, c: Cerca) = FIM_CERCA.find(l)?.groupValues?.get(1)?.let { it[0] == c.c && it.length >= c.n } == true
private fun celulas(l: String): List<String> {
    var s = l.trim(); if (s.startsWith("|")) s = s.drop(1); if (s.endsWith("|") && !s.endsWith("\\|")) s = s.dropLast(1)
    val out = ArrayList<String>(); val c = StringBuilder(); var cod = false; var i = 0
    while (i < s.length) {
        val x = s[i]
        if (x == '`') { cod = !cod; c.append(x) } else if (!cod && x == '\\' && s.getOrNull(i + 1) == '|') { c.append('|'); i++ } else if (!cod && x == '|') { out += c.trim().toString(); c.clear() } else c.append(x)
        i++
    }
    return out + c.trim().toString()
}
private fun separador(l: String?): List<Alinhar>? {
    if (l == null || '|' !in l) return null
    return celulas(l).map { t -> if (!SEPARA.matches(t)) return null; val e = t.startsWith(":"); val d = t.endsWith(":"); if (e && d) Alinhar.CENTRO else if (d) Alinhar.DIREITA else if (e) Alinhar.ESQUERDA else Alinhar.NENHUM }
}
private class Marca(val numerada: Boolean, val recuo: Int, val inicio: Int, val texto: String, val caixa: Boolean?)
private fun semTab(l: String): String { val n = l.indexOfFirst { it != '\t' }.let { if (it < 0) l.length else it }; return if (n == 0) l else "  ".repeat(n) + l.drop(n) }
private fun itemDe(l: String): Marca? {
    val e = semTab(l)
    PONTO.find(e)?.let { m -> val x = m.groupValues[3]; val c = CAIXA.find(x); return Marca(false, m.groupValues[1].length, 1, c?.groupValues?.get(2) ?: x, c?.let { it.groupValues[1] != " " }) }
    return NUMERO.find(e)?.let { m -> Marca(true, m.groupValues[1].length, m.groupValues[2].toInt(), m.groupValues[3], null) }
}
private fun juntarLinhas(l: List<String>): List<Trecho> = l.flatMapIndexed { i, x -> (if (i > 0) listOf(Trecho("\n")) else emptyList()) + lerLinha(x) }

private class Leitor {
    var caixas = 0
    private fun comeca(l: List<L>, i: Int): Boolean { val x = l[i].t; return x.isBlank() || abreCerca(x) != null || E_CABECA.containsMatchIn(x) || E_CITACAO.containsMatchIn(x) || RISCO.matches(x) || itemDe(x) != null || ('|' in x && separador(l.getOrNull(i + 1)?.t) != null) }

    fun blocos(l: List<L>, fundo: Int): List<Bloco> {
        val out = ArrayList<Bloco>(); var i = 0
        while (i < l.size) {
            val x = l[i].t
            if (x.isBlank()) { i++; continue }
            val cerca = abreCerca(x)
            if (cerca != null) {
                i++; val c = ArrayList<String>()
                while (i < l.size && !fechaCerca(l[i].t, cerca)) c += l[i++].t
                i++; out += Codigo(cerca.lingua, c.joinToString("\n")); continue
            }
            val cab = CABECA.find(x)
            if (cab != null) { out += Titulo(cab.groupValues[1].length, lerLinha(cab.groupValues[2])); i++; continue }
            val al = if ('|' in x) separador(l.getOrNull(i + 1)?.t) else null
            if (al != null) {
                val cs = celulas(x); val n = maxOf(al.size, cs.size); i += 2; val ls = ArrayList<List<List<Trecho>>>()
                fun fila(c: List<String>) = List(n) { lerLinha(c.getOrElse(it) { "" }) }
                while (i < l.size) { val r = l[i].t; if (r.isBlank() || '|' !in r || abreCerca(r) != null || E_CABECA.containsMatchIn(r) || E_CITACAO.containsMatchIn(r)) break; ls += fila(celulas(r)); i++ }
                out += Tabela(List(n) { al.getOrElse(it) { Alinhar.NENHUM } }, fila(cs), ls); continue
            }
            if (RISCO.matches(x)) { out += Divisoria; i++; continue }
            if (E_CITACAO.containsMatchIn(x)) {
                val q = ArrayList<L>()
                while (i < l.size && E_CITACAO.containsMatchIn(l[i].t)) { q += L(l[i].t.replaceFirst(TIRA_CITACAO, ""), l[i].n); i++ }
                out += Citacao(if (fundo < 6) blocos(q, fundo + 1) else listOf(Paragrafo(juntarLinhas(q.map { it.t })))); continue
            }
            if (itemDe(x) != null) { i = lista(l, i, out); continue }
            val p = ArrayList<String>()
            while (i < l.size) { if (p.isNotEmpty() && comeca(l, i)) break; p += l[i++].t.replace(FIM_DUPLO, "") }
            out += Paragrafo(juntarLinhas(p))
        }
        return out
    }

    private class Nivel(val lista: Lista, val recuo: Int) { var aberto: ItemLista? = null }
    private fun lista(l: List<L>, de: Int, out: MutableList<Bloco>): Int {
        val pilha = ArrayList<Nivel>(); var i = de
        fun abrir(m: Marca) { val n = Lista(m.numerada, m.inicio); val pai = pilha.lastOrNull()?.aberto; if (pai != null) pai.filhas += n else out += n; pilha += Nivel(n, m.recuo) }
        while (i < l.size) {
            val x = l[i].t
            if (x.isBlank()) { if (i + 1 < l.size && itemDe(l[i + 1].t) != null) { i++; continue }; break }
            val m = itemDe(x)
            if (m == null) {
                val a = pilha.lastOrNull()?.aberto; val e = semTab(x)
                if (a != null && e.length - e.trimStart(' ').length >= pilha.last().recuo + 2 && abreCerca(x) == null) { a.texto = a.texto + Trecho("\n") + lerLinha(x.trim()); i++; continue }
                break
            }
            if (pilha.isEmpty() || m.recuo >= pilha.last().recuo + 2) abrir(m)
            else {
                while (pilha.size > 1 && m.recuo < pilha.last().recuo) pilha.removeAt(pilha.lastIndex)
                if (m.numerada != pilha.last().lista.numerada) { pilha.removeAt(pilha.lastIndex); abrir(m) }
            }
            val it = ItemLista(m.caixa, if (m.caixa != null) caixas++ else -1, l[i].n).apply { texto = lerLinha(m.texto) }
            pilha.last().run { lista.itens += it; aberto = it }
            i++
        }
        return i
    }
}

private fun linhasDe(s: String) = s.replace("\r\n", "\n").replace('\r', '\n').split('\n')
fun lerMarkdown(texto: String): List<Bloco> = Leitor().blocos(linhasDe(texto).mapIndexed { i, x -> L(x.replace(CONTROLES, ""), i) }, 0)

private fun caixa(b: List<Bloco>, indice: Int): ItemLista? {
    for (x in b) when (x) {
        is Citacao -> caixa(x.blocos, indice)?.let { return it }
        is Lista -> for (i in x.itens) { if (i.indice == indice) return i; caixa(i.filhas, indice)?.let { return it } }
        else -> {}
    }
    return null
}
private val CAIXA_NA_LINHA = Regex("^((?:\\s*>)*\\s*[-*+]\\s+\\[)[ xX](?=\\])")
/** Marca ou desmarca a caixa de número indice (a ordem de ItemLista.indice) no texto. O resto não muda. */
fun marcarCaixa(texto: String, indice: Int, marcada: Boolean): String {
    val i = caixa(lerMarkdown(texto), indice) ?: return texto
    val l = linhasDe(texto).toMutableList()
    l[i.linha] = CAIXA_NA_LINHA.replace(l[i.linha]) { it.groupValues[1] + if (marcada) "x" else " " }
    return l.joinToString("\n")
}
