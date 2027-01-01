package app.minhavida.nucleo

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.abs
import kotlin.math.hypot

/*
 * A Mesa: as peças, a grade e o que ele faz com a mão. Regras do protótipo aprovado em 30/12/2026 (rodada 2, FOLHA-DE-PASSAGEM.md); contrato do servidor em docs/nativo/MESA.md.
 * A regra que manda em tudo: a mão dele tem prioridade. A Rami só ocupa vão livre, e peça que ele moveu, esticou, editou, fixou ou apontou não muda por causa dela.
 */

data class PecaDaMesa(
    val id: String, val tipo: String, val titulo: String, val resumo: String, val dono: Assunto?, val estado: String, val origem: String, val aparelho: String,
    val conteudo: JsonObject, val acoes: List<String>, val em: Long, val versao: Int, val edicao: JsonObject?, val guardada: Boolean, val temAntes: Boolean,
    /** Só na Mesa do celular (MesaCelular.kt): o título que diz o que é, a frente, se ele já abriu, e de que trabalho ou resposta veio. */ val chama: String = "", val frente: String = "", val vista: Boolean = true, val de: String = "", val run: String = "",
) {
    val espera get() = estado == "esperando_ele"
    val fazendo get() = estado == "fazendo"
    val nome get() = edicao?.txt("titulo").orEmpty().ifEmpty { titulo }
    /** O título que diz o que ela é; o que ele escreveu vence. */
    val diz get() = edicao?.txt("titulo").orEmpty().ifEmpty { chama.ifEmpty { titulo } }
    /** Quantas vezes ela já foi refeita. */
    val refeita get() = conteudo.longo("v").toInt().coerceAtLeast(1)
}
fun pecaDaMesa(o: JsonObject): PecaDaMesa? = o.id.takeIf { it.isNotEmpty() }?.let {
    PecaDaMesa(it, o.txt("tipo"), o.txt("titulo"), o.txt("resumo"), o["dono"].obj()?.let { d -> Assunto(d.txt("conversa"), d.txt("titulo")) }, o.txt("estado"), o["origem"].obj()?.txt("id").orEmpty(), o.txt("aparelho"),
        o["conteudo"].obj() ?: objeto(), o["acoes"].lista().orEmpty().map { a -> (a as? JsonPrimitive)?.content.orEmpty() }, o.longo("em"), o.longo("versao").toInt(), o["edicao"].obj(), o.longo("guardada") > 0, o.sim("tem_antes"), o.txt("nome"), o.txt("frente"), "vista" !in o || o.sim("vista"), o["de"].obj()?.id.orEmpty(), o.txt("run"))
}

/** Uma fala de qualquer assunto, para a coluna da conversa. */
data class FalaDaMesa(val run: String, val conversa: Assunto, val em: Long, val texto: String, val resposta: String, val andando: Boolean, val titulo: String = "", val frente: String = "", val vista: Boolean = true, val guardada: Boolean = false,
    /** Só na Mesa do computador (src/assunto.js): do que trata, o resultado numa linha, quantas respostas a conversa tem ao todo, e se é a notícia de um trabalho, que não tem fala dele. */ val assunto: String = "", val curto: String = "", val aoTodo: Int = 0, val noticia: Boolean = false) { /** o nome dela entre as peças */ val peca get() = "fl_$run" }
fun ehFala(id: String) = id.startsWith("fl_")
fun falaDaMesa(o: JsonObject): FalaDaMesa? { val c = o["conversa"].obj() ?: return null; return FalaDaMesa(o.txt("run"), Assunto(c.txt("id"), c.txt("titulo")), o.longo("em"), o.txt("texto"), o.txt("resposta"), o.sim("andando"), o.txt("titulo"), o.txt("frente"), "vista" !in o || o.sim("vista"), o.sim("guardada"), o.txt("assunto"), o.txt("curto"), o.longo("ao_todo").toInt(), o.sim("noticia")) }

