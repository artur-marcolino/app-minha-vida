package app.minhavida.novo.notas

import app.minhavida.nucleo.*

/*
 * O texto de uma nota como ele vê e escreve: sem as marcas do markdown. O que é título, lista ou caixa fica guardado por linha; negrito e link, por trecho.
 * Aqui não há tela: cada tecla é uma função de "como estava" para "como fica". Provas: CorpoTest.
 * Linha que ele não tocou volta para o markdown exatamente como veio (orig).
 */
enum class Tipo { P, H, LI, OL, CX, CIT, /** imagem, tabela, código ou conflito: uma linha com um caractere só */ OBJ }
const val OBJETO = '\uFFFC'
/** marca: como a marca estava escrita ("###", "*", "2)"). cru: o markdown do objeto. orig: a linha inteira como veio; nulo depois que ele mexeu. */
data class Linha(val tipo: Tipo = Tipo.P, val nivel: Int = 0, val ok: Boolean = false, val marca: String = "", val cru: String = "", val orig: String? = null)
enum class Estilo { LINK, NEGRITO, RISCADO, ITALICO, CODIGO }
data class Marca(val ini: Int, val fim: Int, val estilo: Estilo, val url: String = "")

class Corpo(val texto: String, val linhas: List<Linha>, val marcas: List<Marca> = emptyList()) {
    /** Onde cada linha começa. */
    val inicios: IntArray by lazy(LazyThreadSafetyMode.NONE) { IntArray(linhas.size).also { v -> var p = 0; for (i in v.indices) { v[i] = p; p = texto.indexOf('\n', p).let { if (it < 0) texto.length + 1 else it + 1 } } } }
    fun linhaDe(p: Int): Int { val k = inicios.binarySearch(p); return if (k >= 0) k else -k - 2 }
    fun ini(i: Int) = inicios[i]; fun fim(i: Int) = if (i + 1 < inicios.size) inicios[i + 1] - 1 else texto.length; fun linha(i: Int) = texto.substring(ini(i), fim(i))
    fun com(linhas: List<Linha> = this.linhas, marcas: List<Marca> = this.marcas) = Corpo(texto, linhas, marcas)
    fun tem(a: Int, b: Int, e: Estilo): Boolean = if (a == b) marcas.any { it.estilo == e && it.ini < a && it.fim >= a } else { var p = a; for (m in marcas.filter { it.estilo == e }.sortedBy { it.ini }) if (m.ini <= p && m.fim > p) p = m.fim; p >= b || (p until b).all { q -> texto[q] == '\n' || texto[q] == OBJETO || marcas.any { it.estilo == e && q >= it.ini && q < it.fim } } }
    fun link(p: Int): Marca? = marcas.find { it.estilo == Estilo.LINK && p >= it.ini && p < it.fim }
    override fun equals(other: Any?) = other is Corpo && other.texto == texto && other.linhas == linhas && other.marcas == marcas
    override fun hashCode() = texto.hashCode(); override fun toString() = "Corpo(${texto.replace("\n", "⏎")}, $linhas, $marcas)"
}

/* ---------- markdown para a tela ---------- */
private val R_CERCA = Regex("^\\s*```"); private val R_TABELA = Regex("^\\s*\\|.*\\|\\s*$"); private val R_IMAGEM = Regex("^\\s*!\\[[^\\]]*\\]\\([^)\\s]+\\)\\s*$")
private val R_LINHA = Regex("^(\\s*)(?:(#{1,6}) (.*)|([-*+]) \\[([ xX])\\] ?(.*)|([-*+]) (.*)|(\\d{1,9}[.)]) (.*)|(>) ?(.*))$"); private val NO_MEIO = Regex("(?<=[\\p{L}\\p{N}])\\*(?=[\\p{L}\\p{N}])"); private const val ESTRELA = '\uE000'
private val R_SOLTA = Regex("(?:https?://|mailto:)[^\\s<>\"']+", RegexOption.IGNORE_CASE)

