package app.minhavida.nucleo

import kotlin.test.*

/** O servidor de mentira ouve uma palavra a cada 100 ms de som e firma de 5 em 5. */
private class Motor {
    val falas = "um dois três quatro cinco seis sete oito nove dez onze doze treze catorze quinze dezesseis dezessete dezoito dezenove vinte".split(" ")
    private val s = HashMap<String, Int>(); private val inicio = HashMap<String, Int>(); private var ouvido = 0
    /** Reiniciou: esqueceu as sessões, mas quem fala continua do mesmo ponto. */
    fun reiniciar() = s.clear()
    fun atender(f: FilaDitado, p: PedidoDitado, chega: Boolean = true) {
        val tem = s[p.id]
        if (tem == null && p.de != 0 || tem != null && p.de > tem) { f.perdida(p); return }
        if (tem == null) inicio[p.id] = f.base
        val agora = maxOf(tem ?: 0, p.de + p.som.size / 2); s[p.id] = agora
        val de = inicio[p.id]!! / PALAVRA; val palavras = falas.subList(de, minOf(falas.size, de + agora / PALAVRA)); val firmes = if (p.fim) palavras.size else palavras.size / 5 * 5
        if (chega) f.respondeu(p, agora, if (p.fim) agora else firmes * PALAVRA, palavras.take(firmes).chunked(5).map { it.joinToString(" ") }, palavras.drop(firmes).joinToString(" "))
    }
    companion object { const val PALAVRA = 1600 }
}
private fun fila(): FilaDitado { var n = 0; return FilaDitado { "sessao-${++n}" } }
private fun FilaDitado.falar(palavras: Int) = por(ByteArray(palavras * Motor.PALAVRA * 2), palavras * Motor.PALAVRA * 2)
private fun FilaDitado.tudo(m: Motor) { var i = 0; while (true) { val p = proximo() ?: return; m.atender(this, p); check(++i < 50) { "não termina" } } }

class DitadoTest {
    /* ---------- o texto na caixa ---------- */
    @Test fun entraNoPontoDoCursorSemApagarNada() {
        val t = TextoDitado("Comprar pão e leite", 11); t.ouviu("queijo minas,")
        assertEquals("Comprar pão queijo minas, e leite", t.texto); assertEquals("Comprar pão queijo minas,".length, t.cursor)
    }
    @Test fun oTextoVaiSendoCorrigidoEnquantoEleFala() {
        val t = TextoDitado("", 0); t.ouviu("Quero ver"); assertEquals("Quero ver", t.texto); t.ouviu("Quero verificar isso."); assertEquals("Quero verificar isso.", t.texto)
    }
    @Test fun maiusculaSoNoComecoDaFrase() {
        assertEquals("Oi, vou ditar", TextoDitado("Oi,", 3).apply { ouviu("Vou ditar") }.texto)
        assertEquals("Oi. Vou ditar", TextoDitado("Oi.", 3).apply { ouviu("vou ditar") }.texto)
        assertEquals("fale com a Rami hoje", TextoDitado("fale com a", 10).apply { ouviu("Rami hoje") }.texto)
        assertEquals("a UX do app", TextoDitado("a", 1).apply { ouviu("UX do app") }.texto)
        assertEquals("linha\nNova", TextoDitado("linha\n", 6).apply { ouviu("nova") }.texto)
    }
    @Test fun oPontoFinalNaoFicaNoMeioDaFraseQueContinua() = assertEquals("vou comprar pão hoje", TextoDitado("vou hoje", 3).apply { ouviu("Comprar pão.") }.texto)
    @Test fun silencioNaoMexeNoTexto() { val t = TextoDitado("  rascunho ", 5); t.ouviu(""); assertEquals("  rascunho ", t.texto); assertEquals(5, t.cursor) }
    @Test fun digitarForaDoTrechoNaoAtrapalha() {
        val t = TextoDitado("início fim", 6); t.ouviu("um dois"); assertEquals("início um dois fim", t.texto)
        t.editou("início um dois fim!"); t.ouviu("um dois três"); assertEquals("início um dois três fim!", t.texto)
        t.editou("O início um dois três fim!"); t.ouviu("um dois três quatro"); assertEquals("O início um dois três quatro fim!", t.texto)
    }
    @Test fun corrigirAMaoFicaEOResoContinuaDepois() {
        val t = TextoDitado("", 0); t.ouviu("Falei com o Cloud"); t.editou("Falei com o Claude"); t.ouviu("Falei com o Cloud ontem à noite"); assertEquals("Falei com o Claude ontem à noite", t.texto)
        t.editou("Falei com o Claude ontem à noite, sim"); t.ouviu("Falei com o Cloud ontem à noite e hoje"); assertEquals("Falei com o Claude ontem à noite, sim e hoje", t.texto)
    }
    @Test fun apagarTudoNoMeioNaoTrazOTextoDeVolta() { val t = TextoDitado("", 0); t.ouviu("um dois três"); t.editou(""); t.ouviu("um dois três quatro"); assertEquals("Quatro", t.texto) }
    @Test fun cancelarTemOTextoDeAntes() { val t = TextoDitado("antes", 5); t.ouviu("um dois"); t.editou("antes um"); assertEquals("antes", t.original) }