/* ---------- a grade ---------- */
/** linha, normal e grande. */
enum class Tam(val letra: String) { P("p"), M("m"), G("g"); fun maior() = if (this == P) M else G; fun menor() = if (this == G) M else P; companion object { fun de(t: String) = entries.find { it.letra == t } ?: M } }
/** Onde uma peça está nesta tela. o: a ordem, que é o que vale no celular. seu: ele a tocou. de: as peças de dentro, quando são peças juntas. */
data class LugarNaMesa(val id: String, val on: Boolean = true, val c: Int = 0, val r: Int = 0, val t: Tam = Tam.M, val o: Int = 0, val fix: Boolean = false, val seu: Boolean = false, val de: List<String>? = null)
fun LugarNaMesa.json() = objeto("id" to id, "on" to on, "c" to c, "r" to r, "t" to t.letra, "o" to o, "fix" to if (fix) true else null, "seu" to if (seu) true else null, "de" to de).semNulos()
private fun JsonObject.semNulos() = JsonObject(filterValues { it !is kotlinx.serialization.json.JsonNull })
fun lugarDe(o: JsonObject) = LugarNaMesa(o.id, o.sim("on"), o.longo("c").toInt(), o.longo("r").toInt(), Tam.de(o.txt("t")), o.longo("o").toInt(), o.sim("fix"), o.sim("seu"), o["de"].lista()?.map { (it as JsonPrimitive).content })
fun ehGrupo(id: String) = id.startsWith("jt_")

data class Ret(val c: Int, val r: Int, val w: Int, val h: Int, val t: Tam = Tam.M) { fun bate(b: Ret) = c < b.c + b.w && b.c < c + w && r < b.r + b.h && b.r < r + h }
typealias Arrumacao = Map<String, LugarNaMesa>
/** O que acontece se a peça for para lá: o lugar de cada uma e quem não coube. */
class Arranjo(val out: Map<String, Ret>, val fora: List<String>)

/** Colunas e linhas que cabem: largura por 195 (243 na tela larga), linha de 60 com vão de 16. */
fun colunasDaMesa(larg: Float, largo: Boolean): Int { val z = if (largo) 1.25f else 1f; return maxOf(3, Math.round((larg + 16 * z) / (195 * z))) }
fun linhasDaMesa(alto: Float, largo: Boolean): Int { val z = if (largo) 1.25f else 1f; return maxOf(6, ((alto + 16 * z) / (76 * z)).toInt()) }

/** medida: colunas e linhas de uma peça em cada tamanho (medidaDaPeca). cel: uma lista, sem grade. */
class GradeDaMesa(val C: Int, val R: Int, val cel: Boolean = false, private val medida: (String, Tam) -> Pair<Int, Int>) {
    fun dim(id: String, t: Tam): Pair<Int, Int> { val (w, h) = medida(id, t); return minOf(w, C) to minOf(h, R) }
    fun ret(l: LugarNaMesa): Ret { val (w, h) = dim(l.id, l.t); return Ret(l.c, l.r, w, h, l.t) }
    private fun na(m: Arrumacao, menos: String? = null) = m.values.filter { it.on && it.id != menos }

    /** O vão livre mais perto; andar para o lado custa mais que andar para baixo. */
    fun vaga(w: Int, h: Int, ocupados: Collection<Ret>, c0: Float, r0: Float): Ret? {
        var m: Ret? = null; var md = Double.MAX_VALUE
        for (r in 0..R - h) for (c in 0..C - w) { val q = Ret(c, r, w, h); if (ocupados.any { it.bate(q) }) continue; val d = hypot((c - c0) * 2.4, (r - r0).toDouble()); if (d < md) { md = d; m = q } }
        return m
    }
    /** A mão dele abre espaço: quem é empurrado vai ao vão mais perto, encolhe um tamanho por vez se não couber, e só então volta para a lista. A fixada não sai: quem chega é que procura outro vão. */
    fun arruma(base: Map<String, LugarNaMesa>, id: String, pedido: Ret): Arranjo? {
        var q = pedido; val fixas = base.values.filter { it.fix }.map(::ret)
        if (fixas.any { it.bate(q) }) q = vaga(q.w, q.h, fixas, q.c.toFloat(), q.r.toFloat())?.copy(t = q.t) ?: return null
        val out = linkedMapOf(id to q); val ps = mutableListOf(q); val fora = ArrayList<String>(); val mexe = ArrayList<Pair<LugarNaMesa, Ret>>()
        for (l in base.values) { val p = ret(l); if (l.fix || !p.bate(q)) { out[l.id] = p; ps += p } else mexe += l to p }
        for ((l, p) in mexe.sortedByDescending { it.second.w * it.second.h }) {
            var t = l.t; var v = vaga(p.w, p.h, ps, p.c.toFloat(), p.r.toFloat())
            while (v == null && t != Tam.P) { t = t.menor(); val (w, h) = dim(l.id, t); v = vaga(w, h, ps, p.c.toFloat(), p.r.toFloat()) }
            if (v != null) { v = v.copy(t = t); out[l.id] = v; ps += v } else fora += l.id
        }
        return Arranjo(out, fora)
    }
    fun aplica(m: Arrumacao, a: Arranjo): Arrumacao { val n = m.toMutableMap(); for ((i, q) in a.out) n[i] = (n[i] ?: LugarNaMesa(i)).copy(on = true, c = q.c, r = q.r, t = q.t); for (i in a.fora) n.tira(i); return n }
    private fun MutableMap<String, LugarNaMesa>.tira(i: String) { this[i]?.let { this[i] = it.copy(on = false, fix = false) } }
    fun tira(m: Arrumacao, id: String): Arrumacao = m.toMutableMap().apply { tira(id) }

