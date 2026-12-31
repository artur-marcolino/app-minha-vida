package app.minhavida.nucleo

import kotlin.math.log10
import kotlin.math.sqrt

/*
 * Conversa por voz: o dono fala, a Rami responde em voz alta, e ninguém aperta nada. Aqui, só as regras:
 * quando há voz, quando ele terminou de falar, e em que frases a resposta é dita. Microfone, rede e voz ficam em dados/ConversaPorVoz.kt.
 */

/**
 * Separa fala de silêncio pelo volume, em quadros de 20 ms (PCM de 16 bits, 16 kHz, um canal), e devolve só o som que interessa a quem reconhece:
 * a fala, com uma beirada antes (a primeira sílaba é baixa) e depois. O tempo é contado em som recebido, não no relógio.
 *
 * O silêncio de cada lugar é diferente: o limite acompanha o ruído de fundo dos últimos segundos (o mínimo dele, que aparece até entre as sílabas).
 */
class DetectorDeVoz {
    private var resto = ByteArray(0); private var x1 = 0.0; private var y1 = 0.0
    private val fundo = ArrayDeque<Double>().apply { repeat(FUNDO) { addLast(-60.0) } }; private var menor = 0.0; private var noBloco = 0; private var forte = -60.0; private var piso = -90.0; private var pisoAte = 0L
    private val ultimos = ArrayDeque<Boolean>(); private val antes = ArrayDeque<ByteArray>(); private var sobra = 0
    private var quadros = 0L; private var ultimaVoz = -1L
    /** Alguém fala agora. Um clique de teclado, curto, não conta. */
    var falando = false; private set
    /** Volume do último pedaço, de 0 a 1, para desenhar. */
    var volume = 0f; private set
    /** Houve fala desde o último recomecar(). */
    val falou get() = ultimaVoz >= 0
    /** Há quantos ms não se ouve voz. */
    val mudoHa: Long get() = if (ultimaVoz < 0) 0 else (quadros - ultimaVoz) * 20
    /** Quanto de voz houve nesta vez, em ms. */
    var comVoz = 0L; private set
    /** Com a Rami falando: o volume que o eco dela explica (EcoDela). Só o que passa disso é voz dele. */
    var pisoDoEco = -90.0
    /** Volume de cada quadro do último pedaço, em dB. */
    val quadrosDb = ArrayList<Double>()
    /** Depois que a fala começa, devolve também o silêncio: o reconhecedor do celular espera ouvir como num microfone. */
    var comSilencio = false

    /** Uma vez nova: esquece a fala, mas não o ruído do lugar. */
    fun recomecar() { ultimaVoz = -1; comVoz = 0; falando = false; sobra = 0; antes.clear(); ultimos.clear(); resto = ByteArray(0) }
    /** O que parecia voz não virou palavra nenhuma: é barulho constante, e passa a ser o silêncio daqui. */
    fun eraRuido() { piso = (forte + 3).coerceAtMost(-20.0); pisoAte = quadros + 6000 /* 2 min */; recomecar() }

