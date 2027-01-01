package app.minhavida.nucleo

/*
 * Conversa por voz de verdade: o microfone fica aberto o tempo todo, e ele pode falar por cima dela ou continuar a frase. Aqui, só as regras, sem som nem rede:
 * o que é eco da voz dela, o que é barulho, o que é "aham", o que é ordem de parar e o que é fala. Quem usa: dados/ConversaPorVoz.kt.
 * Na dúvida a voz dela só abaixa; ela para quando há palavra. Desenho e fontes: docs/nativo/VOZ-FLUIDA.md.
 */

/** Quanto do som dela volta pelo microfone, aprendido enquanto ela fala. O que passa bem disso é ele. */
class EcoDela {
    private val vistos = ArrayDeque<Double>(); private val espera = ArrayDeque<Double>(); private var calou = Long.MIN_VALUE / 2; private var soando = false
    val aprendeu get() = vistos.size >= APRENDE
    /** quadros = volumes de 20 ms do microfone. duvida = parece que ele fala: isso não entra na conta. */
    fun ouviu(quadros: List<Double>, fala: Boolean, duvida: Boolean, agora: Long) {
        if (fala) soando = true else if (soando) { soando = false; calou = agora }
        if (!fala || duvida) { espera.clear(); return }
        // só conta o que já tem 0,4 s sem virar dúvida: senão a primeira sílaba dele vira "eco", o limite sobe e ela fica surda
        for (q in quadros) { espera.addLast(q); if (espera.size > ATRASO) contar(espera.removeFirst()) }
    }
    /** O que parecia ele era ela mesma: conta também. */
    fun eraEco(quadros: List<Double>) = quadros.forEach(::contar)
    private fun contar(q: Double) { vistos.addLast(q); if (vistos.size > JANELA) vistos.removeFirst() }
    fun piso(agora: Long): Double = if (!soando && agora - calou > RABO) -90.0 else if (!aprendeu) PRIMEIRO else (vistos.sorted()[(vistos.size * .9).toInt()] + 9).coerceIn(-60.0, -8.0)
    private companion object { const val APRENDE = 40; const val JANELA = 200; const val ATRASO = 20; const val RABO = 400L; const val PRIMEIRO = -34.0 }
}

private val SO_LETRAS = Regex("[^\\p{L}\\p{N}\\s]"); private val BRANCOS = Regex("\\s+")
fun palavrasDaFala(t: String): List<String> = t.lowercase(PT).replace(SO_LETRAS, " ").trim().split(BRANCOS).filter { it.isNotEmpty() }
private val ORDEM = Regex("^(?:(?:rami|não|nao|ei|opa|ó) )*(?:para|pare|chega|espera|calma|silêncio|silencio|quieta|parou|peraí|pera aí|espera aí|para aí|calma aí|pode parar|cala a boca|já entendi|tá bom chega)(?: (?:rami|aí|por favor|um pouco))*$")
/** "Para", "Chega, Rami", "Pode parar": quer silêncio, e não há pergunta para responder. */
fun ehOrdemDeParar(t: String) = ORDEM.matches(palavrasDaFala(t).joinToString(" "))
private val ACENOS = "aham uhum hum hmm hm sim é tá ta ok okay certo isso entendi entende legal ah oh ahã nossa beleza sei claro exato verdade bom boa haha ha um uh mm".split(' ').toSet()
fun ehAceno(p: List<String>) = p.isNotEmpty() && p.all { it in ACENOS || it.all { c -> c == 'h' || c == 'a' } }
/**
 * Palavras que aparecem em quase toda frase do português. O reconhecedor do notebook não sabe em que língua está e, numa tosse ou numa porta, inventa inglês ("Thank you", "Oh my god"):
 * o que não tem nenhuma destas não é ele.
 */
