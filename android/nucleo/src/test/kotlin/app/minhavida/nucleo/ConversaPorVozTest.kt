package app.minhavida.nucleo

import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.*

class ConversaPorVozTest {
    /* ---------- som ---------- */
    private val sorte = Random(7)
    /** ms de som: ruído de fundo em db e, com fala, um tom grave que sobe e desce como sílabas (4 por segundo). */
    private fun som(ms: Int, fundo: Double = -65.0, fala: Double? = null): ByteArray {
        val n = ms * 16; val b = ByteArray(n * 2); val af = 10.0.pow(fundo / 20) * 1.7; val av = fala?.let { 10.0.pow(it / 20) * 1.41 } ?: 0.0
        for (i in 0 until n) { val s = i / 16000.0; val v = af * (sorte.nextDouble() * 2 - 1) + av * sin(2 * PI * 220 * s) * (.55 + .45 * sin(2 * PI * 4 * s)); val x = (v * 32767).toInt().coerceIn(-32768, 32767); b[i * 2] = x.toByte(); b[i * 2 + 1] = (x shr 8).toByte() }
        return b
    }
    private fun DetectorDeVoz.tudo(b: ByteArray): Int { var n = 0; for (i in b.indices step 3200) n += ouvir(b.copyOfRange(i, minOf(i + 3200, b.size))).size; return n / 32 }

    @Test fun silencioNaoMandaNada() { val d = DetectorDeVoz(); assertEquals(0, d.tudo(som(20_000))); assertFalse(d.falou); assertFalse(d.falando) }
    @Test fun aFalaVaiInteiraComBeiradaENadaMais() {
        val d = DetectorDeVoz(); d.tudo(som(3000)); val foi = d.tudo(som(2000, fala = -25.0) + som(5000))
        assertTrue(foi in 2600..3000, "2 s de fala, 0,4 antes e 0,5 depois: $foi ms"); assertTrue(d.falou); assertFalse(d.falando); assertTrue(d.mudoHa in 4700..5100, "${d.mudoHa}")
    }
    @Test fun falaBaixaTambemConta() { val d = DetectorDeVoz(); d.tudo(som(2000, -70.0)); d.tudo(som(1500, -70.0, fala = -42.0)); assertTrue(d.falou) }
    @Test fun cliqueDeTecladoNaoEVoz() { val d = DetectorDeVoz(); repeat(20) { d.tudo(som(280)); d.tudo(som(20, fala = -20.0)) }; assertFalse(d.falou) }
    @Test fun ventiladorViraOSilencioDoLugarEAFalaPorCimaConta() {
        val d = DetectorDeVoz(); d.tudo(som(6000, fundo = -42.0)); d.recomecar(); assertEquals(0, d.tudo(som(4000, fundo = -42.0)), "depois de se acostumar"); assertFalse(d.falou)
        d.tudo(som(1500, fundo = -42.0, fala = -24.0)); assertTrue(d.falou); d.tudo(som(1500, fundo = -42.0)); assertTrue(d.mudoHa > 1200, "volta ao silêncio: ${d.mudoHa}")
    }
    @Test fun falarSemPararNaoViraSilencio() { val d = DetectorDeVoz(); d.tudo(som(1000)); d.tudo(som(15_000, fala = -28.0)); assertTrue(d.falando); assertTrue(d.mudoHa < 200) }
    @Test fun oCelularRecebeOSilencioDepoisQueAFalaComeca() { val d = DetectorDeVoz(); d.comSilencio = true; assertEquals(0, d.tudo(som(3000))); val n = d.tudo(som(1000, fala = -25.0) + som(3000)); assertTrue(n in 4000..4500, "$n") }

