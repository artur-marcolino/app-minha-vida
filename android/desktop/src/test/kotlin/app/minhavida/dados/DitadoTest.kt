package app.minhavida.dados

import app.minhavida.App
import app.minhavida.nucleo.*
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.*
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.test.*

/** O ditado inteiro, do botão ao texto na caixa, com um microfone e um servidor de mentira. O código é o mesmo do celular. */
class DitadoTest {
    private var n = 0
    private lateinit var c: ConversaAberta
    @BeforeTest fun limpar() { mics.clear(); motor.zerar(); novaEscuta = { MicDeMentira().also(mics::add) }; c = cs.aberta("ditado-${++n}-${System.nanoTime()}") }
    @AfterTest fun fechar() { naTela { c.ditado?.soltar() }; Thread.sleep(150) } // nada deste teste fala com o servidor no próximo
    private fun <T> naTela(f: () -> T): T = runBlocking { withContext(Dispatchers.Main) { f() } }
    private fun ate(oque: String, s: Int = 12, f: () -> Boolean) { val t = System.nanoTime(); while (!naTela(f)) { if (System.nanoTime() - t > s * 1e9) fail("não aconteceu: $oque. Texto: \"${c.texto}\", ditado: ${c.ditado?.fase}, sem rede: ${c.ditado?.semRede}"); Thread.sleep(20) } }
    private fun comecar(texto: String = "", cursor: Int = texto.length) { naTela { c.escrever(texto, cursor); cs.ditar(c) }; assertNotNull(c.ditado) }
    private fun falar(palavras: Int) = mics.last().falar(palavras)
    private fun disse(q: Int) = FALA.take(q).joinToString(" ").replaceFirstChar { it.uppercase() }

    @Test fun `o texto aparece durante a fala, no cursor, e fica quando para`() {
        comecar("Comprar  hoje", 8); falar(2); ate("aparecer falando") { c.texto == "Comprar um dois hoje" }; assertEquals(Ditado.Fase.OUVINDO, c.ditado!!.fase)
        falar(2); ate("continuar") { c.texto == "Comprar um dois três quatro hoje" }; naTela { cs.ditar(c) }; ate("terminar") { c.ditado == null }
        assertEquals("Comprar um dois três quatro hoje", c.texto); assertTrue(c.anexos.isEmpty(), "nenhum áudio anexado"); assertTrue(mics.last().fechado); assertFalse(c.enviando)
        assertEquals(c.texto, cs.mv.prefs.getString("rascunho.conversa.${c.id}", ""), "o rascunho está guardado")
    }
    @Test fun `pausa longa nao encerra`() { comecar(); falar(3); ate("três") { c.texto == disse(3) }; Thread.sleep(2500); assertEquals(Ditado.Fase.OUVINDO, c.ditado?.fase); falar(2); ate("cinco") { c.texto == disse(5) } }
    @Test fun `sem rede no meio, nada se perde`() {
        comecar(); falar(3); ate("três") { c.texto == disse(3) }; motor.fora = true; falar(4); ate("avisar") { c.ditado!!.semRede }; assertEquals(disse(3), c.texto); assertEquals(Ditado.Fase.OUVINDO, c.ditado!!.fase)
        falar(2); naTela { cs.ditar(c) }; Thread.sleep(600); assertEquals(Ditado.Fase.TERMINANDO, c.ditado?.fase); motor.fora = false; ate("voltar") { c.ditado == null }; assertEquals(disse(9), c.texto)
    }
    @Test fun `servidor reinicia no meio`() { comecar(); falar(6); ate("seis") { c.texto == disse(6) }; motor.esquecer(); falar(3); ate("nove") { c.texto == disse(9) }; naTela { cs.ditar(c) }; ate("terminar") { c.ditado == null }; assertEquals(disse(9), c.texto) }
    @Test fun `reconhecedor recusando, avisa, guarda o texto e tenta de novo`() {
        comecar("antes"); falar(2); ate("dois") { c.texto == "antes um dois" }; motor.recusar = 5; falar(2); ate("falhar", 20) { c.ditado?.fase == Ditado.Fase.FALHOU }
        assertEquals("antes um dois", c.texto); assertTrue(mics.last().fechado); assertTrue(c.ditado!!.erro.isNotEmpty()); naTela { c.ditado!!.tentar() }; ate("recuperar") { c.ditado == null }; assertEquals("antes um dois três quatro", c.texto)
    }
    @Test fun `sair no meio fecha o microfone e termina o texto`() { comecar(); falar(5); naTela { c.ditado!!.parar() }; ate("terminar") { c.ditado == null }; assertEquals(disse(5), c.texto); assertTrue(mics.last().fechado) }
    @Test fun `ligacao toma o microfone`() { comecar(); falar(4); ate("quatro") { c.texto == disse(4) }; mics.last().perdeu(); ate("terminar") { c.ditado == null }; assertEquals(disse(4), c.texto) }
    @Test fun `dois toques rapidos`() {
        naTela { cs.ditar(c); cs.ditar(c) }; ate("acabar") { c.ditado == null }; assertEquals("", c.texto); assertTrue(mics.all { it.fechado })
        naTela { cs.ditar(c); cs.ditar(c); cs.ditar(c) }; assertEquals(Ditado.Fase.OUVINDO, c.ditado?.fase); falar(3); ate("três") { c.texto == disse(3) }; assertEquals(1, mics.count { !it.fechado }, "um microfone aberto só")
    }
    @Test fun `cancelar volta ao texto de antes`() { comecar("rascunho"); falar(4); ate("quatro") { c.texto.endsWith("quatro") }; naTela { c.ditado!!.cancelar() }; assertEquals("rascunho", c.texto); assertNull(c.ditado); Thread.sleep(500); assertEquals("rascunho", c.texto); assertEquals(0, motor.sessoes, "o servidor esquece o som") }
    @Test fun `digitar no meio nao se perde e a fala continua`() { comecar(); falar(2); ate("dois") { c.texto == "Um dois" }; naTela { c.escrever("Um dois, digitei") }; falar(2); ate("continuar") { c.texto == "Um dois, digitei três quatro" } }
    @Test fun `enviar no meio espera a ultima palavra`() { comecar(); falar(3); var foi = ""; naTela { c.ditado!!.enviarAoTerminar { foi = c.texto } }; ate("enviar") { foi.isNotEmpty() }; assertEquals(disse(3), foi) }
    @Test fun `sem microfone, diz e nao mexe no texto`() { novaEscuta = { object : Escuta { override fun abrir(ouvir: (ByteArray, Int) -> Unit, perdeu: () -> Unit) = "Sem microfone."; override fun fechar(depois: () -> Unit) = depois() } }; naTela { c.escrever("oi"); cs.ditar(c) }; assertNull(c.ditado); assertEquals("oi", c.texto); assertEquals("Sem microfone.", c.recado?.texto) }
    @Test fun `outra conversa fecha o microfone desta sem perder`() { comecar(); falar(4); val outra = cs.aberta("outra-${System.nanoTime()}"); naTela { cs.ditar(outra) }; ate("terminar") { c.ditado == null }; assertEquals(disse(4), c.texto); naTela { outra.ditado!!.soltar() } }