/** Uma linha de texto com as marcas de dentro já lidas. pos: onde ela vai começar. "2*3*4" não é itálico. */
private fun dentro(s: String, pos: Int, marcas: MutableList<Marca>): String {
    if (s.none { it in "*_~`[" } || "![" in s) return s
    val b = StringBuilder(); for (t in lerLinha(NO_MEIO.replace(s, ESTRELA.toString()))) { val x = t.texto.replace(ESTRELA, '*'); if (x.isEmpty()) continue; val a = pos + b.length; b.append(x); val z = pos + b.length; val l = t.link?.replace(ESTRELA, '*')
        fun poe(e: Estilo, u: String = "") { val k = marcas.indexOfLast { it.estilo == e && it.fim == a && it.url == u }; if (k >= 0) marcas[k] = marcas[k].copy(fim = z) else marcas += Marca(a, z, e, u) }
        if (t.negrito) poe(Estilo.NEGRITO); if (t.italico) poe(Estilo.ITALICO); if (t.riscado) poe(Estilo.RISCADO); if (t.codigo) poe(Estilo.CODIGO); if (l != null && l != x && l != "mailto:$x") poe(Estilo.LINK, l) }
    return b.toString()
}
/** Uma linha do markdown: o que ela é e o texto sem a marca. */
private fun lerUma(l: String): Pair<Linha, String> { val m = R_LINHA.matchEntire(l) ?: return Linha(orig = l) to l; val g = m.groupValues; val nv = (g[1].replace("\t", "  ").length / 2).coerceAtMost(2)
    return when { g[2].isNotEmpty() -> Linha(Tipo.H, marca = g[2], orig = l) to g[3]; g[4].isNotEmpty() -> Linha(Tipo.CX, nv, g[5] != " ", g[4], orig = l) to g[6]; g[7].isNotEmpty() -> Linha(Tipo.LI, nv, marca = g[7], orig = l) to g[8]; g[9].isNotEmpty() -> Linha(Tipo.OL, nv, marca = g[9], orig = l) to g[10]; else -> Linha(Tipo.CIT, orig = l) to g[12] } }

/** juntos: trechos do markdown (início e fim) que viram um objeto só, com o texto deles guardado como está: as duas versões de um conflito. */
fun lerCorpo(md: String, juntos: List<IntRange> = emptyList()): Corpo {
    if (juntos.isNotEmpty()) { var p = 0; val out = ArrayList<Corpo>(); for (r in juntos.sortedBy { it.first }) { if (r.first < p || r.last >= md.length) continue; if (r.first > p) out += lerCorpo(md.substring(p, r.first - 1)); out += Corpo(OBJETO.toString(), listOf(Linha(Tipo.OBJ, cru = md.substring(r)))); p = r.last + 2 }; if (p <= md.length) out += lerCorpo(md.substring(p)); return emendar(out) }
    val l = md.replace("\r\n", "\n").replace('\r', '\n').replace(OBJETO, ' ').split('\n'); val b = StringBuilder(); val ls = ArrayList<Linha>(); val ms = ArrayList<Marca>(); var i = 0
    while (i < l.size) { if (ls.isNotEmpty()) b.append('\n'); var j = i
        if (R_CERCA.containsMatchIn(l[i])) { j = i + 1; while (j < l.size && !R_CERCA.containsMatchIn(l[j])) j++; j = minOf(j, l.size - 1) } else if (R_TABELA.matches(l[i])) while (j + 1 < l.size && R_TABELA.matches(l[j + 1])) j++
        if (j > i || R_CERCA.containsMatchIn(l[i]) || R_TABELA.matches(l[i]) || R_IMAGEM.matches(l[i])) { ls += Linha(Tipo.OBJ, cru = l.subList(i, j + 1).joinToString("\n")); b.append(OBJETO) }
        else { val (q, x) = lerUma(l[i]); ls += q; b.append(dentro(x, b.length, ms)) }
        i = j + 1 }
    return Corpo(b.toString(), ls, ms)
}

/** Uma nota embaixo da outra. */
fun emendar(l: List<Corpo>): Corpo { val b = StringBuilder(); val ls = ArrayList<Linha>(); val ms = ArrayList<Marca>(); for (c in l) { if (ls.isNotEmpty()) b.append('\n'); val d = b.length; b.append(c.texto); ls += c.linhas; for (m in c.marcas) ms += m.copy(ini = m.ini + d, fim = m.fim + d) }; return if (ls.isEmpty()) Corpo("", listOf(Linha())) else Corpo(b.toString(), ls, ms) }