private val COMUNS = ("que de eu não nao você voce para pra com uma um os as se na do da dos das em por mais mas como quando onde qual quais quem quanto quanta quantos quantas isso isto esse essa este esta aquele aquela ele ela eles elas meu minha " +
    "meus minhas seu sua nós gente já ainda agora hoje amanhã ontem depois antes também só muito muita pouco tudo nada algo outra outro coisa coisas vez hora horas dia dias semana mês ano tem tenho ter tinha foi era ser são está estou tô tava vai vou vamos " +
    "quero queria preciso pode posso fala falar me te nem então porque porquê sobre até sem entre lá aqui aí ali melhor assim volta muda deixa faz fazer fiz diz disse conta manda olha escuta espera chega cria marca abre mostra repete explica pesquisa procura cancela apaga lembra " +
    "tarefa agenda conversa assunto rami peraí calma errado certo mesmo sabe acho dá dar bem mal ao à às ou e o a é").split(' ').toSet()
private val SOZINHAS = "não nao errado mentira volta rami peraí calma repete cancela como quê".split(' ').toSet()
private val TEM_ACENTO = Regex("[áéíóúâêôãõç]")
/** Há palavra dele aqui, e não tosse nem invenção? soPortugues = quem ouviu só conhece português (o reconhecedor do celular): qualquer palavra serve. */
fun ehFala(p: List<String>, soPortugues: Boolean): Boolean = when {
    p.isEmpty() || ehAceno(p) -> false
    p.size == 1 -> p[0] in SOZINHAS || soPortugues && p[0].length > 2
    p.distinct().size == 1 -> false // "no, no, no"
    else -> soPortugues || p.count { it.length > 1 && it in COMUNS || TEM_ACENTO.containsMatchIn(it) } * 4 >= p.size
}
private fun semAcento(s: String) = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
/** O microfone pegou a voz dela? O eco repete as palavras NA ORDEM. Vale quando sete de cada dez palavras ouvidas estão em sequências de 3 ou mais que ela disse seguidas; repetir palavras soltas dela não é eco. (A ideia é do OpenUltron, Apache 2.0, reescrita.) */
fun ehEco(ouvido: String, dela: String): Boolean {
    val o = palavrasDaFala(ouvido).map { semAcento(it).take(5) }; val d = palavrasDaFala(dela).map { semAcento(it).take(5) }
    if (o.isEmpty() || o.size == 1 && o[0].length < 4) return false
    val minimo = minOf(3, o.size); val dentro = BooleanArray(o.size)
    for (i in o.indices) for (j in d.indices) { var k = 0; while (i + k < o.size && j + k < d.size && o[i + k] == d[j + k]) k++; if (k >= minimo) for (x in i until i + k) dentro[x] = true }
    return dentro.count { it } >= .7 * o.size
}

/** ESPERA: ainda não sei (a voz dela fica baixa). NADA: tosse, eco, "aham"; ela segue. PARE: quer silêncio. FALA: tem algo a dizer. */
enum class Juizo { ESPERA, NADA, PARE, FALA }
/**
 * Ele fez som com ela falando ou pensando. texto = o que se entendeu até agora, e emDia = todo o som já foi lido; ouvidoDasOrdens = o ouvido das ordens curtas reconheceu uma; mudo = há quantos ms parou; dela = o que ela disse por último.
 * pensando = ela ainda não abriu a boca: quem continua a frase pode dizer uma palavra só ("açúcar"), e não há voz dela para confundir.
 */
