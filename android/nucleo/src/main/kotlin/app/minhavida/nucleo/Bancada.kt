package app.minhavida.nucleo

import java.time.LocalDate

/*
 * A Mesa do computador, no que não depende de tela: o tamanho das três partes, a lista por conversa e o lugar de cada peça nas colunas.
 * Desenho aprovado em 31/12/2026 (~/Documentos/maquetes-minha-vida/mesa-pc); regras em docs/nativo/MESA.md, "A Mesa do computador".
 */

/** Medidas pela largura da janela inteira, em dp. zoom: o conteúdo todo cresce junto. gaveta: a mesa não cabe ao lado da conversa e abre por cima. */
enum class ModoDaMesa(val zoom: Float, val colunas: Int, val lista: Float, val mesa: Float, val vao: Float, val pedidos: Int) {
    GAVETA(1f, 1, 0f, 500f, 24f, 4), PEQUENA(1f, 1, 0f, 500f, 24f, 4), MEDIA(1f, 2, 332f, 652f, 40f, 5), LARGA(1.15f, 4, 812f, 1184f, 60f, 10);
    companion object { fun de(janela: Float) = if (janela >= 2600) LARGA else if (janela >= 1700) MEDIA else if (janela >= 1100) PEQUENA else GAVETA }
}

/* ---------- a lista: uma entrada por conversa ---------- */
class NaLista(val id: String, /** o que junta: a conversa; na agenda, a própria coisa */ val junto: String, val em: Long, val nova: Boolean)
/** resto: as anteriores da mesma conversa, da mais nova para a mais velha. */
class Entrada(val primeira: NaLista, val resto: List<NaLista>) { val chave get() = primeira.junto; val temNova get() = primeira.nova || resto.any { it.nova } }
/** Hoje à vista; ontem e antes numa linha só, por dia. O que é novo nunca fica escondido ali. */
class ListaDaMesa(val hoje: List<Entrada>, val antes: List<Pair<String, List<Entrada>>>) { val quantasAntes get() = antes.sumOf { it.second.size }; val vazia get() = hoje.isEmpty() && antes.isEmpty() }
const val ANTERIORES = 6
fun listaDaMesa(l: List<NaLista>, dia: LocalDate): ListaDaMesa {
    val e = l.sortedByDescending { it.em }.groupBy { it.junto }.values.map { Entrada(it[0], it.drop(1)) }
    val (hoje, antes) = e.partition { it.temNova || diaDaMesa(it.primeira.em, dia) == "Hoje" }
    return ListaDaMesa(hoje, antes.groupBy { diaDaMesa(it.primeira.em, dia) }.toList())
}

/* ---------- a mesa: colunas ---------- */
/** partes: quantas colunas ela ocupa. fixo: não troca de lugar com a aberta (a que ele segura, o destaque). */
class PecaPorPor(val id: String, val partes: Int, val alto: Float, val fixo: Boolean = false)
class LugarNaColuna(val c: Int, val y: Float)
/** De cima para baixo, no vão mais alto. A peça abre onde estava: se a vizinha da mesma linha atrapalha, é a vizinha que desce. Devolve também a altura de tudo. */
fun lugaresNasColunas(l: List<PecaPorPor>, n: Int, vao: Float): Pair<Map<String, LugarNaColuna>, Float> {
    val o = l.toMutableList(); var r = LinkedHashMap<String, LugarNaColuna>(); val alt = FloatArray(n)
    val voltas = l.size + 12; repeat(voltas + 1) { volta -> // na última ninguém troca: duas abertas que se empurram não podem deixar peça sem lugar
        r = LinkedHashMap(); alt.fill(0f); var troca = -1
        for ((q, p) in o.withIndex()) {
            val sp = p.partes.coerceIn(1, n); val c0 = alt.indices.minBy { alt[it] }; val c = if (sp > 1) minOf(c0, n - sp) else c0; val y = (c until c + sp).maxOf { alt[it] }
            if (volta < voltas && sp > 1 && y > alt[c0] + 1 && q > 0) { val a = o[q - 1]; val la = r[a.id]; if (a.partes == 1 && !a.fixo && la != null && la.c >= c && la.c < c + sp) { troca = q; break } }
            for (k in c until c + sp) alt[k] = y + p.alto + vao; r[p.id] = LugarNaColuna(c, y)
        }
        if (troca < 0) return r to maxOf(0f, (alt.maxOrNull() ?: 0f) - vao)
        val a = o[troca - 1]; o[troca - 1] = o[troca]; o[troca] = a
    }
    return r to maxOf(0f, (alt.maxOrNull() ?: 0f) - vao)
}

private val ISSO_NA_FALA = Regex("(?<![\\p{L}\\d])(?:iss[oa]|ist[oa]|ess[ea]s?|est[ea]s?|nel[ea]|del[ea])(?![\\p{L}\\d])", RegexOption.IGNORE_CASE)
/** Ele escreveu "isso", "esta", "nela": com uma peça aberta, é dela que ele fala, e a caixa diz antes de enviar. */
fun falaDisso(t: String) = ISSO_NA_FALA.containsMatchIn(t)

/** A resposta em partes, onde um título é o nome de uma frente: ali entra o sinal dela. O primeiro par pode vir sem frente. */
fun partesPorFrente(texto: String, frentes: Collection<Frente>): List<Pair<Frente?, String>> {
    if (frentes.isEmpty() || "#" !in texto) return listOf(null to texto)
    fun chao(t: String) = java.text.Normalizer.normalize(t.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").trim()
    val nomes = frentes.associateBy { chao(it.nome) }; val out = ArrayList<Pair<Frente?, StringBuilder>>(); out += null to StringBuilder(); var cerca = false
    for (l in texto.lines()) { if (l.trimStart().startsWith("```")) cerca = !cerca
        val f = if (cerca) null else Regex("^\\s{0,3}#{1,6}\\s+(?:\\d+[.)]\\s*)?\\**([^*]+?)\\**\\s*:?\\s*$").find(l)?.let { nomes[chao(it.groupValues[1])] }
        if (f != null) out += f to StringBuilder() else out.last().second.append(l).append('\n') }
    return out.map { it.first to it.second.toString().trim() }.filter { it.first != null || it.second.isNotEmpty() }
}