/* ---------- a tela para markdown ---------- */
/** O número de cada linha numerada (0 nas outras). Lista de dentro conta à parte e não interrompe a de fora. */
fun Corpo.numeros(): IntArray { val r = IntArray(linhas.size); val n = IntArray(4); for ((i, l) in linhas.withIndex()) if (l.tipo == Tipo.OL) { n[l.nivel] = if (n[l.nivel] == 0) maxOf(1, l.marca.dropLast(1).toIntOrNull() ?: 1) else n[l.nivel] + 1; r[i] = n[l.nivel]; for (k in l.nivel + 1..3) n[k] = 0 } else for (k in l.nivel..3) n[k] = 0; return r }
private val ORDEM = Estilo.entries
private fun Corpo.escreve(a: Int, b: Int, k: Int): String { if (a >= b) return ""; if (k == ORDEM.size) return texto.substring(a, b); val e = ORDEM[k]; val ms = marcas.filter { it.estilo == e && it.ini < b && it.fim > a }.sortedBy { it.ini }; if (ms.isEmpty()) return escreve(a, b, k + 1); val out = StringBuilder(); var p = a
    for (m in ms) { var x = maxOf(p, m.ini, a); var y = minOf(m.fim, b); while (x < y && texto[x].isWhitespace()) x++; while (y > x && texto[y - 1].isWhitespace()) y--; if (x >= y) continue; out.append(escreve(p, x, k + 1)); val s = escreve(x, y, k + 1)
        out.append(when (e) { Estilo.NEGRITO -> "**$s**"; Estilo.ITALICO -> "*$s*"; Estilo.RISCADO -> "~~$s~~"; Estilo.CODIGO -> texto.substring(x, y).let { if ('`' in it) "``$it``" else "`$it`" }; Estilo.LINK -> "[$s](${m.url})" }); p = y }
    return out.append(escreve(p, b, k + 1)).toString() }
private fun Corpo.linhaMd(i: Int, n: Int): String { val l = linhas[i]; val r = "  ".repeat(l.nivel); val x = escreve(ini(i), fim(i), 0); return when (l.tipo) { Tipo.P -> x; Tipo.H -> l.marca.ifEmpty { "##" } + " " + x; Tipo.LI -> r + l.marca.ifEmpty { "-" } + " " + x; Tipo.CX -> r + l.marca.ifEmpty { "-" } + (if (l.ok) " [x] " else " [ ] ") + x; Tipo.OL -> r + n + (l.marca.takeLast(1).ifEmpty { "." }) + " " + x; Tipo.CIT -> "> $x"; Tipo.OBJ -> l.cru } }
fun Corpo.md(de: Int = 0, ate: Int = linhas.size - 1): String { val ns = numeros(); val mexida = BooleanArray(linhas.size); var i = 0
    // numa lista em que ele mexeu, os números se acertam; nas outras, ficam como estavam
    while (i < linhas.size) { if (linhas[i].tipo != Tipo.OL) { i++; continue }; var j = i; while (j + 1 < linhas.size && (linhas[j + 1].tipo == Tipo.OL || linhas[j + 1].nivel > 0)) j++; if ((i..j).any { linhas[it].orig == null }) for (k in i..j) mexida[k] = true; i = j + 1 }
    return (de..ate).joinToString("\n") { k -> val l = linhas[k]; if (l.orig != null && !(l.tipo == Tipo.OL && mexida[k] && l.marca.dropLast(1).toIntOrNull() != ns[k])) l.orig else linhaMd(k, ns[k]) } }
