package app.minhavida.dados

import app.minhavida.App
import app.minhavida.ServidorDeConversas
import app.minhavida.ServidorDeConversas.Trava
import app.minhavida.nucleo.*
import kotlinx.coroutines.*
import java.io.File
import kotlin.test.*

/**
 * Ele tocou em Enviar, a conexão travou e o app morreu antes da resposta. Ao reabrir, a mensagem tem de estar no aparelho, na conversa certa, e chegar uma vez só, tenha o servidor recebido ou não.
 * Morrer aqui é o kill -9: vale o que estava no disco naquele instante, e nada do que estava na memória.
 */
class MensagemNaoSomeTest {
    private val sv = ServidorDeConversas
    private lateinit var app: App; private lateinit var cs: Conversas
    private val prefs get() = File(app.filesDir, "prefs.properties")

    private fun <T> naTela(f: suspend () -> T): T = runBlocking { withContext(Dispatchers.Main) { f() } }
    private fun ate(oque: String, s: Int = 15, f: () -> Boolean) { val t = System.nanoTime(); while (!naTela { f() }) { if (System.nanoTime() - t > s * 1e9) fail("não aconteceu: $oque. Recebidas ${sv.convs.values.associate { it.id to it.recebidas + it.orientacoes }}, no aparelho ${app.mv.prefs.all.filterKeys { "conversa" in it || "rascunho" in it }}, pedidos ${sv.pedidos.takeLast(12)}"); Thread.sleep(20) } }
    /** Aqui o app "morto" divide o processo com o seguinte, e pode estar gravando as preferências: o Windows não deixa ler um arquivo em uso. No programa de verdade há um de cada vez. */
    private fun <T> semDisputa(f: () -> T): T { var n = 0; while (true) try { return f() } catch (e: java.io.IOException) { if (++n > 100) throw e; Thread.sleep(20) } }
    private fun abrir() = semDisputa { Conversas::class.java.getDeclaredField("unica").apply { isAccessible = true }.set(null, null); app = App(); cs = naTela { Conversas.de(app) }; naTela { cs.lerStatus() } }
    private fun morrer() { val disco = semDisputa { prefs.readBytes() }; cs.mv.escopo.cancel(); cs.mv.http.cliente.dispatcher.cancelAll(); android.content.SharedPreferences.descarregar(); semDisputa { prefs.writeBytes(disco) } }
    /** O texto está guardado onde uma tela o mostra (o nome da última tentativa da caixa única não conta: nenhuma tela lê). */
    private fun noAparelho(t: String) = app.mv.prefs.all.any { (k, v) -> k != "porta.tentativa" && t in v }
    private fun chegaram(t: String) = sv.convs.values.sumOf { c -> c.recebidas.count { t in it } + c.orientacoes.count { t in it } } + porta.count { it == t }
    private val porta = java.util.concurrent.CopyOnWriteArrayList<String>()

    @BeforeTest fun preparar() {
        Http.prazoDoEnvio = 1500; sv.servidor; sv.convs.clear(); sv.trava = null; sv.presos.set(0); sv.fora = false; sv.semNome = false; sv.quadro = null; sv.filaDeVerdade = true; sv.nomes.clear(); sv.nascidas.clear(); sv.desistidas.clear()
        sv.conversa("casa", "Casa", 5, "oi", "Oi."); android.content.SharedPreferences.descarregar(); semDisputa { App().getSharedPreferences("prefs", 0).edit().clear().commit() }; semDisputa { Sessao(App()).token = "teste" }; abrir()
    }
    @AfterTest fun fim() { sv.leituraLenta = 0; sv.trava = null; sv.quadro = null; cs.mv.escopo.cancel() }

    /** Visto na prova do Windows em 01/01/2027: a leitura de antes da pergunta voltava depois do fim da resposta, e a pergunta sumia da tela até a leitura seguinte. */
    @Test fun `a leitura atrasada, de antes da pergunta, nao tira a pergunta nem a resposta da tela`() {
        val c = naTela { cs.aberta("casa") }; naTela { cs.carregar(c) }; sv.leituraLenta = 900; naTela { cs.mv.escopo.launch { cs.carregar(c, true) } }; Thread.sleep(150) // esta ainda não conhece a pergunta
        naTela { c.escrever("o que tem hoje?"); cs.enviar(c) }; ate("recebeu") { sv.convs["casa"]!!.recebidas.size == 1 && c.execucao != null }; sv.diz("casa", "Hoje tem dentista."); ate("chegando") { c.viva != null }; sv.termina("casa", "Hoje tem dentista."); ate("acabou") { c.execucao == null }
        repeat(250) { val t = naTela { c.todos.map { it.texto } }; assertTrue(t.any { it == "o que tem hoje?" } && t.any { "dentista" in it }, "sumiu da tela na volta $it: $t"); Thread.sleep(10) }
    }
    /** A cena inteira. manda = o toque em Enviar; onde = a conversa em que ela tem de reaparecer (nulo: a que nascer). */
    private fun cena(trava: Trava, t: String, onde: String? = "casa", voltas: Int = 1, antes: () -> Unit = {}, manda: () -> Unit) {
        antes(); sv.trava = trava; naTela { manda() }; ate("o pedido ficou preso") { sv.presos.get() > 0 }
        repeat(voltas) { morrer(); abrir(); assertTrue(noAparelho(t), "sumiu do aparelho ao reabrir") }
        val p = naTela { cs.saindo.firstOrNull { t in it.texto } }; assertNotNull(p, "nenhuma tela a mostra"); if (onde != null) assertEquals(onde, p.conversa, "na conversa errada")
        sv.trava = null; ate("chegou e saiu do caderno", 25) { chegaram(t) == 1 && cs.saindo.isEmpty() }; Thread.sleep(1500); assertEquals(1, chegaram(t), "uma vez só")
    }
    private fun respondendo() { naTela { val c = cs.aberta("casa"); cs.carregar(c); c.escrever("comece"); cs.enviar(c) }; ate("respondendo") { cs.aberta("casa").execucao != null } }

