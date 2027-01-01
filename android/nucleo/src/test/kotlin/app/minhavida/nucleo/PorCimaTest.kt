package app.minhavida.nucleo

import kotlin.test.*

/** As regras da conversa fluida. As listas são o que o reconhecedor do notebook escreveu de verdade, em 31/12/2026, para tosses, portas e risos gravados (ESC-50) e para fala sintética de quatro vozes. */
class PorCimaTest {
    private val barulhos = listOf("Alright.", "EX", "Good, good, good, good, good.", "Ha", "Ha ha", "Ha ha ha", "Ha ha ha ha.", "Ha ha ha!", "Ha ha ha.", "Ha ha.", "Ha ho ho!", "Hay", "Heh.", "Hey", "I can't", "Mm-mm.", "No", "No!", "Oh", "Oh my god.", "Oh.", "Okay.", "Thank you.", "W", "What", "What?", "Whew.", "Who")
    private val pedidos = listOf("Não, eu quero saber de outra coisa.", "Não, eu quero saber de outra coisa.", "Não, eu quero saber de outra coisa.", "Não, eu quero saber de outra coisa.", "Muda de assunto.", "Muda de assunto.", "Muda de assunto.", "Muda de assunto.", "E amanhã, baixo veio.", "E amanhã vai chover?", "E amanhã, vai chover.", "E amanhã, vai chover.", "Lumi, que horas são?", "Ame, que horas são?", "Rami, que horas são?", "A minha que hora são.", "Isso eu já sei.", "Isso eu já sei.", "Isso eu já sei.", "Isso eu já sei.", "Fala mais devagar.", "Fala mais devagar.", "Fala mais devagar.", "Far nice the vagar.", "Falta um pouco.", "Volta um pouco.", "Voto um pouco.", "Falta um pouco.", "Mas e o preço?", "Mas e o preço?", "Mas se o preço", "Mas eu preço.", "Quem te disse isso?", "Quem te disse isso?", "Quem te disse isso?", "Quem te disse isso?", "Deixe isso para depois.", "Deixe isso para depois.", "Deixe isso pra depois.", "Deixa isso para depois.")
    private val acenos = listOf("Ah c'est.", "Ah tá.", "Beleza.", "Big go.", "Cet or", "Entende.", "Entendi.", "Legal.", "Liliao.", "Oh", "Oh.", "Oun.", "Reagia.", "Right.", "Same.", "Set.", "Seto.", "Tá certo.", "Um", "Yeah, time.", "А та.", "Син")
    private val dela = "Você tem três tarefas hoje. A mais chata eu deixei por último. Quer começar pela primeira?"
    private fun fim(t: String, ordem: Boolean = false, pensando: Boolean = false, soPt: Boolean = false) = julgar(t, ordem, true, 600, dela, pensando, soPt)

    @Test fun tosseNaoParaNemDesfaz() { for (t in barulhos + "") for (pensando in listOf(false, true)) assertEquals(Juizo.NADA, fim(t, pensando = pensando), "«$t» pensando=$pensando") }
    @Test fun concordarNaoPara() { val param = acenos.filter { fim(it) != Juizo.NADA }; assertEquals(emptyList(), param) }
    @Test fun pedidoPorCimaPara() { val seguiu = pedidos.filter { fim(it) != Juizo.FALA }; assertTrue(seguiu.size <= 1, "de ${pedidos.size}, não parou em $seguiu") }
    @Test fun ordemCurtaCala() {
        for (t in listOf("Para.", "Chega!", "Para, Rami.", "Espera aí", "Rami, para", "Pode parar.", "Cala a boca.", "Não, espera.", "Calma aí")) assertEquals(Juizo.PARE, fim(t), t)
        for (t in listOf("Show them.", "Oh", "")) assertEquals(Juizo.PARE, fim(t, ordem = true), "o ouvido das ordens decide: «$t»")
        assertEquals(Juizo.FALA, fim("Para amanhã eu quero outra coisa.")); assertEquals(Juizo.FALA, fim("Espera, me fala do tempo primeiro.", ordem = true), "tem pedido junto"); assertEquals(Juizo.FALA, fim("Chega de pão para mim."))
    }
    /** O ouvido das ordens tem lista fechada, e o começo de uma frase comum pode soar como uma delas ("a primeira fase", "no fim ele cai", na bancada de 01/01/2027). */
    @Test fun comecoDeFraseNaoEOrdemEnquantoElaPensa() {
        for (t in listOf("", "A primeira", "No fim ele")) assertNotEquals(Juizo.PARE, julgar(t, true, false, 0, "", true, false), "«$t»: ele ainda está falando")
        assertEquals(Juizo.PARE, julgar("Oh.", true, true, 600, "", true, false), "disse e calou: é ordem"); assertEquals(Juizo.PARE, julgar("Chega, Rami", false, true, 0, "", true, false)); assertEquals(Juizo.PARE, julgar("Não", true, false, 0, dela, false, false), "com ela falando, cala já")
    }
    @Test fun ecoDelaNaoPara() {
        for (t in listOf("a mais chata eu deixei", "tarefas hoje a mais chata", "Quer começar pela primeira?", "três tarefas hoje. a mais chata eu dexei por")) assertEquals(Juizo.NADA, fim(t), t)
        for (t in listOf("Quer começar pela segunda tarefa hoje não", "Qual é a mais chata?", "Não, a primeira não.")) assertEquals(Juizo.FALA, fim(t), t)
    }
    @Test fun esperaAntesDeDecidir() {
        assertEquals(Juizo.ESPERA, julgar("", false, false, 600, dela, false, false), "o som ainda não foi lido"); assertEquals(Juizo.ESPERA, julgar("Para", false, true, 0, dela, false, false), "pode ser «para amanhã»"); assertEquals(Juizo.FALA, julgar("Para amanhã eu", false, false, 0, dela, false, false), "palavra de verdade não espera ele acabar")
        assertEquals(Juizo.NADA, julgar("", false, false, 2600, dela, false, false), "ninguém respondeu: não fica na dúvida para sempre")
    }
    @Test fun enquantoElaPensaUmaPalavraContinuaAFrase() { for (t in listOf("açúcar", "e pão", "amanhã cedo", "de manhã.")) assertEquals(Juizo.FALA, fim(t, pensando = true), t); for (t in listOf("aham", "tá", "ok")) assertEquals(Juizo.NADA, fim(t, pensando = true), t); assertEquals(Juizo.FALA, fim("banana", pensando = true, soPt = true)) }

