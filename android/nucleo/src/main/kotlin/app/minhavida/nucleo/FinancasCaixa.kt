package app.minhavida.nucleo

/*
 * O que ele escreve na caixa de Finanças: um gasto ("almoço 32 ontem") ou uma pergunta que o app responde sozinho, sem internet
 * ("quanto gastei com transporte desde outubro"). O que não é nenhum dos dois vai para a conversa. Tradução de folhas.js do protótipo.
 */
private fun palavra(r: String) = Regex("(?<![\\p{L}\\p{N}_])(?:$r)(?![\\p{L}\\p{N}_])", RegexOption.IGNORE_CASE)
private val PERGUNTA = Regex("\\?|^\\s*(quanto|quando|qual|por que|porque|pra onde|para onde|o que|como|se eu|cabe)", RegexOption.IGNORE_CASE)
fun ehPergunta(t: String): Boolean = PERGUNTA.containsMatchIn(t)

private val PALAVRAS = listOf(
    "cinema|jogo|ingresso|boliche|show|steam" to "Lazer", "corrida|bilhete|uber|onibus|metro|posto|gasolina" to "Transporte",
    "pizza|padaria|cafe|lanche|bar|restaurante|esfih|cantina|hamburg|almoco|jantar|sorvete" to "Restaurantes", "feira|mercado|compra do mes|hortifr" to "Mercado", "farmacia|remedio|dentista|consulta" to "Saúde",
    "presente|roupa|tenis|livro|mala" to "Compras", "aluguel|condominio|iptu" to "Moradia", "luz|energia|internet|agua|celular" to "Contas", "streaming|assinatura" to "Assinaturas",
).map { Regex(it.first) to it.second }
/** Categoria pelo que ele escreveu; o que a caixa não conhece passa pelas regras dos lançamentos. */
fun categoriaEscrita(t: String): String = norm(t).let { s -> PALAVRAS.firstOrNull { it.first.containsMatchIn(s) }?.second } ?: categoriaDe(t, "out")

