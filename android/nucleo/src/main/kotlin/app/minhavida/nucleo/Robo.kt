package app.minhavida.nucleo

/*
 * O elenco dos agentes em arte de terminal, aprovado pelo Artur em 29/12/2026 (tools/robos/elenco.js, cópia fiel). Isto é o mesmo desenho em Kotlin, peça por peça e na mesma ordem:
 * RoboTest compara as 2.056 combinações com o que o original desenha. Não mude um bloco, uma cor ou um tempo aqui: mude o original com o OK dele e rode tools/paridade-robos.mjs.
 *
 * Quem é quem: ALTO DA CABEÇA = tipo de trabalho | COR = um agente | PÉS = modelo | tamanho e braços = agente (o ajudante é pequeno e sem braços). O que ele faz agora é o símbolo ao lado.
 * Um caractere tem 2 x 2 pedaços, e cada pedaço é duas vezes mais alto que largo: x em pedaços (1), y em pedaços (2).
 */

/** Um pedaço do desenho. A cor é a letra do original: # corpo, o tinta, + traço (muda com o tema), r rosa de ação, w o que vai sobre o rosa, b o fundo da tela. */
sealed interface Peca
/** Blocos cheios: x, y, largura e altura de cada um, em sequência. */
class Blocos(val cor: Char, val r: DoubleArray) : Peca
/** Um traço fino, com o caminho do original. */
class Traco(val d: String, val cor: Char, val largura: Double = 1.0) : Peca
/** Troca de quadros, sem nada no meio. ms é o ciclo inteiro; fim: para depois de oito voltas. */
class Quadros(val q: List<List<Peca>>, val ms: Int, val fim: Boolean = false) : Peca
/** Olhos abertos e, de 4,2 em 4,2 s, fechados por um instante. */
class Pisca(val aberto: List<Peca>, val fechado: List<Peca>) : Peca
/** fraco: a sombra de quem ainda não começou. sobe: o corpo de quem flutua, uma célula para cima e para baixo. */
class Grupo(val pecas: List<Peca>, val dx: Int = 0, val dy: Int = 0, val fraco: Boolean = false, val flutua: Boolean = false, val sobe: Boolean = false) : Peca
/** O desenho inteiro: a caixa vai de y -1 a alto - 1. */
class Desenho(val largo: Int, val alto: Int, val pecas: List<Peca>)

private typealias Figura = List<Peca>
private operator fun Peca.plus(o: Peca): Figura = listOf(this, o)

object Robo {
    const val TINTA = 0xFF2B1A25
    /** Cores chapadas, na ordem em que um agente novo pega a primeira livre. */
    val CORES = linkedMapOf("anil" to 0xFF5570D6, "mostarda" to 0xFFAD7F1E, "coral" to 0xFFD35C68, "ceu" to 0xFF3787BE, "ameixa" to 0xFFA45FA0, "lilas" to 0xFF8D74D8, "ardosia" to 0xFF6F7D9E, "cacau" to 0xFF9A7159)
    val ORDEM = CORES.keys.toList()

    /* ---------- desenho ---------- */
    private fun pinta(lin: List<String>, x0: Double = 0.0, y0: Double = 0.0): Figura {
        val d = LinkedHashMap<Char, ArrayList<Double>>()
        lin.forEachIndexed { j, l -> var i = 0; while (i < l.length) { val k = l[i]; if (k == '.') { i++; continue }; var n = 1; while (i + n < l.length && l[i + n] == k) n++; d.getOrPut(k) { ArrayList() }.run { add(x0 + i); add((y0 + j) * 2); add(n.toDouble()); add(2.0) }; i += n } }
        return d.map { (k, r) -> Blocos(k, r.toDoubleArray()) }
    }
    private fun pinta(vararg lin: String, x0: Double = 0.0, y0: Double = 0.0) = pinta(lin.toList(), x0, y0)
    private fun caixa(x: Double, y: Double, w: Double, h: Double, k: Char = '#') = Blocos(k, doubleArrayOf(x, y * 2, w, h * 2))
    private fun q(fs: List<Figura>, ms: Int, fim: Boolean = false): Figura = if (fs.size == 1) fs[0] else listOf(Quadros(fs, ms, fim))