/** O pedaço marcado, em markdown, para copiar. Um trecho dentro de uma linha sai sem a marca da linha. */
fun Corpo.mdDe(a: Int, b: Int): String { val i = linhaDe(a); val j = linhaDe(b); if (i == j && !(a == ini(i) && b == fim(i) && linhas[i].tipo == Tipo.OBJ)) return escreve(a, b, 0).replace(OBJETO.toString(), ""); val ns = numeros()
    return (i..j).mapNotNull { k -> val x = maxOf(a, ini(k)); val y = minOf(b, fim(k)); if (k == j && j > i && b == ini(j)) return@mapNotNull ""; if (x == ini(k) && y == fim(k)) linhaMd(k, ns[k]) else if (k == i && x > ini(k)) escreve(x, y, 0) else if (k == j) Corpo(texto.substring(0, y), linhas.take(k + 1), marcas.mapNotNull { m -> if (m.ini >= y) null else m.copy(fim = minOf(m.fim, y)) }).linhaMd(k, ns[k]) else linhaMd(k, ns[k]) }.joinToString("\n") }

/* ---------- mudar ---------- */
/** O que vem embaixo ao dar Enter nesta linha. */
private fun seguinte(l: Linha) = when (l.tipo) { Tipo.H, Tipo.OBJ -> Linha(); else -> Linha(l.tipo, l.nivel, marca = if (l.tipo == Tipo.OL) l.marca.takeLast(1).let { if (it.isEmpty()) "" else "1$it" } else l.marca) }
/** Os trechos quando [a, b) vira n letras. Escrever no fim de um negrito continua o negrito; no fim de um link, não. Trocar a palavra inteira guarda o estilo dela. */
private fun andar(ms: List<Marca>, a: Int, b: Int, n: Int, negrito: Boolean?, quebra: Boolean): List<Marca> { val d = n - (b - a); val out = ArrayList<Marca>(ms.size + 1)
    for (m in ms) { val s = m.ini; val e = m.fim; val cresce = a == b && e == a && n > 0 && !quebra && m.estilo != Estilo.LINK && m.estilo != Estilo.CODIGO
        when { cresce -> out += m.copy(fim = e + n); e <= a -> out += m; s >= b -> out += m.copy(ini = s + d, fim = e + d); s <= a && e >= b -> if (e + d > s) out += m.copy(fim = e + d); s in a..b && e in a..b -> {}; s < a -> out += m.copy(fim = a); else -> out += m.copy(ini = a + n, fim = e + d) } }
    return if (n == 0 || negrito == null) juntas(out) else if (negrito) juntas(out + Marca(a, a + n, Estilo.NEGRITO)) else tirar(out, a, a + n, Estilo.NEGRITO) }
private fun juntas(ms: List<Marca>): List<Marca> { val out = ArrayList<Marca>(); for (m in ms.sortedWith(compareBy({ it.estilo }, { it.ini }))) { val u = out.lastOrNull(); if (u != null && u.estilo == m.estilo && u.url == m.url && m.ini <= u.fim) out[out.size - 1] = u.copy(fim = maxOf(u.fim, m.fim)) else out += m }; return out.sortedBy { it.ini } }
private fun tirar(ms: List<Marca>, a: Int, b: Int, e: Estilo): List<Marca> = juntas(ms.flatMap { m -> if (m.estilo != e || m.fim <= a || m.ini >= b) listOf(m) else listOfNotNull(if (m.ini < a) m.copy(fim = a) else null, if (m.fim > b) m.copy(ini = b) else null) })

