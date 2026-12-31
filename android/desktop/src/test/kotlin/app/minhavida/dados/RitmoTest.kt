package app.minhavida.dados

import app.minhavida.App
import app.minhavida.ServidorDeConversas
import kotlinx.coroutines.*
import kotlin.test.*

/** Janela que ninguém usa pergunta devagar, e acorda no primeiro toque. */
class RitmoTest {
    private val sv = ServidorDeConversas.also { it.servidor }
    private val app = App().also { it.getSharedPreferences("prefs", 0).edit().clear().commit(); Sessao(it).token = "teste" }
    @AfterTest fun fim() = Ritmo.mexeu()

    @Test fun `so conta como sem uso depois do prazo inteiro`() {
        Ritmo.mexeu(1_000); Ritmo.conferir(1_000 + Ritmo.PRAZO - 1); assertFalse(Ritmo.semUso.value)
        Ritmo.conferir(1_000 + Ritmo.PRAZO); assertTrue(Ritmo.semUso.value); Ritmo.mexeu(2_000_000); assertFalse(Ritmo.semUso.value)
    }
    @Test fun `em uso o ritmo e o de sempre, sem uso quase para, e o toque acorda na hora`() = runBlocking {
        sv.conversa("c1", "Publicar", 1, "publica", "Pus um agente nisso."); sv.agentes += ServidorDeConversas.Ag("ag1", "c1", "Publicar", "rodando")
        fun lidos(p: String) = sv.pedidos.count { it.endsWith(p) }; fun quantos() = listOf("/api/hermes/conversas", "/api/hermes/agentes", "/conversas/c1/trabalhos").map(::lidos)
        val cs = withContext(Dispatchers.Main) { Conversas.de(app) }
        val telas = app.mv.escopo.launch { launch { cs.vigiarLista() }; launch { cs.agentes.vigiar() }; launch { delay(700); cs.agentes.vigiar() }; launch { cs.vigiar(cs.aberta("c1")) } }
        try {
            delay(1500); val a = quantos(); delay(9000); val b = quantos()
            val uso = b.zip(a) { x, y -> x - y }; assertTrue(uso[0] in 1..2 && uso[1] in 2..3 && uso[2] in 3..4, "em 9 s de uso: $uso. ${sv.pedidos.takeLast(20)}") // o menu e o Quadro juntos: uma leitura só
            Ritmo.semUso.value = true; delay(5500); val c = quantos(); delay(9000); assertEquals(c, quantos(), "ninguém olhando")
            Ritmo.mexeu(); delay(1800); val d = quantos(); assertTrue(d.zip(c).all { (x, y) -> x > y }, "acordou tudo: $c para $d")
        } finally { telas.cancel() }
    }
}