    /** Ela põe na mesa: vão livre. Se não há, encolhe o que é dela, e só por último guarda o que é dela. intocaveis: o que ele apontou, tem na mão ou edita. */
    fun poe(m0: Arrumacao, id: String, t: Tam = Tam.M, intocaveis: Set<String> = emptySet()): Arrumacao {
        val m = m0.toMutableMap(); val p = m[id] ?: LugarNaMesa(id, on = false)
        if (cel) {
            val min = minOf(0, na(m).minOfOrNull { it.o } ?: 0)
            for (l in na(m, id)) if (!l.seu && !l.fix && l.id !in intocaveis) m[l.id] = l.copy(t = Tam.P)
            m[id] = p.copy(on = true, o = if (!p.on || !p.seu) min - 1 else p.o, t = if (p.on && p.seu && p.t != Tam.P) p.t else t); return m.emOrdem()
        }
        if (p.on && (p.t != Tam.P || t == Tam.P)) return m
        fun tenta(t: Tam): Boolean { val (w, h) = dim(id, t); val vazia = na(m, id).isEmpty(); val v = vaga(w, h, na(m, id).map(::ret), if (p.on) p.c.toFloat() else (C - w) / 2f, if (p.on) p.r.toFloat() else if (vazia) (R - h) / 2f else 0f) ?: return false; m[id] = p.copy(on = true, t = t, c = v.c, r = v.r, o = if (p.on) p.o else (na(m, id).maxOfOrNull { it.o } ?: -1) + 1); return true }
        fun dela() = na(m, id).filter { !it.seu && !it.fix && it.id !in intocaveis }
        // numa mesa estreita a primeira, no meio, deixa dois lados em que nada cabe: antes de encolher, encosta o que ele não tocou
        fun encosta(t: Tam): Boolean {
            val suas = dela().sortedBy { it.o }; val ps = na(m, id).filter { it !in suas }.map(::ret).toMutableList(); val novo = ArrayList<LugarNaMesa>(); val eu = p.copy(on = true, o = if (p.on) p.o else (na(m, id).maxOfOrNull { it.o } ?: -1) + 1)
            for (l in suas + eu.copy(t = t)) { val (w, h) = dim(l.id, l.t); val v = (0..C - w).firstNotNullOfOrNull { c -> (0..R - h).firstNotNullOfOrNull { r -> Ret(c, r, w, h, l.t).takeIf { q -> ps.none { it.bate(q) } } } } ?: return false; ps += v; novo += l.copy(c = v.c, r = v.r) }
            for (l in novo) m[l.id] = l; return true
        }
        if (tenta(t) || encosta(t)) return m
        for (l in dela().filter { it.t != Tam.P }.sortedByDescending { ret(it).let { r -> r.w * r.h } }) for (x in if (l.t == Tam.G) listOf(Tam.M, Tam.P) else listOf(Tam.P)) { m[l.id] = m.getValue(l.id).copy(t = x); if (tenta(t) || encosta(t)) return m }
        if (tenta(Tam.P) || encosta(Tam.P)) return m
        for (l in dela()) { m.tira(l.id); if (tenta(t) || tenta(Tam.P)) return m }
        return m0
    }
    private fun MutableMap<String, LugarNaMesa>.emOrdem(): Arrumacao { na(this).sortedBy { it.o }.forEachIndexed { i, l -> this[l.id] = l.copy(o = i) }; return this }