    /* ---------- cabeças ---------- */
    private const val CHEIA = "....##################...."
    private const val FINA = "......##############......"
    private fun barras(a: List<Double>, x: Double, w: Double, passo: Double): Figura = a.mapIndexed { i, h -> caixa(x + i * passo, 2 - h, w, h, '+') }
    private fun folha(x: Double, w: Double, a: List<Int>, y: Double = 0.0): Figura = listOf<Peca>(caixa(x, y - .4, w, 2.4 - y, '+')) + a.mapIndexed { i, l -> Blocos('b', doubleArrayOf(x + 1.4, y * 2 + .5 + i * 1.7, l.toDouble(), .8)) }
    /** O tipo de trabalho. */
    class Oficio internal constructor(val nome: String, val faz: String, internal val alto: List<List<String>>, internal val mini: List<String>, internal val um: Boolean = false, internal val fino: Boolean = false, internal val visor: Boolean = false, internal val fenda: Boolean = false, internal val bico: Boolean = false,
        internal val enf: List<List<Peca>>? = null, internal val enfm: List<Peca> = emptyList(), internal val cheio: List<String>? = null)
    val OFICIOS: Map<String, Oficio> = linkedMapOf(
        "luneta" to Oficio("Luneta", "pesquisa", listOf(listOf("................####++....", "..............######......", CHEIA), listOf("..................####++..", "................######....", CHEIA)), listOf("........###+..", "......####...."), um = true),
        "chave" to Oficio("Chave", "código e consertos", listOf(listOf("....#######....#######....", "....######......######....", "....#######....#######...."), listOf("....########..########....", "....#######....#######....", "....########..########....")), listOf("..####..####..", "..###....###..")),
        "datilo" to Oficio("Datilo", "textos e relatórios", List(3) { listOf("", "", "..#####################+..") }, listOf("", ".############."), enf = listOf(listOf(7, 5), listOf(4, 7), listOf(7, 3)).map { folha(8.0, 10.0, it) }, enfm = folha(4.0, 6.0, emptyList()), cheio = listOf("........##########........", "........##########........")),
        "barras" to Oficio("Barras", "planilhas e dinheiro", List(3) { listOf("", "", CHEIA) }, listOf("", ""), enf = listOf(listOf(.5, 1.0, 1.5, 2.0), listOf(1.0, .5, 2.0, 1.5), listOf(.5, 1.5, 1.0, 2.0)).map { barras(it, 5.0, 3.0, 4.4) }, enfm = barras(listOf(.7, 1.3, 2.0), 2.5, 2.0, 3.5), cheio = listOf("..................###.....", ".........###..###.###.....")),
        "ponteiro" to Oficio("Ponteiro", "testes e conferências", listOf(listOf(".........########.........", "......##############......", CHEIA)), listOf("....######....", "..##########.."), visor = true),
        "lapis" to Oficio("Lápis", "imagem e desenho", listOf(listOf("............++............", "..........++++++..........", "........##########........")), listOf("......++......", "....######...."), fino = true),
        "carteiro" to Oficio("Carteiro", "sites, contas e recados", listOf(listOf("+++++.....................", "....+.##############......", CHEIA), listOf("..........................", "+++++.##############......", CHEIA)), listOf("+++...........", "..+########..."), fenda = true),
        "chaleira" to Oficio("Chaleira", "um pouco de tudo", listOf(listOf("........##########........", "......##..........##......", CHEIA)), listOf("....######....", "..##......##.."), bico = true),
    )
    fun oficio(id: String) = OFICIOS[id] ?: OFICIOS.getValue("chaleira")
    private fun cabeca(c: Oficio) = pinta(List(3) { if (c.fino) FINA else CHEIA }, 0.0, 3.0)
    private fun tronco(c: Oficio): Figura = listOf(if (c.fino) caixa(8.0, 6.5, 10.0, 1.5) else caixa(6.0, 6.5, 14.0, 1.5))
    private val BICO = pinta("##....", ".##...", "..##..", x0 = 0.0, y0 = 1.5)

