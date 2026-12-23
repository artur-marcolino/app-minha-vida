package app.minhavida.nucleo

import kotlinx.serialization.json.JsonObject
import java.time.ZoneId

/**
 * Uma sessão de estudo: tradução das regras de estudos-sessao.js, sem tela. Cada ação devolve a Operacao a gravar (cards, decks,
 * revlog e hist juntos). A sessão anda com a cópia dela dos itens; trocarDados põe a versão mais nova quando a conta muda por fora.
 */
class SessaoEstudo(val ids: List<String>, decks: List<JsonObject>, cards: List<JsonObject>, revlog: List<JsonObject>, hist: List<JsonObject>, agora: Long, adiantar: Int = 0, private val zona: ZoneId = ZoneId.systemDefault(), private val acaso: () -> Double = Math::random) {
    private val baralhos = HashMap<String, JsonObject>(); private val notas = LinkedHashMap<String, JsonObject>()
    private val dias = HashMap<String, JsonObject>(); private val historico = HashMap<String, JsonObject>()
    var pesos = FSRS_PADRAO; private set
    init { trocarDados(decks, cards, revlog, hist) }

    private var aprender: MutableList<Ref>; private var fila: MutableList<Ref>
    init { val f = filaDe(ids, decks, cards, agora, adiantar, zona, acaso); aprender = f.aprender.mapTo(ArrayList()) { it.ref }; fila = misturar(f.revisar, f.novos).mapTo(ArrayList()) { it.ref } }

    var atual: Ref? = null; private set
    var virado = false; private set
    var feitas = 0; private set
    var certas = 0; private set
    var ms = 0L; private set
    /** Estudar também os que só voltam daqui a mais de 20 lerMinutos. */
    var forcar = false
    private var desde = 0L
    private class Volta(val ref: Ref, val antes: JsonObject, val baralho: String, val td: JsonObject?, val dia: String, val log: JsonObject?, val entrada: String, val hist: String, val histNovo: Boolean, val irmaos: List<Pair<Int, String>>, val tirados: List<Ref>, val g: Int, val ms: Long)
    private val voltas = ArrayDeque<Volta>()

    val vazia get() = atual == null && aprender.isEmpty() && fila.isEmpty()
    val podeDesfazer get() = voltas.isNotEmpty()
    val naFila get() = fila.size
    val aprendendo get() = aprender.size
    val nota: JsonObject? get() = atual?.let { notas[it.nota] }
    val card: JsonObject? get() = atual?.let(::cardDe)
    val baralho: JsonObject? get() = nota?.let { baralhos[it.txt("deck")] }
    val opcoes: OpcoesBaralho get() = opcoesDe(baralho)
    /** Quando volta o próximo card em aprendizado, se houver. */
    val proximoAprender: Long? get() = aprender.mapNotNull { cardDe(it)?.longo("due") }.minOrNull()
    private fun cardDe(r: Ref) = notas[r.nota]?.card(r.o)

    /** Quantos faltam de cada tipo, contando o que está na tela. */
    fun restam(): ContaHoje {
        val f = fila.groupingBy { cardDe(it)?.int("st") ?: 0 }.eachCount(); val st = card?.int("st")
        return ContaHoje(f[0] ?: 0, aprender.size, f[2] ?: 0) + when (st) { null -> ContaHoje(0, 0, 0); 0 -> ContaHoje(1, 0, 0); 2 -> ContaHoje(0, 0, 1); else -> ContaHoje(0, 1, 0) }
    }
    fun previsao(agora: Long): List<String> = card?.let { previsoes(it, agora, opcoes, pesos, zona) } ?: emptyList()
    fun amanha(agora: Long) = paraAmanha(ids, notas.values.toList(), agora, zona)

    /** Continua uma sessão que o Android tinha fechado. */
    fun retomar(feitas: Int, certas: Int, ms: Long) { this.feitas = feitas; this.certas = certas; this.ms = ms }

