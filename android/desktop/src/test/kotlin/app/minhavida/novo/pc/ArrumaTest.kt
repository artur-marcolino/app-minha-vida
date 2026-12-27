package app.minhavida.novo.pc

import kotlin.test.*

/** As contas da mesa do computador, nas três larguras de prototipo/pc/ESPEC.md. */
class ArrumaTest {
    private val conversa = 440f

    @Test fun `1100 comeca recolhido e mostra uma conversa so`() {
        assertTrue(menuRecolhe(1100f, null, false)); val livre = 1100f - TRILHO
        assertEquals(listOf(2), cabem(livre, List(3) { 560f }, listOf(2, 0, 1)))
        assertEquals(listOf(0, 2), cabem(livre, List(3) { conversa }, listOf(2, 0, 1)))
    }
    @Test fun `1920 mostra tres conversas com o menu aberto`() {
        assertFalse(menuRecolhe(1920f, null, false)); val livre = 1920f - larguraDoMenu(1920f)
        assertEquals(listOf(0, 1, 2), cabem(livre, List(5) { conversa }, listOf(0, 1, 2, 3, 4)))
        assertEquals(listOf(546.7f, 546.7f, 546.7f), larguras(livre, List(3) { conversa }, List(3) { 1f }).map { Math.round(it * 10) / 10f })
    }
    @Test fun `3440 mostra seis e o menu cresce`() {
        assertEquals(300f, larguraDoMenu(3440f)); assertEquals(6, cabem(3440f - 300f, List(6) { conversa }, List(6) { it }).size)
    }
    @Test fun `a em uso aparece sempre, mesmo sem caber`() = assertEquals(listOf(3), cabem(300f, List(4) { conversa }, listOf(3, 0, 1, 2)))
    @Test fun `as que aparecem ficam na ordem da tela, nao na de uso`() = assertEquals(listOf(1, 3), cabem(900f, List(4) { conversa }, listOf(3, 1, 0, 2)))

    @Test fun `o Controle recolhe o menu grande abaixo de 2300 e a escolha dele vence`() {
        assertTrue(menuRecolhe(1920f, null, true)); assertFalse(menuRecolhe(2400f, null, true))
        assertFalse(menuRecolhe(1100f, false, false)); assertTrue(menuRecolhe(3440f, true, false))
    }
    @Test fun `ninguem fica abaixo do minimo e a soma fecha`() {
        val l = larguras(1640f, List(3) { conversa }, listOf(5f, 1f, 1f))
        assertEquals(conversa, l[1]); assertEquals(conversa, l[2]); assertEquals(1640f, l.sum(), .01f)
    }
    @Test fun `cada coluna respeita o seu minimo`() {
        val l = larguras(1400f, listOf(760f, 440f), listOf(1f, 1f)); assertEquals(760f, l[0], .01f); assertEquals(640f, l[1], .01f)
    }
    @Test fun `sem espaco para os minimos, divide por igual`() = assertEquals(listOf(300f, 300f), larguras(600f, listOf(760f, 440f), listOf(3f, 1f)))

    @Test fun `puxar mexe so nas duas vizinhas e para no minimo`() {
        val l = listOf(600f, 600f, 600f); val m = List(3) { conversa }
        assertEquals(listOf(650f, 550f, 600f), puxar(l, m, 0, 50f)); assertEquals(listOf(760f, 440f, 600f), puxar(l, m, 0, 900f)); assertEquals(listOf(600f, 440f, 760f), puxar(l, m, 1, -900f))
    }
    @Test fun `o painel passa por cima quando o centro ficaria apertado`() {
        assertFalse(painelSolto(1100f - TRILHO - 400f, conversa)); assertTrue(painelSolto(1100f - TRILHO - 560f, conversa)); assertFalse(painelSolto(700f, 760f)); assertTrue(painelSolto(540f, 760f))
    }
    @Test fun `o painel vai de 320 a 720 e nunca esmaga o centro`() {
        assertEquals(320f, larguraDoPainel(100f, 1640f, 440f)); assertEquals(720f, larguraDoPainel(900f, 1640f, 440f)); assertEquals(588f, larguraDoPainel(700f, 1028f, 440f))
    }
}