    /* ---------- olhos ---------- */
    private fun olhos(t: String, c: Oficio, k: Int = 0): Figura {
        if (c.um) when (t) { "vivo" -> 3.5; "baixo" -> 3.85; "cima" -> 2.9; "pede" -> 3.5; else -> null }?.let { v -> val dx = if (t == "vivo") listOf(0, 2, 0, -2)[k] else 0; return listOf(caixa(10.0, 2.5, 6.0, 3.0, 'o'), caixa(9.0, 3.0, 8.0, 2.0, 'o'), caixa(12.0 + dx, v, 2.0, 1.0)) }
        val xs = if (c.um) listOf(13.0) else if (c.fino) listOf(10.0, 16.0) else listOf(9.0, 17.0); val sb = if (c.fenda) .45 else 0.0
        fun e(y: Double, h: Double): Figura = xs.map { x -> caixa(x - (if (c.um) 3 else 1), y - sb, if (c.um) 6.0 else 2.0, h, 'o') }
        return when (t) {
            "vivo" -> e(3.0, 2.0); "baixo" -> e(4.0, 1.4); "cima" -> e(2.7, 1.6); "pede" -> e(2.7, 2.6); "pisca" -> e(4.0, .5); "meio" -> e(4.0, 1.0); "dorme" -> e(4.5, .5)
            "feliz" -> xs.map { x -> Traco(if (c.um) "M10.6 9.8L13 6.6L15.4 9.8" else "M${n(x - 1.7)} ${n(9.2 - sb * 2)}L${n(x)} ${n(6.8 - sb * 2)}L${n(x + 1.7)} ${n(9.2 - sb * 2)}", 'o', 1.2) }
            else -> xs.map { x -> Traco("M${n(x - 1.4)} ${n(6.6 - sb * 2)}l2.8 2.8M${n(x + 1.4)} ${n(6.6 - sb * 2)}l-2.8 2.8", 'o', 1.2) }
        }
    }

    /* ---------- pés: pesado anda, médio roda, leve flutua, de outra casa vem de esteira ---------- */
    private val PES: Map<String, List<Figura>> = mapOf(
        "opus" to listOf(listOf(".......###......###.......", ".......###......###......."), listOf(".......###......###.......", ".......###................"), listOf(".......###......###.......", ".......###......###......."), listOf(".......###......###.......", "................###.......")).map { pinta(it, 0.0, 8.0) },
        "sonnet" to listOf(listOf("......++.++....++.++......", "......+++++....+++++......"), listOf("......+++++....+++++......", "......++.++....++.++......")).map { pinta(it, 0.0, 8.0) },
        "haiku" to listOf(8.0, 9.0).map { pinta(".........++....++.........", y0 = it) },
        "outro" to listOf(listOf(".....++.+++.+++.+++.+.....", "......++++++++++++++......"), listOf(".....+.+++.+++.+++.++.....", "......++++++++++++++......")).map { pinta(it, 0.0, 8.0) },
    )
    private val PMS = mapOf("opus" to 720, "sonnet" to 420, "haiku" to 560, "outro" to 480)
    fun familia(m: String) = when { Regex("opus|fable", RegexOption.IGNORE_CASE).containsMatchIn(m) -> "opus"; m.contains("sonnet", true) -> "sonnet"; m.contains("haiku", true) -> "haiku"; else -> "outro" }