fun julgar(texto: String, ouvidoDasOrdens: Boolean, emDia: Boolean, mudo: Long, dela: String, pensando: Boolean, soPortugues: Boolean, /** ela mal abriu a boca: ele deve estar continuando a frase */ junto: Boolean = false): Juizo {
    val p = palavrasDaFala(texto); val calado = mudo >= 160; val ordem = ouvidoDasOrdens && (mudo >= 450 || !pensando && !junto) // o começo de uma frase comum pode soar como ordem
    if (p.size <= 3 && ordem || ehOrdemDeParar(texto) && (calado || p.size > 1)) return if (p.size <= 3 && ordem || !ehEco(texto, dela)) Juizo.PARE else Juizo.NADA
    val acabou = mudo >= 450 && emDia || mudo >= 2500
    if (p.isEmpty() || !pensando && ehEco(texto, dela) || ehAceno(p)) return if (acabou) Juizo.NADA else Juizo.ESPERA
    if (ehFala(p, soPortugues || pensando && p.any { TEM_ACENTO.containsMatchIn(it) || it in COMUNS }) && (p.size > 1 || calado)) return Juizo.FALA
    return if (acabou) Juizo.NADA else Juizo.ESPERA
}

/** Até onde ele ouviu: as frases ditas e, da que tocava, a parte que já tinha saído. */
fun ouvidoAte(ditas: List<String>, atual: String, tocou: Long, dura: Long): String {
    val w = atual.split(' ').filter { it.isNotEmpty() }; val n = if (dura <= 0) 0 else (w.size * tocou / dura).toInt().coerceIn(0, w.size)
    return (ditas + w.take(n).joinToString(" ")).filter { it.isNotBlank() }.joinToString(" ").let { if (it.length <= 400) it else "…" + it.takeLast(400) }
}

private val ABERTURA = Regex("^(?:(?:então|e|mas|olha|ó|rami|bom|ah),? )+"); private val CONDICAO = Regex("^(?:se|quando|enquanto|caso|depois que|assim que|já que|sobre|em relação) ")
/**
 * Quanto silêncio quer dizer "terminei" na conversa fluida, em ms. Menos que pacienciaDe, porque errar aqui custa pouco: enquanto ela não abriu a boca, quem continua a frase é ouvido, e a resposta à metade some.
 * As frases que ficam no ar continuam esperando.
 */
fun pacienciaFluida(texto: String): Long {
    val t = texto.trim(); val p = t.lowercase(PT).split(' ', '\n').map { it.replace(PONTAS_DA_PALAVRA, "") }.filter { it.isNotEmpty() }
    if (p.isEmpty()) return 2000
    if (p.size <= 2 && p.all { it in RESPOSTAS }) return 700
    if (t.endsWith(',') || t.endsWith("...") || t.endsWith('…') || t.endsWith(':') || p.last() in PENDENTES) return 3500
    if (t.endsWith('?')) return 600
    val miolo = t.lowercase(PT).replace(ABERTURA, ""); if (p.last() in AMBIGUAS || ',' !in miolo && CONDICAO.containsMatchIn(miolo)) return 1800
    return if (t.endsWith('.') || t.endsWith('!')) 750 else 1200
}
/**
 * A paciência conta também a fala até aqui. Quem já falou muito, ou já continuou depois de uma pausa (retomadas = pedaços desta fala que tinham ido e foram largados), está pensando em voz alta: nas duas falas
 * compridas dele de 01/01/2027, as pausas em que a fala foi cortada tinham uns 2 s, de 0,7 a 3,2. A fala curta não muda. Passar de 3,5 s esbarra nos prazos do servidor (src/rascunho.js).
 */
