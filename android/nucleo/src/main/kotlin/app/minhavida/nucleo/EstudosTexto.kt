package app.minhavida.nucleo

/*
 * Texto dos cards: **negrito**, *itálico*, `código` e omissão {{c1::resposta::dica}}. As expressões são as do app web
 * (estudos-fsrs.js), com as classes escritas por extenso porque \s e \w mudam de sentido entre o Java e o Android.
 */
internal const val BRANCO_JS = "\\t\\n\\u000b\\u000c\\r \\u00a0\\u1680\\u2000-\\u200a\\u2028\\u2029\\u202f\\u205f\\u3000\\ufeff"
private const val LETRA_JS = "A-Za-z0-9_"
internal val ESPACOS_JS = Regex("[$BRANCO_JS]+")
private fun brancoJs(c: Char) = c in '\t'..'\r' || c == ' ' || c == '\u00a0' || c == '\u1680' || c in '\u2000'..'\u200a' || c == '\u2028' || c == '\u2029' || c == '\u202f' || c == '\u205f' || c == '\u3000' || c == '\ufeff'
/** trim() do JavaScript. */
internal fun String.apararJs() = trim(::brancoJs)

private val MARCA_OMISSAO = Regex("\\{\\{c([0-9]+)::([\\s\\S]*?)(?:::([^\\}]*?))?\\}\\}")
private val TEM_OMISSAO = Regex("\\{\\{c[0-9]+::")
private val MARCA_NEGRITO = Regex("\\*\\*([^*\\n][\\s\\S]*?)\\*\\*")
private val MARCA_ITALICO = Regex("(^|[^*$LETRA_JS])\\*([^*\\n]+)\\*(?![*$LETRA_JS])")
private val MARCA_CODIGO = Regex("`([^`\\n]+)`")

fun temOmissao(s: String) = TEM_OMISSAO.containsMatchIn(s)
/** Os números das omissões do texto, em ordem. */
fun omissoes(s: String): List<Int> = MARCA_OMISSAO.findAll(s).mapNotNull { it.groupValues[1].toIntOrNull() }.filter { it in 1..99 }.distinct().sorted().toList()
/** O texto sem marcas, para listas, busca e voz. */
fun semMarcas(s: String): String = s.replace(MARCA_OMISSAO) { it.groupValues[2] }.replace("**", "").replace("`", "").replace(MARCA_ITALICO) { it.groupValues[1] + it.groupValues[2] }
fun encurtarTexto(s: String, n: Int = 90): String { val t = s.replace(ESPACOS_JS, " ").apararJs(); return if (t.length > n) t.take(n - 1) + "…" else t }

/* Marcas internas: um caractere de controle abre e outro fecha cada estilo. */
internal const val NEG1 = '\u0001'; internal const val NEG0 = '\u0002'
internal const val ITA1 = '\u0003'; internal const val ITA0 = '\u0004'
internal const val COD1 = '\u0005'; internal const val COD0 = '\u0006'
internal const val OMI1 = '\u0007'; internal const val OMI0 = '\u0008'

/** omissao = qual está em jogo (null: sem omissões); aberta = mostra a resposta dela. */
internal fun marcar(s: String, omissao: Int? = null, aberta: Boolean = false): String {
    val t = s.filterNot { it in NEG1..OMI0 }
        .replace(MARCA_NEGRITO) { "$NEG1${it.groupValues[1]}$NEG0" }
        .replace(MARCA_ITALICO) { "${it.groupValues[1]}$ITA1${it.groupValues[2]}$ITA0" }
        .replace(MARCA_CODIGO) { "$COD1${it.groupValues[1]}$COD0" }
    if (omissao == null) return t
    return t.replace(MARCA_OMISSAO) { m ->
        if (m.groupValues[1].toIntOrNull() != omissao) m.groupValues[2]
        else if (aberta) "$OMI1${m.groupValues[2]}$OMI0" else "$OMI1[${m.groupValues[3].ifEmpty { "…" }}]$OMI0"
    }
}

/** O que a voz lê: a frente do card. Antes de virar, a parte escondida vira uma pausa. */
fun textoDaVoz(n: kotlinx.serialization.json.JsonObject, o: Int, virado: Boolean): String {
    val f = n.txt("f")
    return semMarcas(if (n.txt("t") == "c" && !virado) f.replace(MARCA_OMISSAO) { if (it.groupValues[1].toIntOrNull() == o) " … " else it.groupValues[2] } else f).take(500)
}

data class TrechoCard(val texto: String, val negrito: Boolean, val italico: Boolean, val codigo: Boolean, val omissao: Boolean)

/** O texto pronto para desenhar, em pedaços de estilo único. */
fun trechosDoCard(s: String, omissao: Int? = null, aberta: Boolean = false): List<TrechoCard> {
    val out = ArrayList<TrechoCard>(); val b = StringBuilder(); var n = false; var i = false; var c = false; var o = false
    fun fechar() { if (b.isNotEmpty()) { out += TrechoCard(b.toString(), n, i, c, o); b.clear() } }
    for (x in marcar(s, omissao, aberta)) if (x in NEG1..OMI0) {
        fechar()
        when (x) { NEG1 -> n = true; NEG0 -> n = false; ITA1 -> i = true; ITA0 -> i = false; COD1 -> c = true; COD0 -> c = false; OMI1 -> o = true; else -> o = false }
    } else b.append(x)
    fechar(); return out
}

/** Um lado do card: o texto, a omissão em jogo (se for o caso) e o extra que só aparece na resposta. */
class Face(val texto: String, val omissao: Int? = null, val aberta: Boolean = false, val extra: String = "")
fun frenteDe(n: kotlinx.serialization.json.JsonObject, o: Int): Face = if (n.txt("t") == "c") Face(n.txt("f"), o) else Face(n.txt(if (n.txt("t") == "r" && o == 1) "b" else "f"))
fun versoDe(n: kotlinx.serialization.json.JsonObject, o: Int): Face = if (n.txt("t") == "c") Face(n.txt("f"), o, true, n.txt("b")) else Face(n.txt(if (n.txt("t") == "r" && o == 1) "f" else "b"))

/** Esconde o trecho selecionado: {{c2::trecho}}. mesma = junta à última omissão. Devolve o texto e onde fica o cursor. */
fun esconder(texto: String, de: Int, ate: Int, mesma: Boolean): Pair<String, Int> {
    val a = minOf(de, ate); val b = maxOf(de, ate); val ultima = omissoes(texto).lastOrNull(); val k = if (mesma) ultima ?: 1 else (ultima ?: 0) + 1
    val sel = texto.substring(a, b); val novo = "{{c$k::$sel}}"
    return texto.replaceRange(a, b, novo) to a + novo.length - if (sel.isEmpty()) 2 else 0
}