    fun trocarDados(decks: List<JsonObject>, cards: List<JsonObject>, revlog: List<JsonObject>, hist: List<JsonObject>) {
        baralhos.clear(); decks.associateByTo(baralhos) { it.id }; notas.clear(); cards.associateByTo(notas) { it.id }
        dias.clear(); revlog.associateByTo(dias) { it.id }; historico.clear(); hist.associateByTo(historico) { it.id }; pesos = pesosDe(hist)
    }
    /** Depois de editar ou sincronizar: se o card da tela não existe mais ou foi suspenso, passa ao próximo. */
    fun conferir(agora: Long) { val r = atual ?: return; if (!viva(r, diaEstudo(agora, zona).iso)) proximo(agora) }

    private fun viva(r: Ref, dia: String) = cardDe(r)?.let { !oculto(it, dia) } ?: false
    fun proximo(agora: Long) {
        val dia = diaEstudo(agora, zona).iso
        aprender = aprender.filterTo(ArrayList()) { viva(it, dia) }; fila = fila.filterTo(ArrayList()) { viva(it, dia) }
        aprender.sortBy { cardDe(it)!!.longo("due") }
        val due = aprender.firstOrNull()?.let { cardDe(it)!!.longo("due") }
        atual = when {
            due != null && due <= agora -> aprender.removeAt(0)
            fila.isNotEmpty() -> fila.removeAt(0)
            due != null && (forcar || due <= agora + 20 * MINUTO) -> aprender.removeAt(0)
            else -> null
        }
        virado = false; desde = agora
    }
    fun virar() { if (atual != null) virado = true }
    fun desvirar() { virado = false }

    private fun usar(op: Operacao): Operacao {
        for (m in op) when (m.mod) {
            "cards" -> notas[m.id] = if (m.o == null) m.depois!! else notas[m.id]!!.let { n -> n.com("c" to n.cards.map { if (it.int("o") == m.o) m.depois!! else it }) }
            "decks" -> baralhos[m.id] = m.depois!!
            "revlog" -> if (m.depois == null) dias.remove(m.id) else dias[m.id] = m.depois
            "hist" -> if (m.depois == null) historico.remove(m.id) else historico[m.id] = m.depois
        }
        return op
    }

    /** Responde o card da tela com a nota g (1 a 4) e passa ao próximo. */
    fun responder(g: Int, agora: Long): Operacao {
        val r = atual ?: return emptyList(); val n = notas[r.nota]!!; val c = card!!
        val b = baralho ?: run { proximo(agora); return emptyList() }
        val o = opcoesDe(b); val st = c.int("st"); val gasto = (agora - desde).coerceIn(0, 60_000); val dia = diaEstudo(agora, zona).iso
        val lid = "$dia|${b.id}"; val log = dias[lid]; val hid = "${n.id}.${r.o}"; val h = historico[hid]
        val op = ArrayList<Mudanca>()
        val novo = agendar(c, g, agora, o, pesos, zona, acaso); op += Mudanca("cards", n.id, r.o, c, novo)
        val td = contadorDoDia(b, dia)
        op += Mudanca("decks", b.id, null, b, b.com("td" to when (st) { 0 -> td.com("n" to td.int("n") + 1); 2 -> td.com("r" to td.int("r") + 1); else -> td }))
        // os irmãos ficam para outro dia
        val irmaos = ArrayList<Pair<Int, String>>(); val tirados = ArrayList<Ref>()
        if (o.separar && (st == 0 || st == 2)) for (s in n.cards) {
            val so = s.int("o"); if (so == r.o || s.int("st") == 1 || s.int("st") == 3 || (s.txt("bur").isNotEmpty() && s.txt("bur") >= dia)) continue
            irmaos += so to s.txt("bur"); op += Mudanca("cards", n.id, so, s, s.com("bur" to dia))
            val x = Ref(n.id, so); fila = fila.filterTo(ArrayList()) { if (it == x) tirados += it; it != x }
        }
        val e = log ?: objeto("id" to lid, "d" to dia, "k" to b.id, "n" to 0, "a" to listOf(0, 0, 0, 0), "t" to 0, "nw" to 0, "rv" to 0, "rok" to 0, "ry" to 0, "ryok" to 0)
        val a = e["a"].lista().orEmpty().mapIndexed { i, v -> if (i == g - 1) numero((v.toString().toDoubleOrNull() ?: 0.0) + 1) else v }
        fun mais(k: String, v: Long = 1) = k to e.longo(k) + v
        val jovem = c.int("ivl") < 21; val certo = g > 1
        op += Mudanca("revlog", lid, null, log, e.com(*listOfNotNull(mais("n"), "a" to a, mais("t", gasto), if (st == 0) mais("nw") else null, if (st == 2) mais("rv") else null,
            if (st == 2 && certo) mais("rok") else null, if (st == 2 && jovem) mais("ry") else null, if (st == 2 && jovem && certo) mais("ryok") else null).toTypedArray()))
        op += Mudanca("hist", hid, null, h, comResposta(h, hid, c.int("reps"), g, agora))

        if ((novo.int("st") == 1 || novo.int("st") == 3) && novo.longo("due") < inicioDoDia(diaEstudo(agora, zona).plusDays(1), zona)) aprender += r
        feitas++; if (certo) certas++; ms += gasto
        voltas += Volta(r, c, b.id, b["td"].obj(), lid, log, gravarHora(agora, g), hid, h == null, irmaos, tirados, g, gasto); if (voltas.size > 40) voltas.removeFirst()
        usar(op); proximo(agora)
        return op
    }