    fun ouvir(b: ByteArray, n: Int = b.size): ByteArray {
        val tudo = resto + b.copyOf(n); var i = 0; quadrosDb.clear(); val fora = java.io.ByteArrayOutputStream(); var pico = 0.0
        while (i + QUADRO <= tudo.size) { val q = tudo.copyOfRange(i, i + QUADRO); pico = maxOf(pico, quadro(q, fora)); i += QUADRO }
        resto = tudo.copyOfRange(i, tudo.size); volume = sqrt(pico).toFloat().coerceIn(0f, 1f)
        return fora.toByteArray()
    }
    private fun quadro(q: ByteArray, fora: java.io.ByteArrayOutputStream): Double {
        // tira o ronco grave (ventilador, mesa) antes de medir
        var soma = 0.0; var maior = 0.0
        for (k in 0 until QUADRO step 2) { val x = ((q[k + 1].toInt() shl 8) or (q[k].toInt() and 255)) / 32768.0; val y = .962 * (y1 + x - x1); x1 = x; y1 = y; soma += y * y; maior = maxOf(maior, kotlin.math.abs(y)) }
        val db = 10 * log10(soma / (QUADRO / 2) + 1e-10)
        menor = if (noBloco == 0) db else minOf(menor, db); if (++noBloco == 10) { fundo.removeFirst(); fundo.addLast(menor); noBloco = 0 }
        val chao = fundo.min().coerceIn(-75.0, -38.0); val voz = db > maxOf(-52.0, chao + 10, if (quadros < pisoAte) piso else -90.0, pisoDoEco); quadrosDb += db; forte = maxOf(db, forte - .05 /* 2,5 dB por segundo */)
        quadros++; ultimos.addLast(voz); if (ultimos.size > 5) ultimos.removeFirst()
        if (ultimos.count { it } >= 3) { falando = true; ultimaVoz = quadros; if (voz) comVoz += 20 } else if (falando && mudoHa > 200) falando = false
        if (ultimaVoz >= 0 && (comSilencio || quadros - ultimaVoz <= DEPOIS)) { while (antes.isNotEmpty()) fora.write(antes.removeFirst()); fora.write(q) }
        else { antes.addLast(q); if (antes.size > ANTES) antes.removeFirst() }
        return maior
    }
    private companion object { const val QUADRO = 640; const val FUNDO = 15 /* blocos de 0,2 s */; const val ANTES = 20 /* 0,4 s */; const val DEPOIS = 25 /* 0,5 s */ }
}

/* ---------- ele terminou? ---------- */
/** Depois destas ninguém para: a frase continua. */
internal val PENDENTES = ("e ou mas que de do da dos das em no na nos nas para pra pro pros pras por pelo pela com sem sobre até entre a o as os um uma uns umas ao aos à às se quando onde como porque porém então tipo " +
    "é eh ah hum hmm ééé ahn hã né meu minha meus minhas seu sua esse essa este esta aquele aquela cada qualquer quero queria preciso vou vai tenho poderia gostaria coloca cria marca vamos").split(' ').toSet()
/** Estas tanto acabam uma frase ("faz isso", "eu também") quanto a deixam no ar ("eu queria que você"). */
internal val AMBIGUAS = "isso aí assim também mais menos muito só tão todo toda tudo ver fazer ser ter você eu ele ela acho lembra rami".split(' ').toSet()
internal val RESPOSTAS = "sim não nao pode claro isso certo beleza ok tá ta bom boa legal aham uhum valeu obrigado obrigada tchau exato perfeito para chega continua manda faz bora fechou positivo negativo".split(' ').toSet()
internal val PONTAS_DA_PALAVRA = Regex("^[^\\p{L}\\p{N}]+|[^\\p{L}\\p{N}]+$")
/**
 * Quanto silêncio quer dizer "terminei", em ms, pelo que ele disse até aqui. Uma frase que ficou no ar espera bem mais: melhor demorar um pouco do que
 * cortar quem parou para pensar.
 */
fun pacienciaDe(texto: String): Long {
    val t = texto.trim(); val p = t.lowercase(PT).split(' ', '\n').map { it.replace(PONTAS_DA_PALAVRA, "") }.filter { it.isNotEmpty() }
    if (p.isEmpty()) return 2500
    if (p.size <= 2 && p.all { it in RESPOSTAS }) return 1100
    if (t.endsWith(',') || t.endsWith("...") || t.endsWith('…') || t.endsWith(':') || p.last() in PENDENTES) return 4000
    if (t.endsWith('?') || t.endsWith('!')) return 1200
    if (p.last() in AMBIGUAS) return 2600
    return if (t.endsWith('.')) 1600 else 2000
}

