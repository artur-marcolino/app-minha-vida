package app.minhavida.nucleo

import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.*

class SilencioTest {
    private val sp = ZoneId.of("America/Sao_Paulo")
    private fun em(h: Int, m: Int, s: Int = 0, dia: Int = 24) = LocalDateTime.of(2026, 12, dia, h, m, s).atZone(sp).toInstant().toEpochMilli()

    @Test fun valeUmaHoraEAcabaSozinho() {
        val s = Silencio.porUmaHora(em(14, 40, 30))
        assertTrue(s.vale(em(14, 40, 30))); assertTrue(s.vale(em(15, 40, 29))); assertFalse(s.vale(em(15, 40, 30))); assertFalse(s.vale(em(18, 0)))
        assertEquals("15:40", s.fim(sp)); assertEquals("Mensagens silenciadas até 15:40", s.texto(sp))
    }
    @Test fun passaDaMeiaNoite() {
        val s = Silencio.porUmaHora(em(23, 20))
        assertEquals(em(0, 20, dia = 25), s.ate); assertEquals("Mensagens silenciadas até 00:20", s.texto(sp))
        assertTrue(s.vale(em(23, 59, 59))); assertTrue(s.vale(em(0, 0, dia = 25))); assertTrue(s.vale(em(0, 19, 59, 25))); assertFalse(s.vale(em(0, 20, dia = 25)))
        assertEquals("00:00", Silencio.porUmaHora(em(23, 0)).fim(sp))
    }
    @Test fun semSilencioTudoAvisa() { val s = Silencio(); assertFalse(s.vale(em(12, 0))); assertFalse(s.cala(em(12, 0))); assertEquals(s, s.encerrar(em(12, 0))) }
    @Test fun voltarAAvisar() {
        val s = Silencio.porUmaHora(em(14, 0)).encerrar(em(14, 10))
        assertFalse(s.vale(em(14, 10))); assertFalse(s.cala(em(14, 11)))
        assertTrue(s.cala(em(14, 11), mensagem = em(14, 9)), "a que chegou durante não avisa depois")
        assertEquals(s, s.encerrar(em(14, 30))) // tocar de novo não muda nada
    }
    @Test fun aMensagemQueTerminouNoSilencioNaoAvisaDepois() {
        val s = Silencio.porUmaHora(em(14, 0))
        assertTrue(s.cala(em(14, 30), mensagem = em(13, 59)), "no silêncio nada avisa, nem a que terminou antes")
        assertTrue(s.cala(em(15, 1), mensagem = em(14, 59, 59))); assertTrue(s.cala(em(20, 0), mensagem = em(14, 0)))
        assertFalse(s.cala(em(15, 1), mensagem = em(15, 0))); assertFalse(s.cala(em(15, 1), mensagem = em(13, 59)))
    }
    @Test fun relogioMexido() {
        val s = Silencio.porUmaHora(em(14, 0))
        assertTrue(s.vale(em(13, 59, 50)), "acerto de segundos"); assertFalse(s.vale(em(12, 0)), "duas horas para trás: não cala por três horas"); assertFalse(s.vale(em(16, 0)))
    }
    @Test fun horaNoRelogioDaqui() {
        val agora = em(15, 5)
        assertEquals(em(15, 4), horaDaqui(agora, em = em(12, 0), agoraLa = em(12, 1)), "o daqui está três horas adiantado")
        assertEquals(agora, horaDaqui(agora, 0, em(12, 0))); assertEquals(agora, horaDaqui(agora, em(12, 0), 0)); assertEquals(agora, horaDaqui(agora, em(12, 2), em(12, 1)))
    }
}
