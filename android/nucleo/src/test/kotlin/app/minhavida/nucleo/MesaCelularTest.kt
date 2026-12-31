package app.minhavida.nucleo

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneId

class MesaCelularTest {
    @Test fun `a frase principal sai sem marcas e o resto vem inteiro`() {
        assertEquals("Sexta, das 8h às 12h." to "", principalDe("Sexta, das 8h às 12h.")); assertEquals("Passos grandes gastam menos." to "Comparei os três.\n\n| a | b |\n|---|---|", principalDe("**Passos grandes gastam menos.** Comparei os três.\n\n| a | b |\n|---|---|"))
        assertEquals("Plano da semana" to "Texto.", principalDe("## Plano da semana\n\nTexto.")); assertEquals("" to "- um\n- dois", principalDe("- um\n- dois")); assertEquals("" to "", principalDe("[[arquivo:arq_00000000000000000001]]"))
        val (f, r) = principalDe("Está em **https://x.y e pronto. Agora** falta o resto da conta."); assertEquals("Está em https://x.y e pronto. Agora falta o resto da conta.", f); assertEquals("", r)
    }
    @Test fun `nada da resposta se perde entre a frase e o resto`() { for (t in listOf("Um começo de frase. Depois outra.\nLinha dois.\n\n- item", "Sem ponto final nesta linha\n\nOutro parágrafo.", "1. primeiro\n2. segundo")) { val (f, r) = principalDe(t); val tudo = (f + r).filter { it.isLetterOrDigit() }; assertEquals(t.filter { it.isLetterOrDigit() }, tudo) } }
    @Test fun `a tabela larga vira blocos, e a coluna curta e achada`() {
        val c = listOf("Jeito", "Gasto por tarefa", "Quando serve", "O que se perde"); val l = listOf(listOf("Passos grandes", "40 mil", "Trabalho longo, com o plano já fechado", "Menos paradas para você corrigir")); assertFalse(tabelaCabe(c, l, 342f)); assertEquals(1, colunaCurta(l, 4))
        assertTrue(tabelaCabe(listOf("Dia", "Mil tokens"), listOf(listOf("Segunda", "420")), 342f)); assertFalse(tabelaCabe(listOf("Dia", "Mil tokens"), listOf(listOf("Segunda", "420")), 120f)); assertEquals(-1, colunaCurta(listOf(listOf("a", "um texto bem comprido")), 2))
    }
    @Test fun `o dia e a hora`() { val z = ZoneId.of("America/Sao_Paulo"); val h = LocalDate.of(2026, 12, 31); 
        fun em(d: Int, hh: Int) = LocalDate.of(2026, 12, d).atTime(hh, 5).atZone(z).toInstant().toEpochMilli();
        assertEquals("13:05", quandoDaMesa(em(31, 13), h)); assertEquals("ontem, 09:05", quandoDaMesa(em(30, 9), h)); assertEquals("27/12, 09:05", quandoDaMesa(em(27, 9), h)) }
    @Test fun `o numero so conta o que ele ainda nao abriu e que nao veio num trabalho ja marcado`() { fun p(vararg x: Pair<String, Any?>) = pecaDaMesa(objeto("id" to "pc_x1234", "tipo" to "arquivo", "estado" to "pronta", "vista" to false, *x))!!
        assertTrue(contaComoNova(p())); assertFalse(contaComoNova(p("vista" to true))); assertFalse(contaComoNova(p("de" to objeto("id" to "ag_1")))); assertFalse(contaComoNova(p("conteudo" to objeto("mod" to "lembretes")))); assertFalse(contaComoNova(p("estado" to "fazendo"))); assertTrue(pecaDaMesa(objeto("id" to "pc_y1234"))!!.vista, "servidor antigo não manda: nada é novo") }
    @Test fun `a busca acha sem acento e em qualquer ordem`() { assertTrue(achaNaMesa("musica jogo", "Jogo: a Música da caverna")); assertFalse(achaNaMesa("musica casa", "Jogo: a Música da caverna")) }
}