    /* ---------- o símbolo ao lado: o que ele faz agora ---------- */
    private const val X = 24.0
    private fun lin(y: Double, w: Double, x: Double = X): Peca = Traco("M${n(x + .5)} ${n(y)}h${n(w - 1)}", '+', .9)
    private val VISTO = listOf(".......++", ".....++..", "++.++....", "..++.....")
    private val GIRO = listOf(0 to 0, 2 to 0, 4 to 0, 4 to 1, 4 to 2, 2 to 2, 0 to 2, 0 to 1)
    private fun giro(k: Int): Figura = GIRO.mapIndexed { i, (x, y) -> if ((i - k + 8) % 8 < 4) caixa(X + 1 + x, 4.0 + y, 2.0, 1.0, '+') else caixa(X + 1.6 + x, 4.3 + y, .8, .4, '+') }
    private val MOLDURA: Peca = Traco("M${n(X + .5)} 6.5h7v9h-7z", '+', .9)
    private val ACAO: Map<String, () -> Figura> = linkedMapOf(
        "lendo" to { q(List(3) { k -> List(3) { i -> if (i == k) caixa(X, 4 + i * 1.4, 8.0, 1.0, '+') else lin(9 + i * 2.8, listOf(8.0, 6.0, 7.0)[i]) } }, 1500) },
        "escrevendo" to { q(listOf(1 to 3, 0 to 0, 0 to 3, 0 to 6, 1 to 0).map { (l, w) -> buildList { if (l != 0) add(lin(9.0, 8.0)) else if (w != 0) add(lin(9.0, w.toDouble())); if (l != 0 && w != 0) add(lin(13.0, w.toDouble())); add(caixa(X + w + (if (w != 0) .6 else 0.0), if (l != 0) 5.5 else 3.5, 2.0, 2.0, '+')) } }, 1600) },
        "pesquisando" to { q(listOf(0.0 to 0.0, 1.0 to 0.0, 1.0 to .5, 0.0 to .5).map { (x, y) -> pinta(".++++...", "++..++..", ".++++...", "....+++.", x0 = X + x, y0 = 3.75 + y) }, 1600) },
        "rodando" to { q(List(8) { giro(it) }, 960) },
        "testando" to { q(listOf(2, 3, 0, 1).map { k -> List(3) { i -> if (i < k) caixa(X, 4 + i * 1.4, 2.0, 1.0, '+') else lin(9 + i * 2.8, 2.0) }.flatMapIndexed { i, p -> listOf(p, lin(9 + i * 2.8, 5.0, X + 3)) } }, 1800) },
        "navegando" to { q(listOf(3.0, 5.0, 1.5).map { w -> listOf(MOLDURA, caixa(X, 3.0, 8.0, 1.0, '+'), caixa(X + 1.5, 5.4, w, .9, '+')) }, 1500) },
        "olhando" to { q(listOf(5.2, 2.0).map { x -> listOf(MOLDURA, caixa(X + x, 4.0, 1.3, .6, '+')) + pinta("...+....", "..+++.+.", ".++++++.", x0 = X, y0 = 4.8) }, 1500) },
        "pensando" to { q(listOf(3, 0, 1, 2).map { k -> List(3) { it }.filter { it < k }.map { i -> caixa(X + i * 3, 5.5, 2.0, 1.0, '+') } }, 1600) },
        "chamando" to { q(listOf(0.0, .5, 1.0).map { y -> pinta(".++++++.", "..++++..", "...++...", x0 = X, y0 = 4 + y) }, 1100) },
    )
    val ACOES = ACAO.keys.toList()
    private fun sinal(s: String): Figura = when (s) {
        "vez" -> q(listOf(pinta("++++++++", "..++++..", "..+..+..", "++++++++", x0 = X, y0 = 4.0), pinta("++++++++", "..+..+..", "..++++..", "++++++++", x0 = X, y0 = 4.0)), 2200)
        "pede" -> q(listOf(0.0, .5).map { y -> listOf(caixa(X, y, 8.0, 4.0, 'r'), Traco("M${n(X + 2.2)} ${n(y * 2 + 2.8)}V${n(y * 2 + 1.7)}H${n(X + 5.8)}V${n(y * 2 + 3.9)}H${n(X + 4)}V${n(y * 2 + 4.9)}", 'w', 1.2), caixa(X + 3.4, y + 3, 1.2, .6, 'w'), caixa(X, y + 4, 1.5, 1.6 - y, '+')) }, 1000)
        "pronto" -> pinta(VISTO, X - 1, 3.0)
        "falhou" -> q(listOf(pinta("++", "++", "..", "++", x0 = X + 4, y0 = 3.5), emptyList()), 1300)
        "parado" -> pinta("++..++", "++..++", x0 = X, y0 = 7.5)
        else -> q(listOf(listOf(caixa(X, 7.0, 4.0, 1.0, '+')), emptyList()), 1200)
    }

    /* ---------- estados ---------- */
    private class Est(val o: String, val s: String = "", val ac: String = "", val porta: Boolean = false, val imovel: Boolean = false, val senta: Boolean = false)
    private val EST = linkedMapOf("trabalhando" to Est("vivo"), "pensando" to Est("cima", ac = "pensando"), "esperando" to Est("baixo", ac = "chamando", porta = true), "vez" to Est("meio", "vez", imovel = true), "pede" to Est("pede", "pede"), "pronto" to Est("feliz", "pronto", imovel = true),
        "falhou" to Est("xis", "falhou", imovel = true), "parado" to Est("dorme", "parado", imovel = true, senta = true), "quieto" to Est("meio", "quieto", imovel = true))
    val ESTADOS = EST.keys.toList()
    private val OLHO_ACAO = setOf("lendo", "escrevendo", "testando", "navegando", "olhando")
    const val LARGO = 32; const val ALTO = 21; const val LARGO_MINI = 14; const val ALTO_MINI = 13