/** Troca [a, b) por novo, sem regra nenhuma de tecla: as linhas e os trechos andam junto. Um objeto nunca divide a linha com texto. */
fun Corpo.trocar(a: Int, b: Int, novo: String, negrito: Boolean? = null): Corpo {
    val i = linhaDe(a); val j = linhaDe(b); var x = novo.replace(OBJETO.toString(), ""); var ultima: Linha? = null; var primeira: Linha? = null; val cauda = b < fim(j)
    if (linhas[j].tipo == Tipo.OBJ && b == ini(j) && (a > ini(i) || x.isNotEmpty()) && !x.endsWith("\n")) { x += "\n"; ultima = linhas[j] } else if (linhas[j].tipo == Tipo.OBJ && b == ini(j)) ultima = linhas[j]
    if (linhas[i].tipo == Tipo.OBJ && a > ini(i) && (cauda || x.isNotEmpty() || ultima != null) && !x.startsWith("\n")) { x = "\n" + x; if (ultima == null && j > i) ultima = linhas[j].copy(orig = null) }
    if (linhas[i].tipo == Tipo.OBJ && a == ini(i) && b == a && x.isNotEmpty()) primeira = Linha() // escreveu antes do objeto: a linha nova é texto, e ele desce
    val k = x.count { it == '\n' }; val t = texto.replaceRange(a, b, x)
    val base = primeira ?: if (a == ini(i) && j > i && (cauda || b == ini(j) && x.isEmpty())) linhas[j] else linhas[i]
    val meio = when { k == 0 -> listOf(ultima ?: base); else -> { val s = seguinte(primeira ?: linhas[i]); List(k + 1) { q -> if (q == 0) (primeira ?: linhas[i]) else if (q == k) ultima ?: s else s } } }
    val ls = ArrayList<Linha>(linhas.size + k); ls.addAll(linhas.subList(0, i)); ls.addAll(meio); ls.addAll(linhas.subList(j + 1, linhas.size)); val c = Corpo(t, ls, andar(marcas, a, b, x.length, negrito, '\n' in x))
    for (q in i..i + k) { val s = c.linha(q); val l = ls[q]; if (l.tipo == Tipo.OBJ) { if (s != OBJETO.toString()) ls[q] = Linha() } else if (q != i || q != j || k != 0 || x.isNotEmpty() || a != b) ls[q] = l.copy(orig = null) }
    return Corpo(t, ls, c.marcas)
}
/** Junta um pedaço de outra nota (ou colado de fora) no lugar de [a, b). Devolve também onde o cursor fica. */
fun Corpo.colar(a: Int, b: Int, p: Corpo): Passo {
    if (p.linhas.size == 1 && p.linhas[0].tipo == Tipo.P) { val c = trocar(a, b, p.texto); val z = c.linhaDe(minOf(a, c.texto.length)); val d = if (linhas[linhaDe(a)].tipo == Tipo.OBJ && a > ini(linhaDe(a))) 1 else 0; return Passo(Corpo(c.texto, c.linhas, juntas(c.marcas + p.marcas.map { it.copy(ini = it.ini + a + d, fim = it.fim + a + d) })), a + d + p.texto.length).also { z.let { } } }
    val s = trocar(a, b, ""); val i = s.linhaDe(a); val antes = s.texto.substring(s.ini(i), a); val depois = s.texto.substring(a, s.fim(i)); val aqui = s.linhas[i]; val limpa = p.linhas.map { it.copy(orig = if (it.tipo == Tipo.OBJ) null else it.orig) }
    // texto antes do cursor: a primeira linha colada continua a linha dele (se for só texto); senão começa outra
    val gruda = antes.isNotEmpty() && aqui.tipo != Tipo.OBJ && p.linhas[0].tipo != Tipo.OBJ; val solta = antes.isEmpty(); val fimObj = p.linhas.last().tipo == Tipo.OBJ; val sep1 = if (gruda || solta) "" else "\n"; val sep2 = if (depois.isNotEmpty() && fimObj || depois == OBJETO.toString()) "\n" else ""
    val t = s.texto.substring(0, a) + sep1 + p.texto + sep2 + s.texto.substring(a); val ls = ArrayList<Linha>(); ls.addAll(s.linhas.subList(0, i))
    if (gruda) { ls += aqui.copy(orig = null); ls.addAll(limpa.drop(1)) } else if (solta) { ls += if (limpa[0].tipo == Tipo.P && aqui.tipo != Tipo.P && depois != OBJETO.toString()) aqui.copy(orig = null) else limpa[0]; ls.addAll(limpa.drop(1)) } else { ls += aqui; ls.addAll(limpa) }
    if (sep2.isNotEmpty()) ls += if (depois == OBJETO.toString()) aqui else Linha() else if (depois.isNotEmpty()) ls[ls.size - 1] = ls.last().copy(orig = null)
    ls.addAll(s.linhas.subList(i + 1, s.linhas.size)); val ini = a + sep1.length; val n = sep1.length + p.texto.length + sep2.length
    return Passo(Corpo(t, ls, juntas(andar(s.marcas, a, a, n, null, true) + p.marcas.map { it.copy(ini = it.ini + ini, fim = it.fim + ini) })), ini + p.texto.length)
}