    private class MicDeMentira : Escuta {
        private lateinit var ouvir: (ByteArray, Int) -> Unit; lateinit var perdeu: () -> Unit; @Volatile var fechado = false
        override fun abrir(ouvir: (ByteArray, Int) -> Unit, perdeu: () -> Unit): String? { this.ouvir = ouvir; this.perdeu = perdeu; return null }
        override fun fechar(depois: () -> Unit) { fechado = true; depois() }
        fun falar(palavras: Int) = repeat(palavras) { ouvir(ByteArray(PALAVRA * 2), PALAVRA * 2) }
    }
    /** Uma palavra a cada 0,2 s de som; firma de 4 em 4. */
    private class Motor {
        private val s = ConcurrentHashMap<String, Pair<Int, Int>>(); private var firmadas = 0; @Volatile var fora = false; @Volatile var recusar = 0; val sessoes get() = s.size
        fun zerar() { s.clear(); firmadas = 0; fora = false; recusar = 0 }
        fun esquecer() = s.clear()
        fun apagar(id: String) = s.remove(id)
        @Synchronized fun atender(id: String, de: Int, n: Int, fim: Boolean): Pair<Int, String> {
            if (recusar > 0) { recusar--; return 503 to """{"error":{"code":"ditado_fora","message":"fora"}}""" }
            val x = s[id]; if (x == null && de != 0 || x != null && de > x.second) return 409 to """{"error":{"code":"ditado_perdido","message":"perdida"}}"""
            val desde = x?.first ?: firmadas; val tem = maxOf(x?.second ?: 0, de + n); s[id] = desde to tem
            val p = FALA.drop(desde).take(tem / PALAVRA); val f = if (fim) p.size else p.size / 4 * 4; firmadas = desde + f
            return 200 to objeto("tem" to tem, "base" to if (fim) tem else f * PALAVRA, "firmes" to p.take(f).chunked(4).map { it.joinToString(" ") }, "parcial" to p.drop(f).joinToString(" ")).toString()
        }
    }
    private companion object {
        const val PALAVRA = 3200; val FALA = "um dois três quatro cinco seis sete oito nove dez onze doze treze catorze".split(" "); val mics = java.util.concurrent.CopyOnWriteArrayList<MicDeMentira>(); val motor = Motor()
        val servidor = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            executor = Executors.newCachedThreadPool()
            createContext("/api/ditado/") { e ->
                val corpo = e.requestBody.readBytes(); val q = e.requestURI.query.orEmpty(); if (motor.fora) { e.close(); return@createContext } // a conexão cai
                val (st, t) = if (e.requestMethod == "DELETE") { motor.apagar(e.requestURI.path.substringAfterLast('/')); 200 to "{}" } else motor.atender(e.requestURI.path.substringAfterLast('/'), q.substringAfter("de=").substringBefore('&').toInt(), corpo.size / 2, "fim=1" in q)
                e.sendResponseHeaders(st, t.toByteArray().size.toLong()); e.responseBody.use { it.write(t.toByteArray()) }
            }
            start(); System.setProperty("mv.teste", "http://127.0.0.1:${address.port}") // antes de o app ler o endereço
        }
        val cs = Conversas.de(App().apply { getSharedPreferences("sessao", 0).edit().putString("t", "teste").commit() })
    }
}
