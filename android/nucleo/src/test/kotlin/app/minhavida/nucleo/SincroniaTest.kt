package app.minhavida.nucleo

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import kotlin.test.*

/** Servidor de mentira com a mesma regra de versões do verdadeiro (src/store.js). */
class ServidorFalso : Rede {
    val docs = HashMap<String, Pair<Long, JsonObject>>()
    var fora = false; var perdeResposta = 0; var recusar: Int? = null; var antesDoPut: (() -> Unit)? = null; var pedidos = 0
    override suspend fun pedir(metodo: String, caminho: String, corpo: String?, cabecalhos: Map<String, String>): Resposta {
        if (fora) throw SemRede()
        pedidos++
        if (metodo == "GET") {
            val have = lerJson(cabecalhos["x-have"] ?: "{}").jsonObject
            val vao = docs.filter { have.num(it.key)?.toLong() != it.value.first }
            return Resposta(200, objeto("docs" to vao.mapValues { it.value.second }, "revs" to docs.mapValues { it.value.first }))
        }
        antesDoPut?.also { antesDoPut = null }?.invoke()
        recusar?.let { return Resposta(it, objeto("error" to objeto("message" to "não"))) }
        val mod = caminho.substringAfterLast('/')
        val rev = docs[mod]?.first ?: 0
        if (cabecalhos["x-base-rev"]!!.toLong() != rev) return Resposta(409, objeto("error" to objeto("code" to "conflict"), "doc" to docs[mod]?.second, "rev" to rev))
        docs[mod] = rev + 1 to lerJson(corpo!!).jsonObject
        if (perdeResposta > 0) { perdeResposta--; throw SemRede() }
        return Resposta(200, objeto("ok" to true, "rev" to rev + 1))
    }
}
class Memoria : Armazem {
    val m = HashMap<String, String>()
    override fun ler(mod: String) = m[mod]
    override fun gravar(mod: String, texto: String) { m[mod] = texto }
    override fun limpar() = m.clear()
}

class SincroniaTest {
    private val sv = ServidorFalso(); private val disco = Memoria()
    private var relogio = 0L
    private fun novo(d: Armazem = disco) = Sincronia(sv, d) { ++relogio }.also { it.carregar() }
    private fun Sincronia.itens(mod: String = "tasks") = docs.value[mod]?.get("items")?.jsonArray.orEmpty().map { it.jsonObject }
    private fun t(id: String, titulo: String = id) = objeto("id" to id, "title" to titulo)
    private fun noServidor(mod: String = "tasks") = sv.docs[mod]!!.second["items"]!!.jsonArray.map { it.jsonObject }