    /* ---------- fim da vez ---------- */
    @Test fun fraseNoArEsperaMais() {
        for (t in listOf("Quero comprar café e", "Quero comprar café e.", "Me fala sobre o", "Coloca na lista arroz, feijão,", "É que eu tava pensando...", "cria uma tarefa para", "eu acho que")) assertTrue(pacienciaDe(t) >= 4000, t)
        for (t in listOf("Então eu queria que você", "Olha só isso.", "Fala aí", "eu também")) assertTrue(pacienciaDe(t) in 2300..3000, t)
        for (t in listOf("O que eu tenho hoje?", "Sim.", "pode", "tá bom", "Isso, manda", "Faz isso.")) assertTrue(pacienciaDe(t) <= 1200, t)
        assertTrue(pacienciaDe("Cria uma tarefa para amanhã.") in 1300..2000); assertTrue(pacienciaDe("cria uma tarefa para amanhã") in 1800..2500, "o reconhecedor do celular não põe ponto")
    }
    @Test fun terminaDepoisDaPacienciaENaoAntes() {
        val d = DetectorDeVoz(); val f = FimDaVez(); f.comecou(0); d.tudo(som(1000)); assertEquals(0f, f.espera(d, 1000), "ainda não disse nada")
        d.tudo(som(1500, fala = -25.0)); f.disse("Quero comprar café e", 2500); assertEquals(0f, f.espera(d, 2500))
        d.tudo(som(2500)); assertTrue(f.espera(d, 5000) in .5f..0.75f, "2,5 s parado no meio da frase não encerra: ${f.espera(d, 5000)}")
        d.tudo(som(1200, fala = -25.0)); f.disse("Quero comprar café e também açúcar.", 6300); assertEquals(0f, f.espera(d, 6300), "voltou a falar"); d.tudo(som(1800)); assertEquals(1f, f.espera(d, 8100))
    }
    @Test fun lugarBarulhentoTerminaQuandoAsPalavrasParam() { val d = DetectorDeVoz(); val f = FimDaVez(); f.comecou(0); d.tudo(som(2000, fala = -25.0)); f.disse("liga a luz", 2000); assertEquals(0f, f.espera(d, 4000)); assertTrue(d.falando); assertEquals(1f, f.espera(d, 7000)) }
    @Test fun barulhoSemPalavraNaoContaComoFala() { val d = DetectorDeVoz(); val f = FimDaVez(); f.comecou(0); d.tudo(som(11_000, fala = -30.0)); assertTrue(f.soBarulho(d, 11_000)); d.eraRuido(); assertFalse(d.falando); d.tudo(som(2000, fala = -30.0)); assertFalse(d.falando, "o mesmo barulho agora é o silêncio daqui") }
    @Test fun oQueJaEstavaDitoVaiSozinhoSeEleNaoDisserMaisNada() { val d = DetectorDeVoz(); val f = FimDaVez(); f.comecou(0, "Cria uma tarefa"); assertTrue(f.espera(d, 7000) < 1f); assertEquals(1f, f.espera(d, 10_500)) }

    /* ---------- frases ---------- */
    /** A resposta chega de n em n letras. Devolve cada frase com quantas letras já tinham chegado. */
    private fun chega(md: String, n: Int = 7): List<Pair<String, Int>> { val f = FrasesDaResposta(); val l = mutableListOf<Pair<String, Int>>(); var i = 0; while (i < md.length) { i = minOf(md.length, i + n); f.chegou(md.take(i)).forEach { l += it to i } }; f.chegou(md, true).forEach { l += it to md.length }; return l }
    private fun frases(md: String, n: Int = 7) = chega(md, n).map { it.first }