    /** Desfaz a última resposta: o card volta como estava, e os contadores e o histórico também. */
    fun desfazer(agora: Long): Operacao {
        val v = voltas.removeLastOrNull() ?: return emptyList(); val n = notas[v.ref.nota] ?: return emptyList(); val c = n.card(v.ref.o) ?: return emptyList()
        val op = ArrayList<Mudanca>(); op += Mudanca("cards", n.id, v.ref.o, c, v.antes)
        baralhos[v.baralho]?.let { op += Mudanca("decks", it.id, null, it, it.com("td" to v.td)) }
        historico[v.hist]?.let { h ->
            val l = h["h"].lista().orEmpty().toMutableList(); val i = l.indexOfLast { (it as? kotlinx.serialization.json.JsonPrimitive)?.content == v.entrada }; if (i >= 0) l.removeAt(i)
            op += Mudanca("hist", v.hist, null, h, if (v.histNovo && l.isEmpty()) null else h.com("h" to l))
        }
        op += Mudanca("revlog", v.dia, null, dias[v.dia], v.log)
        for ((o, bur) in v.irmaos) n.card(o)?.let { op += Mudanca("cards", n.id, o, it, it.com("bur" to bur.ifEmpty { null })) }
        fila.addAll(0, v.tirados); aprender.removeAll { it == v.ref }
        // o card da tela volta para a fila, a não ser que seja o mesmo que acabou de ser desfeito (o app web o duplica aqui)
        atual?.takeIf { it != v.ref }?.let { if (card?.int("st") == 1 || card?.int("st") == 3) aprender += it else fila.add(0, it) }
        feitas = maxOf(0, feitas - 1); if (v.g > 1) certas = maxOf(0, certas - 1); ms = maxOf(0, ms - v.ms)
        atual = v.ref; virado = false; desde = agora
        return usar(op)
    }

    /** Todos os cards da nota ficam para amanhã. */
    fun adiar(agora: Long): Operacao { val n = nota ?: return emptyList(); val dia = diaEstudo(agora, zona).iso; return usar(n.cards.map { Mudanca("cards", n.id, it.int("o"), it, it.com("bur" to dia)) }).also { proximo(agora) } }
    fun suspender(agora: Long): Operacao { val r = atual ?: return emptyList(); val c = card!!; return usar(listOf(Mudanca("cards", r.nota, r.o, c, c.com("susp" to 1)))).also { proximo(agora) } }
    fun apagar(agora: Long, onde: Int?): Operacao { val n = nota ?: return emptyList(); notas.remove(n.id); proximo(agora); return listOf(Mudanca("cards", n.id, null, n, null, onde)) }
    /** Volta a mostrar um card tirado da vez (desfazer adiar, suspender ou apagar), já com os dados devolvidos. */
    fun voltarPara(r: Ref, op: Operacao, agora: Long) {
        for (m in op) if (m.mod == "cards" && (m.o == null || m.id in notas)) usar(listOf(m))
        if (cardDe(r) == null) return
        fila.removeAll { it == r }; aprender.removeAll { it == r }
        atual?.takeIf { it != r }?.let { fila.add(0, it) }; atual = r; virado = false; desde = agora
    }
}