    @Test fun `conversa que ja existe, o servidor nem leu`() = cena(Trava.ANTES, "compra pão") { cs.aberta("casa").let { it.escrever("compra pão"); cs.enviar(it) } }
    @Test fun `conversa que ja existe, o servidor recebeu e a resposta se perdeu`() = cena(Trava.DEPOIS, "compra leite") { cs.aberta("casa").let { it.escrever("compra leite"); cs.enviar(it) } }
    @Test fun `conversa nova, travou ao nascer, antes`() = cena(Trava.ANTES, "assunto novo", null) { cs.aberta("").let { it.escrever("assunto novo"); cs.enviar(it) } }
    @Test fun `conversa nova, travou ao nascer, depois, e nasce uma so`() { cena(Trava.DEPOIS, "assunto novo", null) { cs.aberta("").let { it.escrever("assunto novo"); cs.enviar(it) } }; assertEquals(2, sv.convs.size) }
    @Test fun `no meio de uma resposta, na fila`() { for (x in Trava.entries) { preparar(); cena(x, "e também isto", antes = { cs.mudarNoMeio("depois"); respondendo() }) { cs.aberta("casa").let { it.escrever("e também isto"); cs.enviar(it) } }; fim() } }
    @Test fun `no meio de uma resposta, como orientacao`() { for (x in Trava.entries) { preparar(); cena(x, "na verdade amanhã", antes = { cs.mudarNoMeio("agora"); respondendo() }) { cs.aberta("casa").let { it.escrever("na verdade amanhã"); cs.enviar(it) } }; fim() } }
    @Test fun `falada na conversa por voz`() { for (x in Trava.entries) { preparar(); cena(x, "liga para o dentista") { cs.aberta("casa").let { it.escrever("liga para o dentista"); cs.enviar(it, voz = true) } }; assertTrue(sv.corpos.last().sim("voz"), "continua avisando que foi falada"); fim() } }
    @Test fun `com foto e com audio, os dois vao juntos`() { for (x in Trava.entries) { preparar(); cena(x, "olha isto", antes = { naTela { for ((n, tipo) in listOf("nota.jpg" to "image/jpeg", "fala.m4a" to "audio/mp4")) cs.anexador.por(cs.aberta("casa"), Anexo(n, n, tipo, 3, File(app.filesDir, "anexos/$n").apply { parentFile.mkdirs(); writeText("abc") }, voz = n == "fala.m4a")) }; ate("subiram") { cs.aberta("casa").anexos.all { it.estado == Anexo.Estado.PRONTO } } }) { cs.aberta("casa").let { it.escrever("olha isto"); cs.enviar(it) } }
        assertEquals(2, Regex("\\[\\[arquivo:").findAll(sv.convs["casa"]!!.recebidas.single()).count(), "os dois anexos"); fim() } }
    @Test fun `conversa nova so com um audio, que ainda nao tinha subido`() { val f = File(app.filesDir, "anexos/so.m4a").apply { parentFile.mkdirs(); writeText("abc") }; naTela { cs.anexador.por(cs.aberta(""), Anexo("so", "so.m4a", "audio/mp4", 3, f, voz = true)) }
        sv.trava = Trava.ANTES; naTela { cs.enviar(cs.aberta("")) }; ate("preso") { sv.presos.get() > 0 }; morrer(); abrir(); assertEquals("so.m4a", naTela { cs.saindo.single().anexos.single().nome }); assertTrue(f.exists()); sv.trava = null
        ate("chegou") { sv.convs.values.any { c -> c.recebidas.singleOrNull()?.contains("[[arquivo:") == true } && cs.saindo.isEmpty() }; assertEquals(2, sv.convs.size) }
    @Test fun `caixa unica e Mesa`() { for (gaveta in listOf("", "mesa")) for (x in Trava.entries) { preparar(); porta.clear(); val nomes = HashSet<String>()
        naTela { cs.mv.prefs.edit().putBoolean("porta.ligada", true).putBoolean("porta.existe", true).commit() }; morrer(); abrir(); var mesa: String? = null
        sv.quadro = { m, p, b -> if (p != "/api/hermes/porta" || m != "POST") null else { if (nomes.add(b!!.txt("id"))) { porta += b.txt("texto"); mesa = b["mesa"]?.toString() }; 200 to objeto("fala" to b.txt("id"), "estado" to "levada", "texto" to b.txt("texto"), "em" to System.currentTimeMillis(), "conversa" to objeto("id" to "casa", "titulo" to "Casa", "nova" to false), "run_id" to "", "opcoes" to emptyList<String>()) } }
        cena(x, "e a horta", null) { cs.aberta("", gaveta).let { it.escrever("e a horta"); cs.enviar(it, pelaPorta = true, mesa = if (gaveta.isEmpty()) null else objeto("apontadas" to listOf("pc_1"))) } }
        if (gaveta.isNotEmpty()) assertTrue("pc_1" in mesa.orEmpty(), "o que ele apontou vai junto"); fim() } }