/** vr = vai para o VR em vez de sair do salário. */
data class GastoEscrito(val valor: Double, val desc: String, val cat: String, val dia: String, val nat: Natureza, val vr: Boolean)
private val GASTO = Regex("^(.*?)(?:r\\$\\s*)?([0-9]{1,3}(?:\\.[0-9]{3})+(?:,[0-9]{1,2})?|[0-9]+(?:[.,][0-9]{1,2})?)(?:\\s*reais)?(.*)$", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val ENCHE = palavra("anteontem|ontem|hoje|em dinheiro|no dinheiro|no cart[aã]o|no cr[eé]dito|no d[eé]bito|no pix|no vr|vr|gastei|paguei|deu|foi|de|com|no|na|em")
private val DO_SALARIO = Regex("dinheiro|cart[aã]o|cr[eé]dito|d[eé]bito|(?<![\\p{L}])pix(?![\\p{L}])", RegexOption.IGNORE_CASE); private val DIZ_VR = palavra("vr"); private val ESPACO = Regex("\\s+")
/** noVr = a caixa está na aba do VR; destino = o que ele escolheu na prévia (true = VR). null quando não é um gasto. */
fun lerGasto(t: String, hoje: String, noVr: Boolean = false, destino: Boolean? = null): GastoEscrito? {
    if (ehPergunta(t)) return null
    val m = GASTO.find(t) ?: return null; val valor = lerValor(m.groupValues[2]).valor ?: return null; val r = (m.groupValues[1] + " " + m.groupValues[3]).trim()
    val atras = if (r.contains("anteontem", true)) -2 else if (r.contains("ontem", true)) -1 else 0
    val desc = r.replace(ENCHE, " ").replace(ESPACO, " ").trim(' ', ',', '.').ifEmpty { if (noVr) "Comida" else "Gasto" }; val cat = categoriaEscrita(desc); val dizVr = DIZ_VR.containsMatchIn(t)
    return GastoEscrito(cent(valor), desc.replaceFirstChar { it.uppercase(PT) }, cat, somaDias(hoje, atras), if (cat == "Compras") Natureza.EVENTUAL else Natureza.VARIA,
        destino ?: if (dizVr) true else if (DO_SALARIO.containsMatchIn(t)) false else noVr || ehComida(cat))
}
/** O lançamento que nasce da caixa (fora do VR). */
fun GastoEscrito.lancamento(id: String): kotlinx.serialization.json.JsonObject = objeto("id" to id, "type" to "out", "desc" to desc, "amount" to valor, "cat" to cat, "date" to dia)

sealed interface Pergunta {
    /** "quando chego a 100 mil" */ data class Meta(val valor: Double) : Pergunta
    /** "por que dezembro pesou" */ data class Mudou(val mes: String?) : Pergunta
    data object Vr : Pergunta
    data object Cabe : Pergunta
    /** "e se eu guardar 200 a mais" */ data class ESe(val valor: Double) : Pergunta
    data class PorAno(val cats: List<String>) : Pergunta
    data class Soma(val cats: List<String>, val meses: List<String>, val quando: String) : Pergunta
    data object CustoDeVida : Pergunta
}
private val ASSUNTOS = listOf("transporte|corrida|uber|fretado|onibus" to "Transporte", "restaurante|pizza|padaria|comer fora" to "Restaurantes", "comida|alimenta" to CAT_COMIDA, "mercado|feira" to "Mercado", "assinatura|streaming|<ia>" to "Assinaturas", "lazer|jogo|cinema" to "Lazer",
    "saude|farmacia|academia" to "Saúde", "moradia|aluguel|casa" to "Moradia", "conta|luz|energia|internet" to "Contas", "compra|eventu" to "Compras").map { Regex(it.first.replace("<", "(?<![a-z0-9_])").replace(">", "(?![a-z0-9_])")) to listOf(it.second) }
private val QUANTIA = Regex("([0-9][0-9.]*)\\s*(mil|milhao|milhoes)?"); private fun acha(r: String) = Regex(r)
private val R_META = acha("quando|quanto tempo|chego"); private val R_MUDOU = acha("por que|porque|mudou|mais caro|pesou"); private val R_VR = acha("(?<![a-z0-9_])(vr|vale)(?![a-z0-9_])"); private val R_CABE = acha("cabe|caber|teto"); private val R_SE = acha("se eu|menos por mes|a menos|guardar")
private val R_ANO = acha("por ano|ao ano"); private val R_CUSTO = acha("custo de vida|minha vida|por mes|para onde|pra onde|onde vai"); private val R_ESTE = acha("este mes|esse mes"); private val R_DESDE = acha("desde|a partir")
/** null: não é conta que o app saiba fazer; leve para a conversa com o texto já escrito. */
fun entenderPergunta(t: String, m: Mesa, c: Custo): Pergunta? {
    val s = norm(t); val cs = ASSUNTOS.firstOrNull { it.first.containsMatchIn(s) }?.second; val este = m.hoje.take(7); val ms = (listOf(m.inicio.take(7)) + c.meses.drop(1) + este).distinct(); fun nome(x: String) = MESES[x.substring(5).toInt() - 1]
    val i = MESES.indexOfFirst { norm(it) in s }; val dito = if (i < 0) null else ms.lastOrNull { it.substring(5).toInt() == i + 1 }
    val (per, rot) = when {
        R_ESTE.containsMatchIn(s) -> listOf(este) to "em ${nome(este)}"
        "mes passado" in s -> ms.getOrElse(ms.size - 2) { este }.let { listOf(it) to "em ${nome(it)}" }
        dito != null && R_DESDE.containsMatchIn(s) -> ms.filter { it >= dito } to "desde ${nome(dito)}"
        dito != null -> listOf(dito) to "em ${nome(dito)}"
        else -> ms to "desde ${nome(ms[0])}"
    }
    val v = QUANTIA.find(s)?.let { q -> q.groupValues[1].replace(".", "").toDoubleOrNull()?.times(when (q.groupValues[2]) { "" -> 1.0; "mil" -> 1e3; else -> 1e6 }) }
    return when {
        R_META.containsMatchIn(s) && v != null && v > 0 -> Pergunta.Meta(v)
        R_MUDOU.containsMatchIn(s) -> Pergunta.Mudou(dito ?: c.hist.lastOrNull()?.mes)
        R_VR.containsMatchIn(s) -> Pergunta.Vr
        R_CABE.containsMatchIn(s) -> Pergunta.Cabe
        R_SE.containsMatchIn(s) && v != null && v > 0 -> Pergunta.ESe(v)
        R_ANO.containsMatchIn(s) && cs != null -> Pergunta.PorAno(cs)
        cs != null -> Pergunta.Soma(cs, per, rot)
        R_CUSTO.containsMatchIn(s) -> Pergunta.CustoDeVida
        else -> null
    }
}
/** Mês a mês o que a pergunta soma. Compras são o que foi uma vez só, à parte do custo de vida. */
fun somar(q: Pergunta.Soma, m: Mesa, c: Custo, f: Fechamento): List<Pair<String, Double>> = q.meses.map { mes ->
    mes to cent(q.cats.sumOf { cat -> if (cat == "Compras") m.gastos.filter { it.nat == Natureza.EVENTUAL && it.dia.take(7) == mes }.sumOf { it.valor } else saiuDe(m, c, f, cat, mes) }) }