    /** Ele muda o tamanho. */
    fun cresce(m: Arrumacao, id: String, t: Tam): Arrumacao {
        val p = m[id] ?: return m; if (cel || !p.on) return m + (id to p.copy(t = t, seu = true)); val (w, h) = dim(id, t)
        val a = arruma(na(m, id).associateBy { it.id }, id, Ret(p.c.coerceIn(0, C - w), p.r.coerceIn(0, R - h), w, h, t)) ?: return m
        return aplica(m, a).tocou(id)
    }
    private fun Arrumacao.tocou(id: String): Arrumacao = this[id]?.let { this + (id to it.copy(seu = true)) } ?: this
    /** Ele solta a peça naquele canto da grade. */
    fun move(m: Arrumacao, id: String, c: Int, r: Int): Arrumacao { val p = m[id] ?: return m; val (w, h) = dim(id, p.t); val a = arruma(na(m, id).associateBy { it.id }, id, Ret(c.coerceIn(0, C - w), r.coerceIn(0, R - h), w, h, p.t)) ?: return m; return aplica(m, a).tocou(id) }
    /** No celular: a ordem nova. */
    fun ordena(m: Arrumacao, id: String, ordem: List<String>): Arrumacao { val n = m.toMutableMap(); ordem.forEachIndexed { i, x -> n[x]?.let { n[x] = it.copy(o = i) } }; return n.tocou(id) }

    /** Junta a em cima de b. Nulo quando passaria de três: aí nada muda. */
    fun junta(m: Arrumacao, a: String, b: String, novo: String): Arrumacao? {
        val pa = m[a] ?: return null; val pb = m[b] ?: return null; val de = ((pb.de ?: listOf(b)) + (pa.de ?: listOf(a))).distinct(); if (a == b || de.size > MAX_JUNTAS) return null
        val n = m.toMutableMap(); for (x in listOf(a, b)) if (ehGrupo(x)) n.remove(x) else n.tira(x)
        val g = LugarNaMesa(novo, on = cel, c = pb.c, r = pb.r, t = Tam.M, o = pb.o, seu = true, de = de); n[novo] = g; if (cel) return n
        val (w, h) = dim(novo, Tam.M); val x = arruma(na(n, novo).associateBy { it.id }, novo, Ret(pb.c.coerceIn(0, C - w), pb.r.coerceIn(0, R - h), w, h, Tam.M)) ?: return null
        return aplica(n, x).tocou(novo)
    }
    fun separa(m: Arrumacao, id: String): Arrumacao {
        val g = m[id]?.takeIf { it.de != null } ?: return m; val n = m.toMutableMap(); n.remove(id)
        for (i in g.de!!) { val p = (n[i] ?: LugarNaMesa(i)).copy(on = false, seu = true, c = g.c, r = g.r, o = g.o); n[i] = p
            if (cel) n[i] = p.copy(on = true, t = Tam.P) else for (t in listOf(Tam.M, Tam.P)) { val (w, h) = dim(i, t); val v = vaga(w, h, na(n).map(::ret), g.c.toFloat(), g.r.toFloat()) ?: continue; n[i] = p.copy(on = true, t = t, c = v.c, r = v.r); break } }
        return if (cel) n.emOrdem() else n
    }
    /** Doze ou mais: as que ele não tocou viram linhas, em colunas de cima para baixo, sem buraco no meio. As dele ficam como estão. */
    fun aperta(m: Arrumacao, intocaveis: Set<String> = emptySet()): Arrumacao {
        if (na(m).size < CHEIA) return m; fun dele(l: LugarNaMesa) = l.seu || l.fix || l.id in intocaveis
        if (cel) return m.mapValues { (_, l) -> if (l.on && !dele(l)) l.copy(t = Tam.P) else l }
        val n = m.toMutableMap(); val ps = na(m).filter(::dele).map(::ret).toMutableList(); val soltas = na(m).filterNot(::dele).sortedBy { it.o }; val (w, h) = Tam.P.let { t -> soltas.firstOrNull()?.let { dim(it.id, t) } ?: return m }; val vaos = (0..C - w step w).flatMap { c -> (0..R - h).map { r -> Ret(c, r, w, h, Tam.P) } }.iterator()
        for (l in soltas) { var v: Ret? = null; while (vaos.hasNext()) { val q = vaos.next(); if (ps.none { it.bate(q) }) { v = q; break } }; n[l.id] = if (v == null) l.copy(on = false) else l.copy(t = Tam.P, c = v.c, r = v.r); v?.let { ps += it } }
        return n
    }
    /** A janela mudou de tamanho, ou a arrumação veio de outra versão: ninguém fica por cima de ninguém. As dele primeiro, no lugar em que estavam. */
    fun encaixa(m: Arrumacao): Arrumacao {
        if (cel) return m.toMutableMap().emOrdem(); val n = m.mapValues { it.value.copy(on = false) }.toMutableMap()
        for (l in na(m).sortedWith(compareBy({ !it.fix }, { !it.seu }, { it.o }))) { val os = na(n).map(::ret); for (t in listOf(l.t, l.t.menor(), Tam.P).distinct()) { val (w, h) = dim(l.id, t); val aqui = Ret(l.c, l.r, w, h, t); val v = if (t == l.t && l.c + w <= C && l.r + h <= R && os.none { it.bate(aqui) }) aqui else vaga(w, h, os, l.c.toFloat(), l.r.toFloat()) ?: continue; n[l.id] = l.copy(c = v.c, r = v.r, t = t); break } }
        return n
    }
    companion object { const val MAX_JUNTAS = 3; const val CHEIA = 12 }
}