/** Decide o fim da vez dele com o silêncio (DetectorDeVoz) e com o texto que vai chegando. paciencia: quanto silêncio pede cada frase, e a partir de quanto a pausa conta. */
class FimDaVez(var respiro: Long = 500, var paciencia: (String) -> Long = ::pacienciaDe) {
    private var texto = ""; private var mudou = 0L; private var desde = 0L
    /** ja = o que ele tinha dito antes de uma pausa. */
    fun comecou(agora: Long, ja: String = "") { texto = ja; mudou = agora; desde = agora }
    fun disse(t: String, agora: Long) { if (t != texto) { texto = t; mudou = agora } }
    /** Que parte da espera já passou, de 0 (ainda fala) a 1 (terminou). */
    fun espera(d: DetectorDeVoz, agora: Long): Float {
        if (!d.falou) return if (texto.isBlank()) 0f else ((agora - desde) / 10_000f).coerceAtMost(1f)
        // lugar barulhento: o volume não baixa nunca, mas as palavras pararam de chegar
        if (d.falando) return if (texto.isNotBlank() && agora - mudou > BARULHO) 1f else 0f
        return if (d.mudoHa < respiro) 0f else (d.mudoHa.toFloat() / paciencia(texto)).coerceAtMost(1f)
    }
    /** Volume alto há muito tempo sem nenhuma palavra: é barulho. */
    fun soBarulho(d: DetectorDeVoz, agora: Long) = d.falando && texto.isBlank() && d.comVoz > 6000 && agora - desde > 9000
    private companion object { const val BARULHO = 4500L }
}

/* ---------- a resposta em frases ---------- */
private val CODIGO_ABERTO = Regex("^\\s{0,3}(```|~~~)"); private val ABREVIADO = Regex("(?:^|[\\s(])(?:dr|dra|sr|sra|srta|prof|profa|ex|av|art|pág|pag|núm|num|nº|n|vs|obs|tel|etc|jan|fev|mar|abr|jun|jul|ago|set|out|nov|dez)\\.$", RegexOption.IGNORE_CASE)
private val NUMERADA = Regex("^\\s*(?:[-*+]\\s+)?\\d{1,3}\\.$")
private val EMOJI = Regex("[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{2B00}-\\x{2BFF}\\x{FE0F}\\x{200D}\\x{20E3}\\x{2190}-\\x{21FF}]")
private val BLOCO = Regex("(?:```|~~~)[\\s\\S]*?(?:```|~~~|$)"); private val COLCHETES = Regex("\\[\\[[^\\]\\n]*(?:\\]\\]?|$)"); private val SOLTOS = Regex("[*_`#|~]+"); private val ITEM = Regex("(?m)^(\\s*)(\\d{1,3})[.)]\\s+")
private val ENDERECO_SOLTO = Regex("<?https?://[^\\s>)]+>?"); private val CAMINHO = Regex("(?<![\\p{L}\\p{N}])[~.]?/(?:[\\w.-]+/)+([\\w.-]+)"); private val VIRGULAS = Regex("(?:\\s*,){2,}")

/** Texto da resposta sem nada que não se fala: markdown, código, marcadores, links, caminhos de arquivo e emoji. */
fun textoParaConversa(md: String): String = textoParaFala(md.replace(BLOCO, "\nO código está na tela.\n").replace(COLCHETES, " ").replace(ITEM, "$1$2, ").replace(Regex("!\\[[^\\]]*\\]\\([^)]*\\)"), " ")
    .replace(Regex("\\[([^\\]]+)\\]\\([^)]*\\)"), "$1").replace(ENDERECO_SOLTO, "o link na tela").replace(CAMINHO, "$1").replace(EMOJI, ""))
    .replace(SOLTOS, " ").split('\n').joinToString("\n") { l -> l.replace(VIRGULAS, ",").trim().trim(',').trim() }.replace(Regex("(?:\\s*,)+[ \\t]*([.!?])"), "$1").replace(Regex("[ \\t]+([,.;:?!])"), "$1").replace(Regex("[ \\t]{2,}"), " ").trim()

/**
 * A resposta chega aos poucos; cada frase sai daqui uma vez só, assim que está inteira, pronta para falar. Nada é cortado no meio de um código, link ou
 * marcador, nem em "R$ 1.250,00", "Dr. Silva" ou "1. item".
 */