    /** O agente, de corpo inteiro. fraco: a sombra de quem está na fila ou chegando. */
    fun agente(of: String, modelo: String, est: String, acao: String = "", fraco: Boolean = false): Desenho {
        val c = oficio(of); val fam = familia(modelo); val st = if (est in EST) est else "trabalhando"; val e = EST.getValue(st); val mexe = st == "trabalhando"; val ac = if (mexe) (if (acao in ACAO) acao else "rodando") else e.ac; val ol = if (mexe) (if (ac in OLHO_ACAO) "baixo" else "vivo") else e.o
        val bico = if (c.bico) BICO else emptyList(); val cb = cabeca(c); val tr = tronco(c); val fenda: Figura = if (c.fenda) listOf(caixa(9.0, 5.15, 8.0, .4, 'o')) else emptyList()
        fun al(i: Int): Figura = pinta(c.alto[i]) + (c.enf?.get(i) ?: emptyList())
        if (fraco) return Desenho(LARGO, ALTO, listOf(Grupo(al(0) + cb + tr + bico + olhos("dorme", c) + PES.getValue(fam)[0], fraco = true)))
        val alto = q((if (mexe) c.alto.indices.toList() else listOf(0)).map { al(it) }, c.alto.size * 430)
        val aberto = if (c.um && mexe && ol == "vivo") q(List(4) { olhos("vivo", c, it) }, 2400) else olhos(ol, c)
        val cara: Figura = if (ol in setOf("vivo", "baixo", "cima", "pede")) listOf(Pisca(aberto, olhos("pisca", c))) else aberto
        val extra = fenda + if (c.visor) listOf<Peca>(caixa(9.0, .9, 8.0, 1.2, 'o')) + q((if (mexe) listOf(14.0, 12.4, 10.0, 12.4) else listOf(12.4)).map { listOf(caixa(it, .9, 1.3, 1.2)) }, 1700) else if (c.bico && mexe) q(listOf(listOf(caixa(0.0, .5, 1.0, .7, '+')), listOf(caixa(1.0, -.3, 1.0, .7, '+')), emptyList()), 1300) else emptyList()
        val mx = if (c.fino) 2 else 0; fun b(a: Double, d: Double, x: Double = 3.0 + mx): Figura = caixa(x, a, 2.0, 1.0) + caixa(24 - x, d, 2.0, 1.0)
        val bracos = when { st == "pronto" -> q(listOf(2.5, 3.5).map { b(it, it, 1.0 + mx) }, 760, true); st == "pede" -> caixa(3.0 + mx, 6.5, 2.0, 1.0) + caixa(22.5, 5.0, 1.5, 1.0); mexe -> q(listOf(b(7.0, 6.3), b(6.3, 7.0)), if (ac == "escrevendo") 320 else 640); st == "falhou" || st == "parado" -> b(7.0, 7.0); else -> b(6.6, 6.6) }
        val porta: Figura = if (e.porta) listOf(caixa(10.0, 6.9, 6.0, 1.1, 'o')) else emptyList()
        // falhou: as linhas de cima saem do lugar, como tela com defeito
        val fig = if (st == "falhou") tr + bracos + Grupo(al(0) + bico + cb + cara + extra, dx = 3) else tr + bracos + alto + cb + bico + cara + extra + porta
        val pes = if (e.imovel) PES.getValue(fam)[0] else q(PES.getValue(fam), PMS.getValue(fam))
        val corpo: Figura = if (e.senta) listOf(Grupo(fig, dy = 4)) else pes + if (fam == "haiku") listOf(Grupo(fig, dy = -1, flutua = true, sobe = !e.imovel)) else fig
        return Desenho(LARGO, ALTO, corpo + if (e.s.isNotEmpty()) sinal(e.s) else if (ac.isNotEmpty()) ACAO.getValue(ac)() else emptyList())
    }

