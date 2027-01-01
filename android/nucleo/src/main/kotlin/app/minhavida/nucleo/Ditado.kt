package app.minhavida.nucleo

/* Ditado: o dono fala e o texto aparece na caixa. Aqui, só as regras; o microfone e a rede ficam em dados/Ditado.kt. */

/** Quem reconhece começa todo trecho com maiúscula. No meio da frase ela sai, menos em nome próprio conhecido e em sigla. */
private val NOMES = setOf("Rami", "Hermes", "Claude", "Gemini", "Google", "Android", "Windows", "Linux", "Artur", "Moodle", "GitHub")
private val FIM_DE_FRASE = setOf('.', '?', '!', '…', ':', '\n')

/** O que acrescentar a antes para continuar com novo: espaço e maiúscula certos. */
fun emendar(antes: String, novo: String): String {
    val n = novo.trim(); if (n.isEmpty()) return ""
    val fim = antes.trimEnd(' ').lastOrNull(); val espaco = if (antes.isEmpty() || antes.last().isWhitespace() || antes.last() in "([\"“" || n[0] in ",.;:?!)") "" else " "
    val p = n.takeWhile { it.isLetterOrDigit() }
    val s = if (fim == null || fim in FIM_DE_FRASE) n.replaceFirstChar { it.uppercase(PT) } else if (p in NOMES || p.length > 1 && p[1].isUpperCase()) n else n.replaceFirstChar { it.lowercase(PT) }
    return espaco + s
}
private fun palavras(s: String) = s.split(' ', '\n').filter { it.isNotEmpty() }

/**
 * O texto da caixa durante um ditado: o que já estava, com o que foi dito no ponto do cursor.
 * O que ele digita ou corrige à mão no meio do ditado fica como ele deixou, e a fala continua depois.
 */
class TextoDitado(val original: String, cursor: Int) {
    private var antes = original.take(cursor.coerceIn(0, original.length)); private var depois = original.drop(antes.length)
    private var dito = ""; private var cobertas = 0 // palavras ditas que já moram em antes, do jeito que ele deixou
    private val miolo: String get() {
        val m = emendar(antes, palavras(dito).drop(cobertas).joinToString(" "))
        return if (depois.trimStart(' ').firstOrNull()?.isLowerCase() == true) m.removeSuffix(".") else m
    }
    val cursor get() = antes.length + miolo.length
    val texto: String get() { val m = miolo; return antes + m + (if (m.isNotEmpty() && depois.firstOrNull()?.isLetterOrDigit() == true) " " else "") + depois }

    /** tudo = o que foi dito desde o começo, como se entende agora. */
    fun ouviu(tudo: String) { dito = tudo }
    fun editou(novo: String) {
        val velho = texto; if (novo == velho) return
        val i = antes.length; val f = cursor; val p = novo.commonPrefixWith(velho).length
        val s = novo.drop(p).commonSuffixWith(velho.drop(p)).length; val e = velho.length - s // mexeu em velho[p, e)
        if (p > f) { depois = novo.drop(f); return }
        if (e <= i && f > i) { antes = novo.take(novo.length - (velho.length - i)); return }
        val ponto = if (e >= f) novo.length - s else f + novo.length - velho.length
        antes = novo.take(ponto); depois = novo.drop(ponto); cobertas = palavras(dito).size
    }
}

/** Um pedaço de som para o servidor. de = amostra, contada do começo desta sessão. */
class PedidoDitado(val id: String, val de: Int, val som: ByteArray, val fim: Boolean)

/**
 * O som gravado e o que o servidor já entendeu dele. O som só sai da memória quando o texto dele está firme:
 * se a rede cai ou o servidor reinicia, o que falta é mandado de novo, sem perder nem repetir palavra.
 * PCM de 16 bits, 16 kHz, um canal. Um pedido por vez.
 */
class FilaDitado(/** Amostras por pedido: menos pedidos, menos processador no servidor. */ private val minimo: Int = HZ / 5, private val novoId: () -> String) {
    private var som = ByteArray(64_000); private var usados = 0 // bytes a partir de base
    var base = 0; @Synchronized get private set
    private var id = novoId(); private var inicio = 0; private var enviado = 0
    private var antigos = emptyList<String>(); private var firmes = emptyList<String>(); private var parcial = ""
    private var parado = false; private var fechado = false; private var ja = false; private var aCaminho: PedidoDitado? = null
    private val total get() = base + usados / 2
    /** Amostras ainda na memória. */
    val guardado: Int @Synchronized get() = usados / 2
    val terminou: Boolean @Synchronized get() = parado && (fechado || total == 0)
    val dito: String @Synchronized get() = (antigos + firmes + parcial).filter { it.isNotBlank() }.reduceOrNull { a, b -> a + emendar(a, b) }.orEmpty()

    @Synchronized fun por(b: ByteArray, n: Int) {
        if (usados + n > som.size) som = som.copyOf(maxOf(som.size * 2, usados + n))
        System.arraycopy(b, 0, som, usados, n); usados += n
    }
    @Synchronized fun parou() { parado = true }
    /** Pausa na fala: o que falta vai já, sem esperar encher um pedido. */
    @Synchronized fun empurrar() { ja = total > enviado; ate = total }
    private var ate = -1
    /** Tudo o que havia no último empurrar() já virou texto. O que chegou depois é silêncio e não conta, nem se já houver outro pedido no ar: o do fim sai no mesmo instante em que este volta. */
    val emDia: Boolean @Synchronized get() = ate >= 0 && enviado >= ate
    @Synchronized fun voltou() { parado = false; if (fechado) outra() }

    @Synchronized fun proximo(): PedidoDitado? {
        if (aCaminho != null || terminou || (total - enviado < minimo && !parado && !(ja && total > enviado))) return null
        ja = false
        val n = minOf(total - enviado, MAXIMO); val a = (enviado - base) * 2
        return PedidoDitado(id, enviado - inicio, som.copyOfRange(a, a + n * 2), parado && enviado + n == total).also { aCaminho = it }
    }
    /** O pedido não chegou, ou a resposta se perdeu: vai de novo, e o servidor pula o que já ouviu. */
    @Synchronized fun falhou(p: PedidoDitado) { if (aCaminho === p) aCaminho = null }
    /** O servidor não conhece esta sessão (reiniciou): outra começa do último ponto firme. O texto na tela não some. */
    @Synchronized fun perdida(p: PedidoDitado) { if (p.id == id) { val x = parcial; outra(); parcial = x } }
    private fun outra() { antigos = antigos + firmes; firmes = emptyList(); parcial = ""; id = novoId(); inicio = base; enviado = base; aCaminho = null; fechado = false }

    /** tem e base = amostras desde o começo da sessão: até onde o servidor ouviu e até onde o texto está firme. */
    @Synchronized fun respondeu(p: PedidoDitado, tem: Int, base: Int, firmes: List<String>, parcial: String) {
        if (p.id != id) return
        aCaminho = null; this.firmes = firmes; this.parcial = parcial; enviado = (inicio + tem).coerceIn(this.base, total)
        val b = (inicio + base).coerceIn(this.base, enviado); val fora = (b - this.base) * 2
        if (fora > 0) { System.arraycopy(som, fora, som, 0, usados - fora); usados -= fora; this.base = b; if (som.size > 1_000_000 && usados < som.size / 4) som = som.copyOf(som.size / 2) }
        if (p.fim) { fechado = true; if (!parado || total > enviado) outra() } // ele voltou a falar com o fim a caminho
    }
    companion object { const val HZ = 16_000; private const val MAXIMO = HZ * 10 }
}
