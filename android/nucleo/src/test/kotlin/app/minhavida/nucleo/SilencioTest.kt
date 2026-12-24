package app.minhavida.nucleo

import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.*

class SilencioTest {
    private val sp = ZoneId.of("America/Sao_Paulo")
    private fun em(dia: Int, h: Int, m: Int, s: Int = 0) = ZonedDateTime.of(2026, 12, dia, h, m, s, 0, sp).toInstant().toEpochMilli()

    @Test fun valeUmaHoraEAcabaSozinho() {
        val t = em(24, 14, 42, 10); val s = Silencio.umaHora(t)
        assertEquals(em(24, 15, 42, 10), s.ate)
        assertTrue(s.vale(t)); assertTrue(s.vale(s.ate - 1)); assertFalse(s.vale(s.ate)); assertFalse(s.vale(s.ate + 1))
        assertEquals("Em silêncio até 15:42", s.texto(t, sp)); assertEquals("Em silêncio até 15:42", s.texto(s.ate - 1, sp)); assertNull(s.texto(s.ate, sp))
    }
    @Test fun passandoDaMeiaNoite() {
        val s = Silencio.umaHora(em(24, 23, 20))
        assertEquals("Em silêncio até 00:20 de amanhã", s.texto(em(24, 23, 20), sp)); assertEquals("Em silêncio até 00:20 de amanhã", s.texto(em(24, 23, 59, 59), sp))
        assertEquals("Em silêncio até 00:20", s.texto(em(25, 0, 0), sp)); assertTrue(s.vale(em(25, 0, 19, 59))); assertFalse(s.vale(em(25, 0, 20))); assertNull(s.texto(em(25, 0, 20), sp))
        // termina exatamente à meia-noite, e na virada do ano
        assertEquals("Em silêncio até 00:00 de amanhã", Silencio.umaHora(em(24, 23, 0)).texto(em(24, 23, 0), sp)); assertEquals("Em silêncio até 00:30 de amanhã", Silencio.umaHora(em(31, 23, 30)).texto(em(31, 23, 30), sp))
    }
    @Test fun semSilencioNaoCalaNada() { val s = Silencio(); assertFalse(s.vale(em(24, 10, 0))); assertNull(s.texto(em(24, 10, 0), sp)); assertFalse(s.cala(em(24, 10, 0), em(24, 10, 0))); assertEquals(s, s.encerrar(em(24, 10, 0))) }
    @Test fun aQueChegouDuranteContinuaCaladaDepois() {
        val s = Silencio.umaHora(em(24, 14, 0))
        assertTrue(s.cala(em(24, 14, 30))); assertTrue(s.cala(em(24, 14, 30), em(24, 13, 59)), "pronta antes, entregue durante")
        assertTrue(s.cala(em(24, 15, 5), em(24, 14, 59)), "pronta durante, entregue depois"); assertFalse(s.cala(em(24, 15, 5), em(24, 15, 0))); assertFalse(s.cala(em(24, 15, 5), em(24, 13, 59))); assertFalse(s.cala(em(24, 15, 5)))
    }
    @Test fun voltarAAvisar() {
        val s = Silencio.umaHora(em(24, 14, 0)).encerrar(em(24, 14, 10))
        assertFalse(s.vale(em(24, 14, 10))); assertNull(s.texto(em(24, 14, 10), sp)); assertFalse(s.cala(em(24, 14, 11), em(24, 14, 11)))
        assertTrue(s.cala(em(24, 14, 11), em(24, 14, 9)), "a que chegou no silêncio não volta"); assertEquals(s, s.encerrar(em(24, 14, 20)))
    }
    @Test fun relogioAtrasadoNaoEsticaOSilencio() { val s = Silencio.umaHora(em(24, 14, 0)); assertTrue(s.vale(em(24, 13, 59, 30))); assertFalse(s.vale(em(24, 13, 30))); assertFalse(s.vale(em(23, 14, 30))) }
}