    @Test fun aPrimeiraFraseSaiAntesDoResto() {
        val md = "Você tem três coisas hoje. A primeira é o dentista, às quatro. Depois vem o mercado, e à noite tem aula de Inferência."
        val l = chega(md, 3); assertEquals("Você tem três coisas hoje.", l[0].first); assertTrue(l[0].second <= 31, "saiu com ${l[0].second} letras de ${md.length}"); assertEquals(3, l.size); assertEquals(md, l.joinToString(" ") { it.first })
    }
    @Test fun nadaRepeteNemSomeEmQualquerCorte() { val md = "Oi! Tudo certo por aqui. Quer que eu veja a agenda? Posso ver também as tarefas.\n\nÉ só dizer."; for (n in 1..40) assertEquals("Oi! Tudo certo por aqui. Quer que eu veja a agenda? Posso ver também as tarefas. É só dizer.", frases(md, n).joinToString(" "), "de $n em $n") }
    @Test fun naoCortaNumeroAbreviacaoNemItem() {
        for (n in 1..20) {
            assertEquals(listOf("Gastou R$ 1.250,50 no mercado."), frases("Gastou R$ 1.250,50 no mercado.", n)); assertEquals(listOf("O Dr. Silva atende às 15h."), frases("O Dr. Silva atende às 15h.", n))
            assertEquals("1, Arroz 2, Feijão", frases("1. Arroz\n2. Feijão", n).joinToString(" "))
        }
    }
    @Test fun semMarkdownMarcadorLinkCodigoNemEmoji() {
        val md = "## Pronto 🎉\n\nFiz o **gráfico** e o `resumo`:\n\n[[arquivo:arq_abcdefghij0123456789]]\n\nVeja em [este site](https://exemplo.com/a.b?c=1) ou https://exemplo.com/x. Está em ~/projetos/notas/plano.md.\n\n```python\nprint('oi. tudo bem?')\n```\n\n- um item\n- [x] feito\n\n| Dia | Aula |\n|---|---|\n| seg | Inferência |\n\nFim.\n[[titulo: Gráfico do mês]]"
        for (n in 1..60) {
            val t = frases(md, n).joinToString(" "); for (x in listOf("#", "*", "`", "[", "]", "arq_", "http", "exemplo.com", "print", "|", "🎉", "titulo", "Gráfico do mês", "~", "projetos")) assertFalse(x in t, "de $n em $n saiu «$x»: $t")
            for (x in listOf("Pronto", "Fiz o gráfico e o resumo", "Veja em este site", "plano.md", "O código está na tela.", "um item", "feito", "Dia, Aula", "seg, Inferência", "Fim.")) assertTrue(x in t, "de $n em $n faltou «$x»: $t")
        }
    }
    /** O servidor novo pede isto no fim de toda resposta; a voz lê a resposta enquanto ela chega, então vale em qualquer corte, também no começo apressado. */
    @Test fun asMarcasDaMesaNuncaSaoFaladas() {
        val fala = "Está pronta a prancha. Quer ver agora?"
        for (fim in listOf(" [[assunto: Chefe da segunda fase]]", "\n\n[[destaque: arq_abcdefghij0123456789 | frente: Jogo | nome: Prancha 2 | diz: Ficou pronta. Veja! | quer: Dizer se aprova]]\n[[assunto: Prancha do jogo]]\n[[titulo: Jogo]]", "\n[[assunto: Dr. Silva. Consulta]]\n"))
            for (n in 1..fim.length + 1) assertEquals(fala, frases(fala + fim, n).joinToString(" "), "de $n em $n")
        val f = FrasesDaResposta(); val tudo = "Pronto [[assunto: Café, açúcar. E mais]]"; assertEquals("Pronto", (1..tudo.length).flatMap { f.chegou(tudo.take(it), it == tudo.length, cedo = true) }.joinToString(" "))
    }
    @Test fun passoSemPontoFinalSaiQuandoElaUsaUmaFerramenta() { val f = FrasesDaResposta(); assertEquals(emptyList(), f.chegou("Vou olhar a sua agenda")); assertEquals(listOf("Vou olhar a sua agenda"), f.chegou("Vou olhar a sua agenda\n")); assertEquals(listOf("Você tem duas aulas."), f.chegou("Vou olhar a sua agenda\n\nVocê tem duas aulas.", true)) }
    @Test fun textoArrumadoPeloServidorNaoRepete() {
        val f = FrasesDaResposta(); assertEquals(listOf("Vou ver."), f.chegou("Vou ver. Depois te")); assertEquals(listOf("Depois te conto."), f.chegou("Vou ver.  Depois te conto.", true).map { it.trim() })
        val g = FrasesDaResposta(); g.chegou("Achei duas aulas hoje. A prim"); assertEquals(listOf("A primeira é às sete."), g.chegou("Vou olhar.\n\nAchei duas aulas hoje. A primeira é às sete.", true))
    }
    @Test fun oQueJaEstavaNaTelaNaoELido() { val f = FrasesDaResposta(); f.pular("Uma frase antiga. Outra no me"); assertEquals(listOf("io. Nova."), f.chegou("Uma frase antiga. Outra no meio. Nova.", true)) }
    @Test fun fraseCompridaSemPontoNaoTravaAVoz() { val md = "Olha, " + "tem uma coisa aqui, ".repeat(40) + "e acabou."; assertTrue(frasesFaladas(md).all { it.length <= 260 }) }

    @Test fun oAvisoDeEsperaSoDizOQueORegistroMostra() {
        assertEquals("Só um instante.", fraseDeEspera(emptyList(), 0)); assertEquals("Ainda estou nisso.", fraseDeEspera(emptyList(), 1))
        val e = BlocoConversa.Etapa("a", "terminal", "minha_vida.py agenda", "python3 ~/.hermes/hub/minha_vida.py agenda --de x"); assertEquals("Estou consultando a agenda.", fraseDeEspera(listOf(e), 0))
        assertEquals("Estou vendo isso.", fraseDeEspera(listOf(e.copy(comando = "ls /tmp", previa = "ls /tmp")), 0)); assertEquals("Ainda estou nisso.", fraseDeEspera(listOf(e.copy(comando = "ls /tmp", previa = "ls /tmp")), 1)); assertEquals("Só um instante.", fraseDeEspera(listOf(e.copy(fim = 9)), 0))
    }
}