/** Colunas e linhas de cada tamanho. */
fun medidaDaPeca(p: PecaDaMesa?, t: Tam): Pair<Int, Int> {
    if (t == Tam.P) return 2 to 1; val m = t == Tam.M; val c = p?.conteudo
    return when (p?.tipo) {
        null -> if (m) 4 to 5 else 6 to 8 // peças juntas
        "numero" -> { val cols = c?.get("colunas").lista()?.size ?: 2; val ls = c?.get("linhas").lista()?.size ?: 0; if (m) (if (cols > 3 || ls > 8) 3 else 2) to (if (ls <= 2) 4 else 5) else 4 to 8 }
        "texto" -> if (m) 2 to 5 else 4 to 8
        "decisao" -> if (m) 2 to 4 else 3 to 6
        "agente" -> if (p.espera) (if (m) 2 to 4 else 3 to 7) else if (m) 2 to 3 else 3 to 6
        "passo" -> if (m) 2 to 3 else 3 to 4
        "video" -> if (m) 2 to 4 else 4 to 8
        "arquivo" -> if (c?.txt("tipo").orEmpty().startsWith("image/")) (if (m) (if ((c?.get("arquivos").lista()?.size ?: 1) > 1) 3 else 2) to 5 else 4 to 8) else if (m) 2 to 2 else 2 to 4
        else -> if (m) 2 to 2 else 2 to 3
    }
}

