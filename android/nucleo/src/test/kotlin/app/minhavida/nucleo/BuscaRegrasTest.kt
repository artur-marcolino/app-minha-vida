package app.minhavida.nucleo

import java.time.LocalDate
import kotlin.test.*

class BuscaRegrasTest {
    private val hoje = LocalDate.parse("2026-12-22")
    private fun titulos(f: BuscaRegras.Fontes, q: String) = BuscaRegras.achar(BuscaRegras.indice(f, hoje), q).values.flatten().map { it.titulo }

    @Test fun achaTudoQueOWebAcha() {
        for (c in casos("busca")) {
            assertEquals(c.txt("n"), norm(c.txt("t")))
            val achou = BuscaRegras.achar(BuscaRegras.indice(BuscaRegras.Fontes(tarefas = listOf(objeto("id" to "a", "title" to c.txt("t")))), hoje), c.txt("q")).isNotEmpty()
            assertEquals(c.sim("r"), achou, c.toString())
        }
    }
    @Test fun palavrasForaDeOrdemENomeAntesDoTexto() {
        val f = BuscaRegras.Fontes(notas = listOf(objeto("id" to "1", "title" to "Compras", "body" to "lista do mercado", "updated" to 9), objeto("id" to "2", "title" to "Lista do mercado", "updated" to 1), objeto("id" to "3", "title" to "Outra")))
        assertEquals(listOf("Lista do mercado", "Compras"), titulos(f, "MERCADO lista")); assertEquals(emptyList(), titulos(f, "  "))
    }
    @Test fun compromissoFuturoPrimeiroEUmaVezPorEvento() {
        val g = (24..26).map { Evento("g:v:2026-12-$it", "Aula fora", "2026-12-$it", google = true, gid = "v") }
        val f = BuscaRegras.Fontes(eventos = listOf(Evento("a", "Aula velha", "2026-12-01"), Evento("b", "Aula de ontem", "2026-12-21"), Evento("c", "Aula nova", "2027-01-02")) + g)
        val r = BuscaRegras.achar(BuscaRegras.indice(f, hoje), "aula").values.flatten()
        assertEquals(listOf("evento:g:v:2026-12-24", "evento:c", "evento:b", "evento:a"), r.map { it.arg })
        assertEquals("2 jan 2027", r[1].detalhe); assertEquals("ontem", r[2].detalhe)
    }
    @Test fun argsDeCadaArea() {
        val o = objeto("id" to "7", "title" to "zeta", "name" to "zeta", "desc" to "zeta", "amount" to 38.9, "date" to "2026-12-21", "day" to 10, "deck" to "7", "f" to "**zeta** {{c1::um::dica}}", "due" to "")
        val l = listOf(o); val f = BuscaRegras.Fontes(l, emptyList(), l, emptyList(), l, l, l, l, l)
        val r = BuscaRegras.achar(BuscaRegras.indice(f, hoje), "zeta").values.flatten()
        assertEquals(listOf("7", "nota:7", "tx:7", "conta:7", "habito:7", "baralho:7", "baralho:7"), r.map { it.arg })
        assertEquals("zeta um", r.last().titulo); assertTrue("38,90" in r[2].detalhe && "ontem" in r[2].detalhe)
        assertEquals("ontem", BuscaRegras.achar(BuscaRegras.indice(f, hoje, true), "zeta")[BuscaRegras.Tipo.LANCAMENTO]!![0].detalhe)
    }
    @Test fun recentes() {
        assertEquals(listOf("Pão", "luz"), BuscaRegras.comRecente(listOf("luz", "pao"), "  Pão ")); assertEquals(listOf("luz"), BuscaRegras.comRecente(listOf("luz"), "R$ 1.200,50"))
        assertEquals(listOf("luz"), BuscaRegras.comRecente(listOf("luz"), "a")); assertEquals(8, BuscaRegras.comRecente((1..8).map { "busca $it" }, "nova").size)
    }
}