    @Test fun `morreu varias vezes seguidas e continua uma so`() = cena(Trava.DEPOIS, "teimosa", voltas = 4) { cs.aberta("casa").let { it.escrever("teimosa"); cs.enviar(it) } }
    @Test fun `o que ele escreveu depois nao se mistura nem se perde`() { cena(Trava.ANTES, "primeira", manda = { cs.aberta("casa").let { it.escrever("primeira"); cs.enviar(it) } }, antes = {}); assertEquals("", naTela { cs.aberta("casa").texto })
        sv.trava = Trava.ANTES; naTela { cs.aberta("casa").let { it.escrever("segunda"); cs.enviar(it) } }; ate("caixa livre") { cs.aberta("casa").texto.isEmpty() }; naTela { cs.aberta("casa").escrever("rascunho novo") }; android.content.SharedPreferences.descarregar(); morrer(); abrir()
        assertEquals("rascunho novo", naTela { cs.aberta("casa").texto }); assertEquals("segunda", naTela { cs.saindo.single().texto }); sv.trava = null; ate("foi") { cs.saindo.isEmpty() }; assertEquals("rascunho novo", naTela { cs.aberta("casa").texto }); assertEquals(1, chegaram("segunda")) }

    /* ---------- a que envelheceu ---------- */
    private fun envelhecer(min: Long) { val v = app.mv.prefs.getString("conversa.saindo", null)!!; morrer(); val a = App(); a.getSharedPreferences("prefs", 0).edit().putString("conversa.saindo", Regex("\"(em|toque)\":(\\d+)").replace(v) { "\"${it.groupValues[1]}\":${it.groupValues[2].toLong() - min * 60_000}" }).commit(); abrir() }
    @Test fun `velha demais espera o toque dele, e o toque manda uma vez`() { sv.trava = Trava.ANTES; naTela { cs.aberta("casa").let { it.escrever("de ontem"); cs.enviar(it) } }; ate("presa") { sv.presos.get() > 0 }; envelhecer(45); sv.trava = null
        ate("parou e diz") { cs.aberta("casa").saindo?.parada == true }; Thread.sleep(3000); assertEquals(0, chegaram("de ontem"), "não vai sozinha"); naTela { cs.mandarDeNovo(cs.aberta("casa")) }; ate("foi") { chegaram("de ontem") == 1 && cs.saindo.isEmpty() } }
    @Test fun `velha, mas ja tinha chegado, some da espera sem ir de novo`() { sv.trava = Trava.DEPOIS; naTela { cs.aberta("casa").let { it.escrever("já foi"); cs.enviar(it) } }; ate("presa") { sv.presos.get() > 0 }; envelhecer(600); sv.trava = null; ate("reconheceu") { cs.saindo.isEmpty() }; Thread.sleep(1500); assertEquals(1, chegaram("já foi")); assertEquals("", naTela { cs.aberta("casa").texto }) }
    @Test fun `tirar a que nao saiu devolve o texto, e ela nunca mais vai`() { sv.trava = Trava.ANTES; naTela { cs.aberta("casa").let { it.escrever("deixa pra lá"); cs.enviar(it) } }; ate("presa") { sv.presos.get() > 0 }; envelhecer(45); sv.trava = null; ate("parou") { cs.aberta("casa").saindo?.parada == true }
        naTela { cs.desistirDoEnvio(cs.aberta("casa")) }; ate("voltou para a caixa") { cs.saindo.isEmpty() && cs.aberta("casa").texto == "deixa pra lá" }; assertEquals(0, chegaram("deixa pra lá")) }
    @Test fun `servidor de antes, que nao conhece o nome, confere pelo texto`() { for (x in Trava.entries) { preparar(); sv.semNome = true; cena(x, "servidor velho $x") { cs.aberta("casa").let { it.escrever("servidor velho $x"); cs.enviar(it) } }; fim() } }
    @Test fun `caminho normal, uma ida, sem sobra no caderno nem na caixa`() { repeat(3) { i -> naTela { cs.aberta("casa").let { it.escrever("normal $i"); cs.enviar(it) } }; ate("chegou") { chegaram("normal $i") == 1 && !cs.aberta("casa").enviando }; assertEquals("", naTela { cs.aberta("casa").texto }); assertTrue(naTela { cs.saindo.isEmpty() }) }; assertNull(app.mv.prefs.getString("conversa.saindo", null)) }
}