    @Test fun `cria, envia e outro aparelho recebe`() = runTest {
        val a = novo(); a.mudarItens("tasks") { it + t("1") }
        assertEquals(1, a.pendentes.value)
        assertTrue(a.sincronizar()); assertEquals(0, a.pendentes.value)
        val b = novo(Memoria()); b.sincronizar()
        assertEquals(listOf("1"), b.itens().map { it.id })
    }
    @Test fun `sem rede guarda, sobrevive ao app fechado e envia depois`() = runTest {
        sv.fora = true
        val a = novo(); a.mudarItens("tasks") { it + t("1") }
        assertFalse(a.sincronizar()); assertEquals(Situacao.SEM_REDE, a.situacao.value)
        sv.fora = false
        val b = novo(); assertEquals(1, b.pendentes.value)
        assertTrue(b.sincronizar()); assertEquals(1, noServidor().size)
    }
    /** O programa recém-instalado mostra o teto de partida até o servidor responder. Mexer noutro ajuste nesse meio tempo não pode levar esse número para a conta. */
    @Test fun `o teto da conta vence o de partida, mesmo mexendo noutro ajuste antes de ele chegar`() = runTest {
        sv.docs["ajustes"] = 5L to objeto("items" to listOf(objeto("id" to "financas", "teto" to 4100, "renda" to 5000)), "at" to 1)
        val a = novo(Memoria()); assertEquals(TETO_PADRAO, ajustesFinancas(a.itens("ajustes")).teto)
        a.mudarItens("ajustes") { ajustar(it, "financas", "meta" to 60000.0) }; assertNull(a.itens("ajustes").single()["teto"], "o de partida nunca é gravado")
        assertTrue(a.sincronizar()); val s = ajustesFinancas(noServidor("ajustes")); assertEquals(listOf(4100.0, 60000.0, 5000.0), listOf(s.teto, s.meta, s.renda))
        assertEquals(4100.0, ajustesFinancas(a.itens("ajustes")).teto)
        val b = novo(Memoria()); b.sincronizar(); val rev = sv.docs["ajustes"]!!.first; b.sincronizar(); assertEquals(rev, sv.docs["ajustes"]!!.first, "só abrir não grava"); assertEquals(4100.0, ajustesFinancas(b.itens("ajustes")).teto)
    }
    @Test fun `diz quais itens o servidor ainda nao tem, tambem depois de reabrir`() = runTest {
        sv.docs["tasks"] = 3L to objeto("items" to listOf(t("1"), t("2"), t("3")), "at" to 1)
        val a = novo(); a.sincronizar(); assertEquals(emptySet(), a.porSubir("tasks")); assertEquals(emptySet(), a.porSubir("notes")); sv.fora = true
        a.mudarItens("tasks") { l -> l.filter { it.id != "3" }.map { if (it.id == "2") t("2", "outro") else it } + t("4") }; assertFalse(a.sincronizar()); assertEquals(setOf("2", "4"), a.porSubir("tasks"))
        assertEquals(setOf("2", "4"), novo().porSubir("tasks")); sv.fora = false; assertTrue(a.sincronizar()); assertEquals(emptySet(), a.porSubir("tasks"))
    }
    @Test fun `aparelho novo nunca apaga o que já está na conta`() = runTest {
        sv.docs["tasks"] = 7L to objeto("items" to listOf(t("velha")), "at" to 1)
        val a = novo(); a.mudarItens("tasks") { it + t("nova") }
        a.sincronizar()
        assertEquals(setOf("velha", "nova"), noServidor().map { it.id }.toSet()); assertEquals(setOf("velha", "nova"), a.itens().map { it.id }.toSet())
    }
    @Test fun `conflito junta campo a campo e respeita o apagado`() = runTest {
        sv.docs["tasks"] = 1L to objeto("items" to listOf(objeto("id" to "1", "title" to "a", "done" to false), t("2"), t("3")), "at" to 1)
        val a = novo(); a.sincronizar()
        sv.docs["tasks"] = 2L to objeto("items" to listOf(objeto("id" to "1", "title" to "a", "done" to true), t("2"), t("3"), t("4")), "at" to 2)
        a.mudarItens("tasks") { l -> l.filter { it.id != "3" }.map { if (it.id == "1") it.com("title" to "b") else it } }
        assertTrue(a.sincronizar())
        assertEquals(listOf("1", "2", "4"), noServidor().map { it.id })
        assertEquals("b", noServidor()[0].txt("title")); assertTrue(noServidor()[0].sim("done"))
    }
    @Test fun `mudança feita durante o envio não se perde`() = runTest {
        val a = novo(); a.mudarItens("tasks") { it + t("1") }
        sv.antesDoPut = { a.mudarItens("tasks") { it + t("2") } }
        assertTrue(a.sincronizar())
        assertEquals(listOf("1", "2"), noServidor().map { it.id }); assertEquals(0, a.pendentes.value)
    }
    @Test fun `resposta perdida não duplica nem soma contador duas vezes`() = runTest {
        sv.docs["revlog"] = 1L to objeto("items" to listOf(objeto("id" to "d", "n" to 10)), "at" to 1)
        val a = novo(); a.sincronizar()
        fun mais() = a.mudarItens("revlog") { l -> l.map { it.com("n" to it.int("n") + 1) } }
        mais(); sv.perdeResposta = 1
        assertFalse(a.sincronizar())
        assertEquals(11, noServidor("revlog")[0].int("n"))
        mais() // continua estudando antes de a rede voltar
        val b = novo(); assertTrue(b.sincronizar())
        assertEquals(12, noServidor("revlog")[0].int("n")); assertEquals(12, b.itens("revlog")[0].int("n"))
    }
    @Test fun `dois aparelhos estudando somam`() = runTest {
        sv.docs["revlog"] = 1L to objeto("items" to listOf(objeto("id" to "d", "n" to 10)), "at" to 1)
        val a = novo(); val b = novo(Memoria()); a.sincronizar(); b.sincronizar()
        a.mudarItens("revlog") { l -> l.map { it.com("n" to 13) } }; b.mudarItens("revlog") { l -> l.map { it.com("n" to 14) } }
        a.sincronizar(); b.sincronizar(); a.sincronizar()
        assertEquals(17, a.itens("revlog")[0].int("n"))
    }
    @Test fun `recusa fica guardada, não é trocada pela leitura e sai na próxima mudança`() = runTest {
        sv.docs["tasks"] = 1L to objeto("items" to listOf(t("1")), "at" to 1)
        val a = novo(); a.sincronizar(); a.mudarItens("tasks") { it + t("2") }
        sv.recusar = 413; assertTrue(a.sincronizar())
        assertEquals("não", a.recusas()["tasks"]); assertEquals(2, a.itens().size)
        sv.recusar = null; sv.docs["tasks"] = 2L to objeto("items" to listOf(t("1"), t("x")), "at" to 1)
        a.sincronizar(); assertEquals(2, a.itens().size)
        a.mudarItens("tasks") { it + t("3") }; a.sincronizar()
        assertEquals(setOf("1", "x", "2", "3"), noServidor().map { it.id }.toSet()); assertTrue(a.recusas().isEmpty())
    }
    @Test fun `sessão vencida e erro do servidor não mexem nos dados`() = runTest {
        val a = novo(); a.mudarItens("tasks") { it + t("1") }
        for ((st, s) in listOf(401 to Situacao.SEM_SESSAO, 500 to Situacao.SEM_REDE, 429 to Situacao.SEM_REDE)) {
            sv.recusar = st; assertFalse(a.sincronizar()); assertEquals(s, a.situacao.value); assertEquals(1, a.pendentes.value)
        }
    }
    @Test fun `campo desconhecido volta intacto e nada muda quando nada mudou`() = runTest {
        sv.docs["notes"] = 1L to lerJson("""{"items":[{"id":"1","title":"a","futuro":{"x":[1,2.5,null]}}],"groups":[{"id":"g"}],"at":1}""").jsonObject
        val a = novo(); a.sincronizar()
        a.mudarItens("notes") { it }
        assertEquals(0, a.pendentes.value)
        a.mudarItens("notes") { l -> l.map { it.com("title" to "b") } }; a.sincronizar()
        assertEquals("""{"id":"1","title":"b","futuro":{"x":[1,2.5,null]}}""", noServidor("notes")[0].toString())
        assertNotNull(sv.docs["notes"]!!.second["groups"])
    }
    /** O arquivo está lá, mas o aparelho não o abriu desta vez: não é o mesmo que não ter nada. Antes a cópia do servidor ia por cima e a nota sumia. */
    @Test fun `arquivo que não abre não vira vazio nem é coberto pelo do servidor`() = runTest {
        val a = novo(); a.mudarItens("tasks") { it + t("1") }; a.sincronizar(); sv.fora = true; a.mudarItens("tasks") { it + t("nova") }; a.sincronizar(); sv.fora = false; sv.docs["tasks"] = 9L to objeto("items" to listOf(t("1"), t("de lá")), "at" to 9)
        var fora = true; val teimoso = object : Armazem by disco { override fun ler(mod: String) = if (fora && mod == "tasks") throw java.io.IOException("não abriu") else disco.ler(mod) }
        val b = novo(teimoso); assertFalse(b.sincronizar(), "não terminou: há um arquivo que não foi lido"); assertTrue("nova" in disco.m["tasks"]!!)
        fora = false; assertTrue(b.sincronizar()); assertEquals(setOf("1", "de lá", "nova"), noServidor().map { it.id }.toSet()); assertEquals(0, b.pendentes.value)
    }
    @Test fun `disco estragado não derruba o app`() = runTest {
        sv.docs["tasks"] = 1L to objeto("items" to listOf(t("1")), "at" to 1)
        disco.m["tasks"] = "{\"rev\":1,\"ba"
        val a = novo(); assertTrue(a.sincronizar()); assertEquals(1, a.itens().size)
    }