/* ---------- a tabela: a conta é do aplicativo, na hora ---------- */
/** "R$ 1.290,50": o valor e o jeito de escrever, para a conta sair igual. */
data class NumeroEscrito(val v: Double, val antes: String, val depois: String, val casas: Int) {
    fun escreve(x: Double): String { val s = comVirgula(abs(x), casas); return (if (x < 0 && s.any { it in '1'..'9' }) "-" else "") + antes + s + depois }
}
/** 1.290,50. Feito à mão: o programa instalado no computador não traz os idiomas do Java, e lá o format(PT) sai em inglês. */
private fun comVirgula(x: Double, casas: Int): String { val t = java.math.BigDecimal(x).setScale(casas, java.math.RoundingMode.HALF_UP).toPlainString(); val i = t.substringBefore('.').reversed().chunked(3).joinToString(".").reversed(); return if (casas > 0) i + "," + t.substringAfter('.') else i }
private val NUMERO = Regex("^([^\\d+-]{0,8})([+-]?)\\s*(\\d{1,3}(?:\\.\\d{3})+(?:,\\d+)?|\\d+(?:[.,]\\d+)?)(\\s*[^\\d]{0,14})$")
private val MIL = Regex("^\\d{1,3}(?:\\.\\d{3})+$")
fun numeroEscrito(t: String): NumeroEscrito? {
    val (a, sinal, n, d) = NUMERO.matchEntire(t.trim())?.destructured ?: return null; if (a.any { it.isLetter() } && a.trim().trimEnd('$').length > 3) return null
    val limpo = if (n.contains(',') || MIL.matches(n)) n.replace(".", "").replace(',', '.') else n
    return NumeroEscrito((limpo.toDoubleOrNull() ?: return null) * if (sinal == "-") -1 else 1, a, d.trimEnd(), limpo.substringAfter('.', "").length)
}
class LinhaDaTabela(val i: Int, val celulas: List<String>, val fora: Boolean)
/** A tabela como ele a deixou: as células mudadas e as linhas tiradas da conta. */
class TabelaViva(p: PecaDaMesa) {
    val colunas = p.conteudo["colunas"].lista().orEmpty().map { (it as? JsonPrimitive)?.content.orEmpty() }
    private val cruas = p.conteudo["linhas"].lista().orEmpty().map { l -> l.lista().orEmpty().map { (it as? JsonPrimitive)?.content.orEmpty() } }
    val linhas: List<LinhaDaTabela> = run { val cel = p.edicao?.get("cel").obj(); val fora = p.edicao?.get("fora").lista().orEmpty().mapNotNull { (it as? JsonPrimitive)?.content?.toIntOrNull() }.toSet(); cruas.mapIndexed { i, l -> LinhaDaTabela(i, l.mapIndexed { j, x -> (cel?.get("$i,$j") as? JsonPrimitive)?.content ?: x }, i in fora) } }
    /** A coluna da conta: a última em que quase tudo é número. Sem nenhuma, a peça é só uma lista. */
    val valor: Int? = colunas.indices.drop(1).lastOrNull { j -> val x = linhas.map { it.celulas.getOrElse(j) { "" } }.filter { it.isNotBlank() && it != "-" }; x.isNotEmpty() && x.count { numeroEscrito(it) != null } >= x.size * .7 }
    fun numero(l: LinhaDaTabela) = valor?.let { numeroEscrito(l.celulas.getOrElse(it) { "" }) }
    /** Uma linha que já é o total não entra na conta. */
    private fun total(l: LinhaDaTabela) = Regex("^(sub)?total\\b|^soma\\b|^m[eé]dia\\b", RegexOption.IGNORE_CASE).containsMatchIn(l.celulas.firstOrNull().orEmpty().trim())
    val contam = linhas.filter { !it.fora && !total(it) && numero(it) != null }
    private val jeito = contam.mapNotNull { numero(it) }.let { n -> n.firstOrNull()?.copy(casas = n.maxOf { it.casas }) }
    /** Soma não faz sentido em porcentagem, nota e em unidades misturadas: aí é a média, ou nada. */
    val media = jeito?.depois?.contains('%') == true || valor != null && Regex("m[eé]di|nota|taxa|%|pre[cç]o por", RegexOption.IGNORE_CASE).containsMatchIn(colunas[valor])
    private val mesma = contam.mapNotNull { numero(it) }.map { it.antes.trim() to it.depois.trim() }.distinct().size == 1
    val conta: Double? = if (contam.isEmpty() || !mesma) null else contam.sumOf { numero(it)!!.v } / if (media) contam.size else 1
    val escrita: String? = conta?.let { c -> jeito!!.let { if (media && it.casas == 0) it.copy(casas = 1) else it }.escreve(c) }
    val rotulo get() = valor?.let { "${if (media) "de média" else "no total"} em ${contam.size} ${if (contam.size == 1) "linha" else "linhas"}" }.orEmpty()
    val maximo = contam.maxOfOrNull { abs(numero(it)!!.v) } ?: 0.0
}
/** O que ela diz quando o que ele mudou muda a conclusão. Nulo = a conclusão é a mesma, e ela só acena. */
fun reacaoDaTabela(antes: TabelaViva, agora: TabelaViva): String? { val a = antes.escrita ?: return null; val b = agora.escrita ?: return null; return if (a == b) null else "${if (agora.media) "A média" else "O total"} foi de $a para $b." }

class Comparada(val nome: String, val a: String, val b: String, val dif: String, val peso: Double)
/** Duas tabelas juntas, linha com linha, pelo nome da primeira coluna. Vazio quando não há o que comparar: aí elas ficam lado a lado. */
fun compararTabelas(a: TabelaViva, b: TabelaViva): List<Comparada> {
    fun k(l: LinhaDaTabela) = compacta(l.celulas.firstOrNull().orEmpty()).lowercase(PT)
    val m = b.contam.associateBy(::k)
    return a.contam.mapNotNull { l -> val o = m[k(l)] ?: return@mapNotNull null; val x = a.numero(l)!!; val y = b.numero(o)!!; if (x.antes.trim() != y.antes.trim() || x.depois.trim() != y.depois.trim()) return@mapNotNull null
        val d = y.v - x.v; Comparada(l.celulas[0], l.celulas[a.valor!!], o.celulas[b.valor!!], (if (d > 0) "+" else "") + x.copy(casas = maxOf(x.casas, y.casas)).escreve(d), abs(d)) }
}
fun fraseDaComparacao(l: List<Comparada>): String = l.maxByOrNull { it.peso }?.let { if (it.peso == 0.0) "Os números são iguais nas duas." else "O que mais muda é ${it.nome}: ${it.dif}." } ?: "Juntei. São coisas diferentes, então deixei uma ao lado da outra em vez de inventar uma comparação."