    /* ---------- ajudante: três linhas de caracteres, sem braços ---------- */
    private val PM = mapOf("opus" to listOf("...##....##...", "...##.........", "...##....##...", ".........##..."), "sonnet" to listOf("...++....++...", "..+++....+++.."), "haiku" to listOf("....+.........", "........+....."), "outro" to listOf("..+.++.++.++..", "..++.++.++.+.."))
    /** est: trabalhando, pronto, falhou, fila, parado, recebe. */
    fun mini(of: String, modelo: String, est: String): Desenho {
        val c = oficio(of); val fam = familia(modelo); val anda = est == "trabalhando"; val xs = if (c.um) listOf(7.0) else listOf(4.5, 9.5); val w = if (c.um) 4.0 else 2.0
        fun ab(y: Double, h: Double): Figura = xs.map { caixa(it - w / 2, y, w, h, 'o') }
        val cara: Figura = when (est) {
            "recebe" -> ab(2.3, 1.3); "pronto" -> xs.map { x -> Traco("M${n(x - 1.2)} 7.6L${n(x)} 5.8L${n(x + 1.2)} 7.6", 'o') }; "falhou" -> xs.map { x -> Traco("M${n(x - 1)} 5.6l2 2M${n(x + 1)} 5.6l-2 2", 'o') }
            "fila", "parado" -> ab(3.4, .5); else -> listOf(Pisca(ab(2.7, 1.4), ab(3.4, .5)))
        }
        val corpo = pinta("..##########..", "..##########..", "..##########..", y0 = 2.0); val alto = pinta(c.mini) + c.enfm
        val pe = if (fam == "haiku") q((if (anda) listOf(10.6, 11.4) else listOf(10.6)).map { y -> listOf(Traco("M4.5 ${n(y)}h1M8.5 ${n(y)}h1", '+', .9)) }, 560) else if (anda) q(PM.getValue(fam).map { pinta(it, y0 = 5.0) }, PMS.getValue(fam)) else pinta(PM.getValue(fam)[0], y0 = 5.0)
        val fig = (if (est == "falhou") corpo + Grupo(alto + pinta("..##########..", y0 = 2.0), dx = 2) else alto + corpo) + cara
        return Desenho(LARGO_MINI, ALTO_MINI, if (est == "fila") listOf(Grupo(fig, fraco = true)) else pe + if (fam == "haiku" && est != "parado") listOf(Grupo(fig, dy = -1, flutua = true, sobe = anda)) else fig)
    }

    /** Só a forma, de uma cor: uma ideia, que ainda não é ninguém. */
    fun silhueta(of: String): Desenho { val c = oficio(of)
        val l = ((c.cheio?.plus(c.alto[0][2])) ?: c.alto[0]).map { it.replace('+', '#') } + List(3) { if (c.fino) FINA else CHEIA } + listOf("......##############......", "......##############......", ".......###......###.......", ".......###......###.......")
        return Desenho(LARGO, ALTO, pinta(l) + if (c.bico) BICO else emptyList())
    }

    /* ---------- nascimento: tipo pelo pedido, cor pelo id ---------- */
    private val PISTAS = listOf(
        "carteiro" to "^progresso|e-?mail|mandar|reserv|login|conta\\b|cadastr|banco|comprar|agendar|recado|mensagem", "ponteiro" to "test|confer|valid|revis|audit|medi[rç]|prova\\b|ensai",
        "chave" to "consert|corrig|bug|erro|c[oó]digo|program|servidor|instala(dor|r o)|app\\b|api\\b|site novo|publicar|implement", "lapis" to "imagem|desenh|arte|maquete|visual|[ií]cone|capa|tela|v[ií]deo|anima",
        "luneta" to "pesquis|procur|busc|ach(ar|a)\\b|barat|hotel|compar|vaga|radar|levantar|refer[eê]ncia|\\bler\\b", "barras" to "planilha|gasto|extrato|dinheiro|finan|soma|tabela|dados|estat|calcul|or[cç]amento",
        "datilo" to "resum|escrev|texto|relat[oó]rio|plano|nota|roteiro|proposta|documento|aula",
    ).map { (k, r) -> k to Regex(r, RegexOption.IGNORE_CASE) }
    fun oficioDe(titulo: String, pedido: String = ""): String { for (s in listOf(titulo, pedido)) for ((k, r) in PISTAS) if (r.containsMatchIn(s)) return k; return "chaleira" }
    /** Servidor antigo não diz a cor: sai sempre a mesma, tirada do id. */
    fun corDoId(id: String): String { var h = 2166136261.toInt(); for (c in id) { h = h xor c.code; h *= 16777619 }; return ORDEM[(h.toUInt() % 8u).toInt()] }
}

/** O número como o original o escreve. */
internal fun n(v: Double): String = if (v == Math.rint(v)) v.toLong().toString() else v.toString()