    @Test fun `VR sem internet em dois aparelhos, nada se perde e o ajuste de um vale no outro`() = runTest {
        val a = novo(); val b = novo(Memoria()); a.sincronizar(); b.sincronizar(); fun Sincronia.vr() = itens("vr")
        a.mudarItens("vr") { ajustarVr(it, "2027-01-08", valor = 1800.0, recarga = 5) + registroVr("r1", 32.0, "2027-01-08", "Almoço") }; b.mudarItens("vr") { it + registroVr("r2", 18.5, "2027-01-08", "Padaria") }
        val fechado = novo(); assertEquals(1768.0, vale(fechado.vr(), emptyList(), "2027-01-08")!!.saldo) // o app fechou e abriu sem rede
        fechado.sincronizar(); b.sincronizar(); fechado.sincronizar()
        for (x in listOf(fechado, b)) assertEquals(1749.5, vale(x.vr(), emptyList(), "2027-01-08")!!.saldo)
    }
    @Test fun `conta que muda de casa sem rede chega inteira ao outro aparelho`() = runTest {
        val a = novo(); val b = novo(Memoria()); a.mudarItens("bills") { listOf(objeto("id" to "net", "name" to "Internet", "amount" to 100, "day" to 13)) }; a.sincronizar(); b.sincronizar()
        val c = gravarConta(a.itens("bills"), a.itens("fixos"), cancelarConta(a.itens("bills")[0], "2027-01-12")); a.mudarItens("fixos") { c.fixos }; a.mudarItens("bills") { c.bills }
        b.mudarItens("bills") { l -> l.map { it.com("amount" to 120) } }; b.sincronizar(); a.sincronizar(); b.sincronizar(); a.sincronizar()
        for (x in listOf(a, b)) assertEquals(listOf("2026-12"), contasFixas(x.itens("bills"), x.itens("fixos")).map { it.txt("ate") })
    }
}