fun pacienciaDaFala(texto: String, retomadas: Int): Long {
    val n = palavrasDaFala(texto).size; val fechou = comPontoFinal(texto)
    return maxOf(pacienciaFluida(texto), if (n >= 40) (if (fechou) 2600 else 3000) else if (n >= 15) 2400 else 0, if (retomadas >= 2) (if (fechou) 2600 else 3500) else if (retomadas == 1) 2400 else 0)
}
/** O reconhecedor do notebook põe o ponto pelo tom: nas pausas dele no meio das falas compridas, só 4 de 26 tinham ponto. */
private fun comPontoFinal(t: String) = t.trim().let { (it.endsWith('.') || it.endsWith('?') || it.endsWith('!')) && !it.endsWith("...") }
/** Quanto silêncio pede o próximo envio desta fala, tendo ido [enviados]. null = só quando ela acabar. Cada envio jogado fora relê a conversa inteira e fica na memória do Hermes. */
fun esperaDoRascunho(texto: String, enviados: Int): Long? = if (enviados < 3) 180 else if (enviados < 5 && comPontoFinal(texto)) 1200 else null
/** Com a Resposta adiantada ligada: o começo de qualquer pausa já serve, com três palavras ou mais, e são no máximo três envios por fala. No teste de voz de 01/01/2027 foram 42 jogados fora em 32 respostas, e nenhum dos 20 mandados no meio da fala valeu. */
fun adiantaAgora(texto: String, enviados: Int): Boolean = enviados < 3 && pacienciaFluida(texto) < 3500 /* acaba em "e", "que", vírgula: vem mais */ && (palavrasDaFala(texto).size >= 3 || pareceInteira(texto))
private val DO_ACENO = ("nao ah oh eh hum hm entao bom bem ne rami ai ta viu cara nossa opa ei ja agora alo oi ola hello hey dia boa tarde noite tudo com voce me ouvindo vamos to estou so tava testando aqui a voz tchau ate mais logo amanha beleza blz show legal massa bacana entendi entendido saquei valeu obrigado obrigada brigado brigada " +
    "tranquilo certo ok okay perfeito aham uhum pois e que faz sentido sim funciona funcionou foi rapido mesmo provavelmente talvez acho pode ser deve ter sido vai ver era seja isso parece esta funcionando indo melhor ainda continua fazendo vendo olhando procurando pensando rodando trabalhando demorando nisso delegou pra para pro alguem um agente o como tem anda " +
    "terminou acabou conseguiu achou cade falta muito quanto demora demorar").split(" ").toSet()
/**
 * Com a Boca rápida e ela ocupada: o que ele diz ainda pode ser só um "tá fazendo?", um comentário ou a mesma pergunta de novo? Enquanto puder, nada é desfeito. A primeira palavra de fora desta lista já
 * diz que não. Quem decide mesmo, com a fala inteira, é o servidor (src/boca.js, soAcena): aqui só não se pode recusar o que ele aceitaria.
 */
fun podeSerAceno(texto: String, pergunta: String): Boolean {
    val p = palavrasDaFala(semAcento(texto)); val q = palavrasDaFala(semAcento(pergunta)).toSet()
    return p.isNotEmpty() && p.size <= 30 && p.all { it in DO_ACENO || it in q || it.all { c -> c == 'h' || c == 'a' || c == 'e' || c == 'k' } }
}
/** Vale mandar o rascunho com o texto assim? Só se parece inteiro. */
fun pareceInteira(texto: String) = pacienciaFluida(texto) <= 1200 && texto.any { it.isLetterOrDigit() }
/**
 * O rascunho ainda diz o que ele disse? vozNova = quanto ele falou depois de o rascunho sair, em ms. O reconhecedor muda uma palavra ou outra cada vez que relê o mesmo som, e a releitura não acerta mais que a primeira
 * (medido em 31/12/2026: "amanhã cedo" virou "amanhecido", "fases" virou "frases"): sem voz nova, e sem palavra a mais no fim, vale o que já foi.
 */
fun rascunhoVale(rascunho: String, agora: String, vozNova: Long): Boolean { val a = palavrasDaFala(rascunho); val b = palavrasDaFala(agora); return a == b || vozNova <= 120 && b.size <= a.size }
/** Depois de uma ordem de parar, o que sobrou no texto é pedido, ou só o resto da ordem ("Rami", "Hummy", "por favor")? */
fun sobrouPedido(t: String, soPortugues: Boolean): Boolean { val p = palavrasDaFala(t); return p.size > 3 && !ehOrdemDeParar(t) && ehFala(p, soPortugues) }