class FrasesDaResposta {
    private var lido = ""
    /** O que já estava na tela não é lido em voz alta. */
    fun pular(tudo: String) { lido = tudo }
    /** tudo = a resposta inteira até agora, em markdown. fim = não vem mais nada. cedo = ela ainda não disse nada: serve o primeiro pedaço que dê para falar, sem esperar a frase acabar. */
    fun chegou(tudo: String, fim: Boolean = false, cedo: Boolean = false): List<String> {
        val de = posicao(tudo); val resto = tudo.substring(de); val ate = if (fim) resto.length else corte(resto).let { if (it == 0 && cedo) cortePrimeiro(resto) else it }
        lido = tudo.substring(0, de + ate); if (ate == 0) return emptyList()
        val l = frasesFaladas(resto.substring(0, ate)); return if (cedo && l.isNotEmpty() && resto.substring(0, ate).trimEnd().endsWith(',')) l.dropLast(1) + (l.last() + ",") else l // a vírgula muda o tom: ela ainda vai continuar
    }
    /** Onde parei. O texto pode voltar arrumado do servidor (espaços, um passo gravado antes): acho o lugar pelas letras. */
    private fun posicao(tudo: String): Int {
        if (tudo.startsWith(lido)) return lido.length
        val a = letras(lido); if (a.isEmpty()) return 0
        val b = letras(tudo); val fim = if (b.startsWith(a)) a.length else a.takeLast(40).let { r -> b.lastIndexOf(r).let { if (it < 0) -1 else it + r.length } }
        if (fim < 0) return tudo.length.coerceAtMost(lido.length) // não reconheço: melhor calar um trecho do que repetir tudo
        var n = 0; for (i in tudo.indices) { if (n == fim) return i; if (tudo[i].isLetterOrDigit()) n++ }; return tudo.length
    }
    private fun letras(s: String) = s.filter { it.isLetterOrDigit() }
    /** Até onde o texto já tem frases inteiras. */
    private fun corte(s: String): Int {
        var bom = 0; var linha = 0; var codigo = false; var i = 0
        while (i < s.length) {
            if (i == linha && CODIGO_ABERTO.containsMatchIn(s.substring(i, s.indexOf('\n', i).let { if (it < 0) s.length else it }))) codigo = !codigo
            val ch = s[i]
            when {
                ch == '\n' -> { linha = i + 1; if (!codigo) bom = i + 1 }
                codigo -> Unit
                ch == '[' -> { val f = fimDoColchete(s, i); if (f < 0) return bom; i = f - 1 }
                ch == '`' -> { val f = s.indexOf('`', i + 1); if (f < 0) return bom; i = f }
                ch in ".!?…" -> {
                    var f = i + 1; while (f < s.length && (s[f] in ".!?…" || s[f] in "\"”’)*_")) f++
                    if (f < s.length && s[f].isWhitespace() && !(ch == '.' && f == i + 1 && s.substring(linha, i + 1).let { NUMERADA.matches(it) || ABREVIADO.containsMatchIn(it) })) bom = f
                    i = f - 1
                }
            }
            i++
        }
        return bom
    }
    /** A frase que acabou de chegar inteira, sem esperar a letra seguinte para saber; ou a primeira oração, até a vírgula. 0 = ainda não dá. */
    private fun cortePrimeiro(s: String): Int {
        if (s.any { it in "[`*#|<" } || s.trimStart().firstOrNull()?.let { it == '-' || it.isDigit() } == true) return 0
        if (PRONTA.containsMatchIn(s) && s.trim().contains(' ') && !ABREVIADO.containsMatchIn(s.trimEnd())) return s.length
        val m = ORACAO.find(s) ?: return 0
        return if (m.range.first >= 12 && s.substring(0, m.range.first).trim().split(' ').size >= 3) m.range.last + 1 else 0
    }
    /** Onde acaba "[texto](endereço)" ou "[[marcador]]"; -1 = ainda não chegou inteiro. */
    private fun fimDoColchete(s: String, i: Int): Int {
        if (s.startsWith("[[", i)) { val f = s.indexOf("]]", i); return if (f < 0) (if (s.indexOf('\n', i) >= 0) i + 2 else -1) else f + 2 }
        if (i == s.lastIndex) return -1
        val f = s.indexOf(']', i); if (f < 0) return if (s.length - i > 300 || s.indexOf('\n', i) >= 0) i + 1 else -1
        if (f == s.lastIndex) return -1
        if (s[f + 1] != '(') return f + 1
        val g = s.indexOf(')', f); return if (g < 0) (if (s.length - f > 600) f + 2 else -1) else g + 1
    }
}
private val PRONTA = Regex("[\\p{Ll}]{2}[.!?]$"); private val ORACAO = Regex("(?<=[\\p{L}]{2})[,;:]\\s")
private val FIM_DA_FRASE = Regex("(?<=[.!?…])[\"”’)]*\\s+|\\n+")
/** Um trecho pronto, dividido em frases que a voz do aparelho aguenta. Frases curtas seguidas vão juntas. */
fun frasesFaladas(md: String): List<String> {
    val t = textoParaConversa(md); val l = mutableListOf<String>(); var de = 0
    fun por(s: String) { val f = s.trim(); if (f.none { it.isLetterOrDigit() }) return; if (l.isNotEmpty() && l.last().length + f.length < 60) l[l.lastIndex] += " $f" else l += f }
    for (m in FIM_DA_FRASE.findAll(t)) { if (m.value.any { it == '\n' } || !ABREVIADO.containsMatchIn(t.substring(de, m.range.first))) { por(t.substring(de, m.range.last + 1)); de = m.range.last + 1 } }
    por(t.substring(de))
    return l.flatMap { p -> if (p.length <= 260) listOf(p) else p.split(Regex("(?<=[,;:]) ")).fold(mutableListOf<String>()) { o, x -> if (o.isNotEmpty() && o.last().length + x.length < 220) o[o.lastIndex] += " $x" else o += x; o } }
}

