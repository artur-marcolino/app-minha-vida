package app.minhavida.novo.pc

/* As contas da mesa do computador, sem tela: o menu recolhe?, quais colunas cabem, quanto cada uma ocupa. Tudo em dp. Medidas de prototipo/pc/ESPEC.md. */

/** O menu recolhido: só os ícones. */
const val TRILHO = 72f
/** Menos que isto e a conversa vira uma tira ruim de ler. */
const val COLUNA_MIN = 440f
const val MAX_COLUNAS = 6
const val PAINEL_LARG = 400f; const val PAINEL_MIN = 320f; const val PAINEL_MAX = 720f
/** Abaixo disto, uma área mostra a composição do celular. */
const val ESTREITA = 600f

fun larguraDoMenu(janela: Float) = if (janela > 2600f) 300f else 280f
/** dele: o que ele escolheu (nulo = o app decide). temMenuProprio: a tela da frente já tem o seu (Controle), e dois menus grandes não cabem abaixo de 2300. */
fun menuRecolhe(janela: Float, dele: Boolean?, temMenuProprio: Boolean) = dele ?: !(janela >= 1240f && !(janela < 2300f && temMenuProprio))

/** Quais colunas aparecem, na ordem da tela. uso: os lugares, da mais importante (a em uso) para a menos usada. A primeira aparece sempre. */
fun cabem(livre: Float, minimos: List<Float>, uso: List<Int>): List<Int> {
    var soma = 0f; val r = ArrayList<Int>()
    for (i in uso) { if (r.isNotEmpty() && soma + minimos[i] > livre) break; soma += minimos[i]; r += i }
    return r.sorted()
}
/** Divide o espaço pelo peso de cada uma, sem deixar nenhuma abaixo do seu mínimo. */
fun larguras(espaco: Float, minimos: List<Float>, pesos: List<Float>): List<Float> {
    if (espaco <= minimos.sum()) return minimos.map { espaco / minimos.size }
    val presas = HashSet<Int>()
    while (true) {
        val sobra = espaco - presas.sumOf { minimos[it].toDouble() }.toFloat(); val soma = pesos.filterIndexed { i, _ -> i !in presas }.sum()
        val l = pesos.mapIndexed { i, p -> if (i in presas) minimos[i] else sobra * p / soma }; val novas = l.indices.filter { it !in presas && l[it] < minimos[it] }
        if (novas.isEmpty()) return l else presas += novas
    }
}
/** Puxou a divisória entre i e a seguinte: só as duas mudam. */
fun puxar(l: List<Float>, minimos: List<Float>, i: Int, dx: Float): List<Float> {
    val d = dx.coerceIn(minOf(0f, minimos[i] - l[i]), maxOf(0f, l[i + 1] - minimos[i + 1])); return l.mapIndexed { k, x -> if (k == i) x + d else if (k == i + 1) x - d else x }
}
/** Com menos que isto para o centro, a coluna da direita passa por cima dele em vez de empurrar. */
fun painelSolto(centro: Float, minimo: Float) = centro < minOf(560f, minimo + 60f)
/** centro: o espaço todo à direita do menu. */
fun larguraDoPainel(quer: Float, centro: Float, minimos: Float) = quer.coerceIn(PAINEL_MIN, maxOf(PAINEL_MIN, minOf(PAINEL_MAX, centro - minimos)))