/** Como ficou, e onde o cursor para. */
/** solto: acabou de fechar uma marca digitada (**assim**), e o que vem depois já não é dela. */
class Passo(val corpo: Corpo, val cursor: Int, val solto: Estilo? = null)
private val ATALHO = Regex("^(-|\\*|\\+|\\[ ?\\]|#{1,6}|\\d{1,3}[.)]|>) $"); private val E_LINK = Regex("\\[([^\\[\\]\\n]+)\\]\\((https?://[^\\s()]+|mailto:[^\\s()]+)\\)$")
private val VIVOS = listOf(Regex("\\*\\*(?=[^\\s*])([^*\\n]*?)(?<=[^\\s*])\\*\\*$") to Estilo.NEGRITO, Regex("~~(?=[^\\s~])([^~\\n]*?)(?<=[^\\s~])~~$") to Estilo.RISCADO, Regex("`([^`\\n]+)`$") to Estilo.CODIGO, Regex("(?<![*\\p{L}\\p{N}])\\*(?=[^\\s*])([^*\\n]*?)(?<=[^\\s*])\\*$") to Estilo.ITALICO, Regex("(?<![_\\p{L}\\p{N}])_(?=[^\\s_])([^_\\n]*?)(?<=[^\\s_])_$") to Estilo.ITALICO)
private val PARECE_MD = Regex("(?m)^\\s*(?:[-*+] |\\d{1,9}[.)] |#{1,6} |> |```|\\|.*\\|\\s*$|!\\[)|\\*\\*\\S|\\[[^\\]]+\\]\\(https?:")

/**
 * Uma tecla, uma palavra corrigida, um pedaço colado: [a, b) virou novo. cursorAntes: onde estava o cursor, ou -1 se havia texto marcado. negrito: ligado ou desligado para o que vem agora.
 * colado: veio da área de transferência, e pode trazer lista, título e tabela.
 */