/** A edição de uma tabela com mais uma célula mudada; escrever o que já estava desfaz a mudança. */
/** Ele escreveu só "200" onde havia "R$ 140,00": sai "R$ 200,00", e a conta continua. O que não é número fica como ele escreveu. */
fun noJeitoDe(era: String, novo: String): String { val e = numeroEscrito(era) ?: return novo; val n = numeroEscrito(novo) ?: return novo; return if (n.antes.isBlank() && n.depois.isBlank()) e.copy(casas = maxOf(e.casas, n.casas)).escreve(n.v) else novo }
fun edicaoComCelula(p: PecaDaMesa, i: Int, j: Int, v: String): JsonObject? { val era = p.conteudo["linhas"].lista()?.getOrNull(i).lista()?.getOrNull(j).let { (it as? JsonPrimitive)?.content.orEmpty() }; val cel = p.edicao?.get("cel").obj().orEmpty().toMutableMap(); if (v == era) cel.remove("$i,$j") else cel["$i,$j"] = JsonPrimitive(v); return edicao(p, "cel", if (cel.isEmpty()) null else JsonObject(cel)) }
fun edicaoComLinha(p: PecaDaMesa, i: Int): JsonObject? { val f = p.edicao?.get("fora").lista().orEmpty().mapNotNull { (it as? JsonPrimitive)?.content?.toIntOrNull() }; val n = (if (i in f) f - i else f + i).sorted(); return edicao(p, "fora", if (n.isEmpty()) null else json(n)) }
fun edicaoComTexto(p: PecaDaMesa, t: String): JsonObject? = edicao(p, "texto", if (t == p.conteudo.txt("texto")) null else JsonPrimitive(t))
private fun edicao(p: PecaDaMesa, k: String, v: kotlinx.serialization.json.JsonElement?): JsonObject? { val m = p.edicao.orEmpty().toMutableMap(); if (v == null) m.remove(k) else m[k] = v; return if (m.isEmpty()) null else JsonObject(m) }

/** "5/1", "05/01/2027": o dia por extenso. Sem ano, o próximo que ainda vem. */
fun diaEscrito(t: String, ano: Int, hoje: String): String? {
    val (d, m, a) = Regex("^(\\d{1,2})[/.-](\\d{1,2})(?:[/.-](\\d{4}))?$").matchEntire(t.trim())?.destructured ?: return null
    fun x(y: Int) = runCatching { java.time.LocalDate.of(y, m.toInt(), d.toInt()).toString() }.getOrNull()
    return if (a.isNotEmpty()) x(a.toInt()) else x(ano)?.takeIf { it >= hoje } ?: x(ano + 1)
}
/** "14h30", "9:05", "14h": HH:MM. */
fun horaEscrita(t: String): String? { val (h, m) = Regex("^(\\d{1,2})\\s*(?:[:hH]\\s*(\\d{2})?)?$").matchEntire(t.trim())?.destructured ?: return null; return if (h.toInt() < 24 && (m.ifEmpty { "0" }).toInt() < 60) "%02d:%02d".format(h.toInt(), m.ifEmpty { "0" }.toInt()) else null }

/* ---------- o que ela diz, e o que ele manda sem gastar uma chamada ---------- */
private val TABELA_NUMA_LINHA = Regex("\\|[^|]*\\|.*-{3}")
/** O começo da resposta que cabe na fala dela. O resto está na peça. */
/** O título de uma tabela já está na peça dela. */
private fun semTituloDeTabela(l: List<String>) = l.filterIndexed { i, x -> !(x.trim().length in 1..80 && (x.trim().trimEnd('*', '_').endsWith(':') || x.trim().startsWith("**")) && l.drop(i + 1).firstOrNull { it.isNotBlank() }?.trimStart()?.startsWith("|") == true) }
fun falaCurta(inteira: String, max: Int = 220): String {
    // o trecho que o servidor guarda vem numa linha só, com a tabela no meio dela, às vezes cortada: vale o que vem antes, sem o título dela
    var resposta = inteira.trim(); if ("\n" !in resposta) { TABELA_NUMA_LINHA.find(resposta)?.let { resposta = resposta.take(it.range.first).trim().let { x -> if (x.isEmpty() || x.last() in ".!?") x else "$x:" } }; if (resposta.endsWith(':')) resposta = resposta.substringBeforeLast(". ", "").let { if (it.isEmpty()) resposta else "$it." } }
    val t = compacta(semTituloDeTabela(semMarcadores(resposta).lines()).filter { !it.trimStart().startsWith("|") && !Regex("^\\s*(```|#{1,6}\\s|[-*+]\\s|\\d+[.)]\\s)").containsMatchIn(it) }.joinToString(" ").replace(Regex("[*_`]+"), "").replace(Regex("!?\\[([^\\]]*)\\]\\([^)]*\\)"), "$1")).trim().trimEnd(':')
        .ifEmpty { compacta(semMarcadores(resposta).replace(Regex("[*_`#|]+|^\\s*[-+]\\s", RegexOption.MULTILINE), " ")).trim() }
    if (t.length <= max) return t; var fim = 0; for (m in Regex("[.!?](?=\\s)").findAll(t)) if (m.range.last < max) fim = m.range.last + 1
    return if (fim > 40) t.take(fim) else t.take(max).substringBeforeLast(' ') + "…"
}

