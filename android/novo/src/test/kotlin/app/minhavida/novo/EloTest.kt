package app.minhavida.novo

import app.minhavida.novo.chat.Elo
import org.junit.Assert.*
import org.junit.Test

/** Digitar depressa com o app ocupado: o rascunho atrasado não pode passar por cima do que já está na caixa. */
class EloTest {
    @Test fun ecoAtrasadoNaoApagaLetra() { val e = Elo(""); e.daCaixa("M"); assertFalse(e.muda("M", "Ma")) }
    @Test fun rascunhoVazioNaoApagaAPrimeiraLetra() = assertFalse(Elo("").muda("", "M"))
    @Test fun ditadoEntraNaCaixa() { val e = Elo("oi"); assertTrue(e.muda("oi, tudo bem", "oi")) }
    @Test fun erroDevolveOTextoACaixaVazia() { val e = Elo(""); e.daCaixa("oi"); e.daCaixa(""); assertTrue(e.muda("oi", "")) }
    @Test fun mandarEsvazia() { val e = Elo(""); e.daCaixa("oi"); assertTrue(e.muda("", "oi")) }
}