    @Test fun ecoAprendeOVolumeESolta() {
        val e = EcoDela(); assertEquals(-90.0, e.piso(0)); e.ouviu(List(5) { -40.0 }, true, false, 0); assertTrue(e.piso(0) < -30, "ainda não aprendeu: um palpite, nunca surda"); repeat(20) { e.ouviu(List(5) { -40.0 }, true, false, 100L * it) }
        assertEquals(-31.0, e.piso(2000), .1); repeat(3) { e.ouviu(List(5) { -15.0 }, true, false, 2100) }; assertEquals(-31.0, e.piso(2200), .1, "a voz dele não vira eco nos primeiros 0,3 s"); e.ouviu(List(5) { -15.0 }, true, true, 2300); assertEquals(-31.0, e.piso(2300), .1)
        e.ouviu(listOf(), false, false, 3000); assertEquals(-31.0, e.piso(3200), .1, "o rabo do eco"); assertEquals(-90.0, e.piso(3500), "calada, o ouvido volta ao normal"); e.ouviu(listOf(-60.0), true, false, 4000); assertEquals(-31.0, e.piso(4000), .1, "lembra na frase seguinte")
    }
    @Test fun pacienciaPeloSentido() {
        for (t in listOf("Que horas são?", "Sim.", "Me lembra de comprar café.", "Quanto eu gastei no mercado este mês?")) { assertTrue(pacienciaFluida(t) <= 750, t); assertTrue(pareceInteira(t), t) }
        for (t in listOf("Eu queria que você", "Se eu sair do trabalho às seis", "Então, sobre aquele projeto", "Quando eu chegar em casa", "Olha isso", "Quanto eu gastei com mercado e", "Marca uma reunião com o professor na", "café,", "Eu acho que...")) { assertTrue(pacienciaFluida(t) >= 1800, t); assertFalse(pareceInteira(t), t) }
        for (t in listOf("Se eu sair às seis, dá tempo?", "Me lembra de levar o carro", "Que cor combina com azul")) assertTrue(pacienciaFluida(t) <= 1200, t); assertFalse(pareceInteira("...")); assertFalse(pareceInteira(""))
    }
    @Test fun quemPensaEmVozAltaGanhaTempo() {
        val curtas = listOf("Que horas são?", "Sim.", "Me lembra de comprar café.", "Me lembra de levar o carro", "Me conta em quatro frases como as abelhas fazem mel")
        for (t in curtas) { assertEquals(pacienciaFluida(t), pacienciaDaFala(t, 0), "a fala curta não espera mais: $t"); assertTrue(pacienciaDaFala(t, 1) >= 2400, t); assertTrue(pacienciaDaFala(t, 2) >= 2600, t) }; assertEquals(3500, pacienciaDaFala("Me lembra de levar o carro", 2))
        val media = "Eu testei o jogo do dragão ontem de noite e achei a primeira fase muito mais bonita"; assertTrue(pacienciaDaFala(media, 0) >= 2400); assertTrue(pacienciaDaFala("$media.", 0) >= 2400, "frase com ponto também continua")
        assertTrue(pacienciaDaFala(List(4) { media }.joinToString(". "), 0) >= 3000); assertTrue(pacienciaDaFala("$media e", 0) >= 3500, "a frase no ar continua mandando")
        for (n in 0..9) assertTrue(pacienciaDaFala(List(9) { media }.joinToString(" "), n) <= 3500, "o servidor larga o rascunho em 6 s, e a ação dela espera 1,7 s")
    }
    @Test fun naFalaCompridaOPontoFinalAdiantaOFim() {
        val t = List(4) { "Eu testei o jogo do dragão ontem de noite e achei a primeira fase muito mais bonita" }.joinToString(" "); for (n in listOf(0, 2, 5)) { assertEquals(2600, pacienciaDaFala("$t.", n)); assertEquals(2600, pacienciaDaFala("$t?", n)) }; assertEquals(3500, pacienciaDaFala(t, 2))
        for (n in 0..2) assertEquals(180L, esperaDoRascunho(t, n), "os três primeiros saem logo"); for (n in 3..4) { assertNull(esperaDoRascunho(t, n), "sem ponto, só no fim"); assertEquals(1200L, esperaDoRascunho("$t.", n)) }; assertNull(esperaDoRascunho("$t.", 5), "teto")
    }
    @Test fun falaOPrimeiroPedacoQueDer() {
        fun primeiro(t: String) = FrasesDaResposta().chegou(t, cedo = true)
        assertEquals(listOf("Tudo ótimo por aqui,"), primeiro("Tudo ótimo por aqui, e v")); assertEquals(listOf("Acho que sim."), primeiro("Acho que sim."), "não espera a letra seguinte"); assertEquals(emptyList(), primeiro("Acho que sim"))
        for (t in listOf("Sim, ", "Oi, Artur, ", "São 2.", "Custa R$ 2,", "O Dr.", "[[mar", "- item, ", "**Olha só isso aqui, ", "1. Primeiro item, ")) assertEquals(emptyList(), primeiro(t), t)
        val f = FrasesDaResposta(); val l = "Tudo ótimo por aqui, e você, chefe? Dormiu bem?".let { t -> var disse = false; t.indices.flatMap { f.chegou(t.take(it + 1), cedo = !disse).also { x -> if (x.isNotEmpty()) disse = true } } + f.chegou(t, true) }; assertEquals("Tudo ótimo por aqui, e você, chefe? Dormiu bem?", l.joinToString(" "), "nada se perde nem repete")
        assertEquals(emptyList(), FrasesDaResposta().chegou("Tudo ótimo por aqui, e v"), "só no começo da resposta")
    }
    @Test fun ateOndeEleOuviu() { assertEquals("Oi. Você tem", ouvidoAte(listOf("Oi."), "Você tem três tarefas", 500, 1000)); assertEquals("", ouvidoAte(emptyList(), "Você tem três", 0, 1000)); assertEquals("Oi.", ouvidoAte(listOf("Oi."), "", 10, 0)); assertTrue(ouvidoAte(List(100) { "palavra comprida" }, "x", 0, 1).length <= 401) }
    @Test fun sinalSoQuandoPassaDoNormal() { assertEquals(4000, esperaDoSinal(0, false)); assertEquals(7000, esperaDoSinal(0, true)); assertTrue(esperaDoSinal(1, false) > 10_000); assertNotEquals(sinalDeEspera(emptyList(), 0, 0), sinalDeEspera(emptyList(), 0, 1)) }
    @Test fun `o texto esta em dia assim que a pausa foi lida, mesmo com o pedido do fim ja a caminho`() {
        val f = FilaDitado(8000) { "x" }; f.por(ByteArray(16_000), 16_000); assertFalse(f.emDia); f.empurrar(); val a = f.proximo()!!; assertFalse(f.emDia, "ainda não voltou")
        f.por(ByteArray(3200), 3200); f.parou(); f.respondeu(a, 8000, 0, emptyList(), "que horas são"); assertNotNull(f.proximo(), "o do fim sai na hora"); assertTrue(f.emDia)
    }
    @Test fun rascunhoValeSeEleNaoDisseMaisNada() {
        assertTrue(rascunhoVale("Me conta em quatro fases", "Me conta em quatro frases.", 40)); assertTrue(rascunhoVale("Que horas são?", "que horas são", 900), "igual é igual")
        assertFalse(rascunhoVale("Me lembra de comprar café", "Me lembra de comprar café e açúcar", 0), "apareceu palavra no fim"); assertFalse(rascunhoVale("Marca para terça", "Marca para quarta", 600), "ele falou de novo: pode ter corrigido")
    }
    @Test fun restoDaOrdemNaoEPedido() { for (t in listOf("Chega, Hummy.", "Hummy", "Part of me.", "Para, por favor", "")) assertFalse(sobrouPedido(t, false), t); for (t in listOf("Chega, me fala de outra coisa.", "Espera, qual é a capital da Argentina?")) assertTrue(sobrouPedido(t, false), t) }
}