fun Corpo.digitar(a: Int, b: Int, novo: String, cursorAntes: Int, negrito: Boolean? = null, colado: Boolean = false, solto: Estilo? = null): Passo {
    val i = linhaDe(a); val l = linhas[i]
    if (novo == "\n") { val s = if (a == b) this else trocar(a, b, ""); val q = s.linhaDe(a); val m = s.linhas[q]; val vazia = s.ini(q) == s.fim(q)
        if (vazia && m.tipo in LISTAS) return Passo(s.mudaLinha(q) { if (m.nivel > 0) m.copy(nivel = m.nivel - 1) else Linha() }, a)
        val c = s.trocar(a, a, "\n"); if (a == s.ini(q) && !vazia && m.tipo != Tipo.OBJ) { val ls = c.linhas.toMutableList(); ls[q] = if (m.tipo == Tipo.H) Linha() else seguinte(m); ls[q + 1] = m; return Passo(c.com(ls), a + 1) }; return Passo(c, a + 1) }
    if (novo.isEmpty() && b == a + 1 && texto[a] == '\n') { val de = linhas[i + 1]
        if (cursorAntes == b) { // apagar no começo da linha: primeiro tira o recuo, depois a marca, e só então junta com a de cima
            if (de.nivel > 0) return Passo(mudaLinha(i + 1) { it.copy(nivel = it.nivel - 1) }, b); if (de.tipo != Tipo.P && de.tipo != Tipo.OBJ) return Passo(mudaLinha(i + 1) { Linha() }, b)
            if (l.tipo == Tipo.OBJ) { val c = trocar(ini(i), ini(i + 1), ""); return Passo(c, ini(i)) }
            if (de.tipo == Tipo.OBJ) { if (ini(i) == fim(i)) return Passo(trocar(ini(i), b, ""), ini(i)); return Passo(this, a) } }
        else if (de.tipo == Tipo.OBJ && l.tipo != Tipo.OBJ) { if (ini(i) == fim(i)) return Passo(trocar(ini(i), b, ""), a); return Passo(trocar(a, fim(i + 1), ""), a) } }
    if (colado || novo.length > 1 && '\n' in novo) if ('\n' in novo || PARECE_MD.containsMatchIn(novo)) return colar(a, b, if (PARECE_MD.containsMatchIn(novo)) lerCorpo(novo) else novo.replace("\r\n", "\n").split('\n').let { ls -> Corpo(novo.replace("\r\n", "\n").replace(OBJETO, ' '), ls.map { if (l.tipo in LISTAS) seguinte(l) else Linha() }) })
    val c = trocar(a, b, novo, negrito).let { d -> if (solto != null && a == b && novo.isNotEmpty() && '\n' !in novo) Corpo(d.texto, d.linhas, tirar(d.marcas, a, a + novo.length, solto)) else d }; val cur = a + novo.replace(OBJETO.toString(), "").length + if (l.tipo == Tipo.OBJ && a > ini(i) && novo.isNotEmpty()) 1 else 0; if (novo.isEmpty() || novo.length > 4) return Passo(c, cur)
    val q = c.linhaDe(cur); val m = c.linhas[q]; val x = c.texto.substring(c.ini(q), cur)
    if (novo.endsWith(" ") && (m.tipo == Tipo.P || m.tipo == Tipo.LI)) ATALHO.find(x)?.let { r -> val k = r.groupValues[1]; val t = when { k[0] == '[' -> Tipo.CX; m.tipo == Tipo.LI -> return@let; k[0] == '#' -> Tipo.H; k[0] == '>' -> Tipo.CIT; k[0].isDigit() -> Tipo.OL; else -> Tipo.LI }; return Passo(c.trocar(c.ini(q), cur, "").mudaLinha(q) { Linha(t, m.nivel, marca = if (t == Tipo.H || t == Tipo.OL) k else "") }, c.ini(q)) }
    if (novo.last() in "*~`_)") { E_LINK.find(x)?.let { r -> val p = c.ini(q) + r.range.first; val t = r.groupValues[1]; val d = c.trocar(p, cur, t); return Passo(d.com(marcas = juntas(d.marcas + Marca(p, p + t.length, Estilo.LINK, r.groupValues[2]))), p + t.length) }
        if (!c.tem(cur, cur, Estilo.CODIGO)) for ((r, e) in VIVOS) r.find(x)?.let { g -> val p = c.ini(q) + g.range.first; val t = g.groupValues[1]; val k = (g.value.length - t.length) / 2; val d = c.trocar(cur - k, cur, "").trocar(p, p + k, ""); return Passo(d.com(marcas = juntas(d.marcas + Marca(p, p + t.length, e))), p + t.length, e) } }
    return Passo(c, cur)
}
val LISTAS = setOf(Tipo.LI, Tipo.CX, Tipo.OL, Tipo.CIT); val COM_RECUO = setOf(Tipo.LI, Tipo.CX, Tipo.OL)
fun Corpo.mudaLinha(i: Int, f: (Linha) -> Linha): Corpo { val n = f(linhas[i]).copy(orig = null); return com(linhas.toMutableList().also { it[i] = n }) }
private fun Corpo.nas(a: Int, b: Int): IntRange { val i = linhaDe(a); val j = linhaDe(b); return i..(if (j > i && b == ini(j)) j - 1 else j) }
/** Botão da barra: se todas as linhas marcadas já são isso, volta a ser texto. */
fun Corpo.formatar(a: Int, b: Int, t: Tipo): Corpo { val r = nas(a, b).filter { linhas[it].tipo != Tipo.OBJ }; val todas = r.isNotEmpty() && r.all { linhas[it].tipo == t }; return com(linhas.mapIndexed { i, l -> if (i !in r || (!todas && l.tipo == t)) l else if (todas) Linha() else Linha(t, if (t in COM_RECUO) l.nivel else 0) }) }
/** Lista dentro de lista, até dois passos. Nulo se não há lista no trecho, ou se ela já está no limite. */
fun Corpo.recuar(a: Int, b: Int, d: Int): Corpo? { val r = nas(a, b).filter { linhas[it].tipo in COM_RECUO }; if (r.isEmpty()) return null; val ls = linhas.mapIndexed { i, l -> if (i in r) l.copy(nivel = (l.nivel + d).coerceIn(0, 2)).let { if (it.nivel == l.nivel) l else it.copy(orig = null) } else l }; return if (ls == linhas) null else com(ls) }
fun Corpo.estilo(a: Int, b: Int, e: Estilo, sim: Boolean, url: String = ""): Corpo { val r = (linhaDe(a)..linhaDe(b)).filter { maxOf(a, ini(it)) < minOf(b, fim(it)) }; val fora = tirar(marcas, a, b, e); return Corpo(texto, linhas.mapIndexed { i, l -> if (i in r && l.tipo != Tipo.OBJ) l.copy(orig = null) else l }, if (!sim) fora else juntas(fora + r.filter { linhas[it].tipo != Tipo.OBJ }.map { Marca(maxOf(a, ini(it)), minOf(b, fim(it)), e, url) })) }
fun Corpo.marcar(i: Int): Corpo = mudaLinha(i) { it.copy(ok = !it.ok) }
/** Põe um objeto numa linha só dele, depois da linha do cursor (ou no lugar dela, se estiver vazia), com uma linha para continuar a escrever. */
fun Corpo.inserir(p: Int, cru: String): Passo { val i = linhaDe(p); val vazia = linhas[i].tipo != Tipo.OBJ && ini(i) == fim(i); val z = fim(i); val ultima = i == linhas.size - 1; val s = (if (vazia) "" else "\n") + OBJETO + (if (ultima) "\n" else ""); val ls = linhas.toMutableList(); if (vazia) ls[i] = Linha(Tipo.OBJ, cru = cru) else ls.add(i + 1, Linha(Tipo.OBJ, cru = cru)); if (ultima) ls += Linha()
    return Passo(Corpo(texto.replaceRange(z, z, s), ls, andar(marcas, z, z, s.length, null, true)), z + s.length + if (ultima) 0 else 1) }