private val ESTRUTURA = Regex("^\\s*(?:\\||```|~~~|#{1,6}\\s|[-*+]\\s|\\d+[.)]\\s|>\\s)", RegexOption.MULTILINE)
/** A resposta cabe inteira na letra grande: curta, e sem tabela, lista, título nem código. Senão ela se lê em letra de leitura, com rolagem. */
fun cabeNaFala(inteira: String, max: Int): Boolean { val t = semMarcadores(inteira); return compacta(t).length <= max && !ESTRUTURA.containsMatchIn(t) && t.trim().count { it == '\n' } <= 2 }

enum class Mando { DESFAZ, GUARDA, LIMPA, FIXA, SOLTA, MAIOR, MENOR, ESPERA, JUNTA, SEPARA, PARA, TRAZ }
class Ordem(val o: Mando, val id: String = "")
private val ISSO = "(?: isso| isto| ess[ae]s?| est[ae]s?| (?:as|os) (?:duas|dois|tres|pecas?))?(?: aqui)?(?: na mesa| da mesa)?"
private val MANDOS = listOf(Mando.DESFAZ to "(?:desfaz|desfaca|desfazer)$ISSO", Mando.GUARDA to "(?:guarda|guarde|fecha|feche)$ISSO", Mando.LIMPA to "(?:limpa|limpe|esvazia|esvazie) a mesa", Mando.FIXA to "(?:fixa|fixe|prende)$ISSO", Mando.SOLTA to "solt[ae]$ISSO", Mando.MAIOR to "(?:aumenta|aumente|maior)$ISSO", Mando.MENOR to "(?:diminui|diminua|menor)$ISSO",
    Mando.ESPERA to "(?:o que|quem|que) (?:me )?espera(?: por mim| de mim)?", Mando.JUNTA to "(?:junta|junte)$ISSO", Mando.SEPARA to "(?:separa|separe)$ISSO", Mando.PARA to "(?:para|pare|parar|chega)").map { it.first to Regex(it.second) }
private val TRAZ = Regex("(?:traz|traga|mostra|mostre)(?: de volta)?(?: a| o| as| os)? (.{4,60}?)(?: na mesa| para a mesa| pra mesa)?")
private fun chao(t: String) = java.text.Normalizer.normalize(t.lowercase(PT), java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
/** Só a frase inteira vale: "guarda isso" é uma ordem para a mesa, "guarda isso nas notas" é um pedido para a Rami. nomes: as peças, para "traz a planilha do aluguel". */
fun ordemDaMesa(texto: String, apontadas: Int, nomes: List<Pair<String, String>>): Ordem? {
    val t = chao(texto).trim().trimEnd('.', '!', '?', ' ').replace(Regex("\\s+"), " ")
    MANDOS.firstOrNull { it.second.matches(t) }?.first?.let { m -> return if (m in setOf(Mando.GUARDA, Mando.FIXA, Mando.SOLTA, Mando.MAIOR, Mando.MENOR, Mando.SEPARA) && apontadas == 0 || m == Mando.JUNTA && apontadas < 2) null else Ordem(m) }
    val quer = TRAZ.matchEntire(t)?.groupValues?.get(1) ?: return null; val ps = nomes.filter { chao(it.second) == quer || quer.length >= 5 && chao(it.second).startsWith("$quer ") }
    return ps.singleOrNull()?.let { Ordem(Mando.TRAZ, it.first) }
}
