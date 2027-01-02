package app.minhavida.nucleo

import kotlin.test.*

class PortaUnicaTest {
    private fun ler(s: String) = falaDaPorta(lerJson(s).obj()!!)
    private val levada = """{"fala":"f_1","estado":"levada","texto":"e o castelo?","conversa":{"id":"a","titulo":"Jogo","nova":false,"modo":"smart"},"run_id":"run_1","opcoes":[{"id":"a","titulo":"Jogo"},{"id":"b","titulo":"Horta"}],"por":"carteiro","em":5}"""

    @Test fun levou() { val f = ler(levada)!!; assertEquals(Assunto("a", "Jogo"), f.conversa); assertEquals("run_1", f.run); assertEquals("Levei para Jogo", linhaDaPorta(f)); assertFalse(f.duvida) }
    @Test fun semCarteiroNaoDizQueLevou() = assertNull(linhaDaPorta(ler(levada.replace("carteiro", "reserva"))))
    @Test fun duvida() { val f = ler("""{"fala":"f_1","estado":"duvida","texto":"ficou caro demais, não acha não?","conversa":null,"run_id":null,"opcoes":[{"id":"b","titulo":"Horta"},{"id":"novo","titulo":"Assunto novo"}],"por":null}""")!!
        assertTrue(f.duvida); assertNull(f.conversa); assertEquals("", f.run); assertEquals("De qual assunto é “ficou caro demais, não…”?", linhaDaPorta(f)) }
    @Test fun espera() = assertEquals("Vai para Horta quando ela terminar", linhaDaPorta(ler(levada.replace("\"levada\"", "\"espera\"").replace("\"em\":5", "\"vai_para\":{\"id\":\"b\",\"titulo\":\"Horta\"}"))))
    @Test fun respostaTorta() { assertNull(ler("{}")); assertNull(ler("""{"fala":"f","estado":"levada","conversa":null}""")) }
    @Test fun lugares() {
        val outras = listOf(Assunto("a", "Jogo"), Assunto("b", "Horta"), Assunto("c", "Carreira"))
        assertEquals(listOf("b", ASSUNTO_NOVO, "c"), lugaresDaFala(ler(levada)!!, outras).map { it.id }, "nunca o lugar onde ela já está")
        assertFalse(lugaresDaFala(ler(levada.replace("\"nova\":false", "\"nova\":true"))!!, outras).any { it.id == ASSUNTO_NOVO }, "já nasceu nova")
    }
    @Test fun olhadas() {
        val o = Olhadas(2); assertFalse(o.deve("oi")); assertTrue(o.deve("e a horta")); assertFalse(o.deve("e a horta "), "o mesmo texto"); assertTrue(o.deve("e a horta?")); assertFalse(o.deve("e a horta? e o jogo"), "passou do limite")
        assertFalse(o.deve("")); assertTrue(o.deve("outra fala"), "mandou: a conta recomeça")
    }
}