/** Troca o markdown de um objeto. Vazio: tira a linha. */
fun Corpo.trocarObjeto(i: Int, md: String): Corpo { val p = if (md.isBlank()) null else lerCorpo(md.trim('\n')); val a = ini(i); if (p == null) return if (linhas.size == 1) Corpo("", listOf(Linha())) else if (i + 1 < linhas.size) trocar(a, ini(i + 1), "") else { val c = trocar(ini(i), fim(i), ""); Corpo(c.texto.dropLast(1), c.linhas.dropLast(1), c.marcas) }
    val d = p.texto.length - 1; return Corpo(texto.replaceRange(a, a + 1, p.texto), linhas.subList(0, i) + p.linhas.map { it.copy(orig = if (it.tipo == Tipo.OBJ) null else it.orig) } + linhas.subList(i + 1, linhas.size), marcas.map { if (it.ini > a) it.copy(ini = it.ini + d, fim = it.fim + d) else it } + p.marcas.map { it.copy(ini = it.ini + a, fim = it.fim + a) }) }
/** Endereços soltos numa linha, para sublinhar e abrir. */
fun enderecosEm(s: String): List<IntRange> = if ("://" !in s && "mailto:" !in s) emptyList() else R_SOLTA.findAll(s).map { m -> val u = m.value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']'); m.range.first until m.range.first + u.length }.filter { linkSeguro(s.substring(it)) }.toList()
/** O menor pedaço que muda entre dois textos: [a, b) de antes e o que entrou no lugar. */
fun diferenca(antes: CharSequence, depois: CharSequence, ate: Int = Int.MAX_VALUE): Triple<Int, Int, String> { var p = 0; val m = minOf(antes.length, depois.length, ate); while (p < m && antes[p] == depois[p]) p++; if (p > 0 && antes[p - 1].isHighSurrogate()) p--
    var x = antes.length; var y = depois.length; while (x > p && y > p && antes[x - 1] == depois[y - 1]) { x--; y-- }; if (x < antes.length && antes[x].isLowSurrogate()) { x++; y++ }; return Triple(p, x, depois.subSequence(p, y).toString()) }