private val SEM_SENTIDO = setOf("Rodando", "Lendo", "Escrevendo", "Editando", "Procurando", "Listando", "Abrindo", "Consultando", "Processando dados", "Clicando na página", "Deixando em segundo plano")
/** O aviso curto de que ela ainda trabalha, quando a resposta demora. Só diz o que o registro mostra; nunca um resultado. vez conta de 0. */
fun fraseDeEspera(blocos: List<BlocoConversa>, vez: Int): String {
    val e = blocos.filterIsInstance<BlocoConversa.Etapa>().lastOrNull { it.fim == 0L }?.let { nomeDaEtapa(it).first }
    val faz = e?.takeIf { it !in SEM_SENTIDO && !it.startsWith("Usando") }?.replaceFirstChar { it.lowercase(PT) }
    return if (faz != null) "Estou $faz." else if (vez == 0) (if (e == null) "Só um instante." else "Estou vendo isso.") else "Ainda estou nisso."
}
/** Quanto esperar em silêncio antes do aviso número vez: o primeiro logo, os outros cada vez mais raros. */
fun esperaDoAviso(vez: Int): Long = when (vez) { 0 -> 10_000; 1 -> 30_000; else -> 60_000 }

/* ---------- conversa fluida ---------- */
/** O mesmo que esperaDoAviso, na conversa fluida: o primeiro sinal vem quando a espera passa do normal (medido em 31/12/2026: a primeira palavra leva de 2 a 6 s). Quem acabou de ganhar um só ganha outro mais tarde. */
fun esperaDoSinal(vez: Int, seguido: Boolean): Long = when (vez) { 0 -> if (seguido) 7000 else 4000; 1 -> 12_000; 2 -> 30_000; else -> 60_000 }
private val SINAIS = listOf("Deixa eu ver.", "Só um segundo.", "Peraí, já te digo.", "Hum, deixa eu pensar.", "Já vejo isso.")
/** O sinal curto de que ela ouviu. Não repete o de antes; com uma ferramenta em uso, diz qual. */
fun sinalDeEspera(blocos: List<BlocoConversa>, vez: Int, n: Int): String = fraseDeEspera(blocos, vez).let { if (vez == 0 && (it == "Só um instante." || it == "Estou vendo isso.")) SINAIS[n % SINAIS.size] else it }