    /* ---------- o som na fila ---------- */
    @Test fun asPalavrasAparecemDuranteAFala() { val f = fila(); val m = Motor(); f.falar(2); f.tudo(m); assertEquals("um dois", f.dito); f.falar(5); f.tudo(m); assertEquals("um dois três quatro cinco seis sete", f.dito); assertFalse(f.terminou) }
    @Test fun semRedeNadaSePerdeNemRepete() {
        val f = fila(); val m = Motor(); f.falar(7); f.tudo(m)
        f.falar(4); val p = f.proximo()!!; f.falhou(p) // não chegou
        f.falar(3); val q = f.proximo()!!; m.atender(f, q, chega = false); f.falhou(q) // chegou, e a resposta se perdeu
        assertEquals("um dois três quatro cinco seis sete", f.dito, "o que já apareceu fica")
        f.parou(); f.tudo(m); assertEquals(m.falas.take(14).joinToString(" "), f.dito); assertTrue(f.terminou)
    }
    @Test fun servidorReiniciadoNoMeio() {
        val f = fila(); val m = Motor(); f.falar(8); f.tudo(m); m.reiniciar(); f.falar(4)
        val p = f.proximo()!!; m.atender(f, p); assertEquals(m.falas.take(8).joinToString(" "), f.dito, "o texto não some enquanto refaz")
        f.tudo(m); assertEquals(m.falas.take(12).joinToString(" "), f.dito); f.parou(); f.tudo(m); assertEquals(m.falas.take(12).joinToString(" "), f.dito); assertTrue(f.terminou)
    }
    @Test fun pausaLongaNaoEncerra() { val f = fila(); val m = Motor(); f.falar(3); f.tudo(m); repeat(100) { assertNull(f.proximo()) }; assertFalse(f.terminou); f.falar(2); f.tudo(m); assertEquals("um dois três quatro cinco", f.dito) }
    @Test fun muitoTempoSemRedeSobeEmPartes() {
        val f = fila(); f.por(ByteArray(75 * 32_000), 75 * 32_000); f.parou(); val vistos = ArrayList<PedidoDitado>()
        while (true) { val p = f.proximo() ?: break; vistos += p; f.respondeu(p, p.de + p.som.size / 2, 0, emptyList(), "") }
        assertTrue(vistos.all { it.som.size <= 320_000 }); assertEquals(75 * 32_000, vistos.sumOf { it.som.size }); assertEquals(listOf(true), vistos.map { it.fim }.filter { it }); assertTrue(vistos.last().fim)
    }
    @Test fun pararEVoltarAFalarLogoEmSeguida() {
        val f = fila(); val m = Motor(); f.falar(3); f.parou(); f.voltou(); f.falar(2); f.tudo(m); assertEquals("um dois três quatro cinco", f.dito); assertFalse(f.terminou)
        f.parou(); val p = f.proximo()!!; assertTrue(p.fim); f.voltou(); m.atender(f, p) // o fim já ia a caminho
        assertFalse(f.terminou); f.falar(3); f.parou(); f.tudo(m); assertEquals(m.falas.take(8).joinToString(" "), f.dito); assertTrue(f.terminou)
    }
    @Test fun doisToquesRapidosSemFalarTerminamVazios() { val f = fila(); f.parou(); f.tudo(Motor()); assertTrue(f.terminou); assertEquals("", f.dito) }
    @Test fun umPedidoPorVez() { val f = fila(); f.falar(4); val p = f.proximo()!!; f.falar(4); assertNull(f.proximo()); f.respondeu(p, 4 * 1600, 0, emptyList(), "a"); assertEquals(4 * 1600, f.proximo()!!.de) }
    @Test fun respostaVelhaNaoVale() { val f = fila(); f.falar(4); val p = f.proximo()!!; f.perdida(p); f.respondeu(p, 6400, 0, listOf("fantasma"), ""); assertEquals("", f.dito) }
    @Test fun oSomJaFirmadoSaiDaMemoria() { val f = fila(); val m = Motor(); repeat(4) { f.falar(5); f.tudo(m) }; assertEquals(0, f.guardado) }
}
