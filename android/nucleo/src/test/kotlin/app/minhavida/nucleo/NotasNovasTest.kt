package app.minhavida.nucleo

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.random.Random
import kotlin.test.*

/** Proposta da Rami, imagem, lista e conflito. O que o protótipo já fazia tem de dar igual (tools/paridade-prototipo.mjs). */
class NotasNovasTest {
    private val hoje = LocalDate.of(2027, 1, 12)
    private fun nota(corpo: String, id: String = "n") = objeto("id" to id, "title" to "T", "body" to corpo, "pinned" to false, "updated" to 5, "futuro" to 1)

    @Test fun listaComoNoPrototipo() {
        var tabelas = 0
        for (c in casos("proto-notas")) {
            val md = c.txt("md"); val ms = LocalDate.parse(c.txt("d")).atTime(LocalTime.parse(c.txt("h"))).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            assertEquals(c["partes"]!!.jsonArray.map { it.jsonPrimitive.content }, partesDaNota(md), md); assertEquals(c.txt("puro"), textoPuro(md), md); assertEquals(c.txt("previa"), previaLimpa(md), md); if ("|---|" in md) tabelas++
            assertEquals(listOf(c.txt("quando"), c.txt("completa"), c.txt("secao")), listOf(quandoDaNota(ms, hoje), quandoCompleto(ms, hoje), secaoPorMes(ms, hoje)), c.txt("d"))
        }
        assertTrue(tabelas > 5); assertEquals("", quandoDaNota(0, hoje)); assertEquals("Sem data", secaoPorMes(0, hoje))
    }
    @Test fun buscaComoNoPrototipo() {
        val c = casos("proto-notas-busca").single(); val l = c["notas"]!!.jsonArray.map { it.jsonObject }.map { objeto("id" to it.id, "title" to it.txt("t"), "body" to it.txt("md")) }; var achou = 0
        for (b in c["buscas"]!!.jsonArray.map { it.jsonObject }) { val q = b.txt("q"); val r = procurarNotas(l, q)
            assertEquals(b["r"]!!.jsonArray.map { x -> x.jsonArray.let { it[0].jsonPrimitive.content to it[1].jsonPrimitive.content } }, r.map { it.nota.id to it.trecho }, "«$q»")
            for ((x, y) in b["r"]!!.jsonArray.zip(r)) { val a = acharEm(y.trecho, q); achou += a.size; assertEquals(x.jsonArray[2].jsonPrimitive.content, a.reversed().fold(y.trecho) { s, f -> s.replaceRange(f, "<b>${s.substring(f)}</b>") }) } }
        assertTrue(achou > 30, "$achou"); assertEquals(1, procurarNotas(listOf(nota("cafe\u0301 da manhã")), "CAFÉ").size)
    }
    @Test fun anotar() { for (c in casos("proto-notas-anotar")) assertEquals(c.txt("t") to c.txt("md"), lerAnotacao(c.txt("s"))); assertEquals("" to "", lerAnotacao(" \n ")) }

    /* ---------- proposta ---------- */
    private val base = "Ir na quinta.\n## Levar\n- [x] Capa\n- [ ] Tênis"
    private fun prop(corpo: String, mais: Pair<String, Any?> = "x" to null) = objeto("id" to "p1", "nota" to "n", "base" to base, "corpo" to corpo, "diz" to "Mais 1", "criado" to 7).com(mais)
    @Test fun propostaSoViraTextoQuandoAceita() {
        val p = propostaDaNota(listOf(prop("velha", "criado" to 1), prop("$base\n- [ ] Pilha"), prop("x", "nota" to "outra")), "n")!!; assertNull(propostaDaNota(emptyList(), "n"))
        assertEquals(listOf(MarcaDaParte.IGUAL, MarcaDaParte.IGUAL, MarcaDaParte.IGUAL, MarcaDaParte.IGUAL, MarcaDaParte.ENTRA), verProposta(p, base).map { it.marca }); assertEquals("- [ ] Pilha", verProposta(p, base).last().texto)
        val l = listOf(nota(base), nota("outra", "m")); val r = aceitarProposta(l, p, 99); assertEquals(l[0].com("body" to "$base\n- [ ] Pilha", "updated" to 99), r[0]); assertSame(l[1], r[1]); assertEquals(l.drop(1), aceitarProposta(l.drop(1), p, 99))
        // ele mexeu na nota depois do pedido: o que escreveu fica, e aparece como igual
        val agora = base.replace("quinta", "sexta") + "\n![Foto](imagem:img_00000000000000000001)"; val t = textoComProposta(p, agora); assertTrue("sexta" in t && "Pilha" in t && "img_" in t); assertTrue(verProposta(p, agora).none { it.marca == MarcaDaParte.SAI })
        // já aceita em outro aparelho, ou aceita duas vezes: não dobra
        assertEquals(r, aceitarProposta(r, p, 100)); val tit = propostaDaNota(listOf(prop(base, "titulo" to "Paraty 2027")), "n")!!; assertEquals("Paraty 2027" to base, aceitarProposta(l, tit, 9)[0].let { it.txt("title") to it.txt("body") })
        val troca = marcarMudancas("a\nb\nc", "a\nB\nc"); assertEquals(listOf("a" to MarcaDaParte.IGUAL, "B" to MarcaDaParte.ENTRA, "b" to MarcaDaParte.SAI, "c" to MarcaDaParte.IGUAL), troca.map { it.texto to it.marca })
    }
    @Test fun marcasRemontamOsDoisTextos() { val r = Random(4); fun t() = List(r.nextInt(9)) { listOf("a", "b", "- c", "", "| x |", "```", "## d")[r.nextInt(7)] }.joinToString("\n")
        repeat(400) { val a = t(); val b = t(); val m = marcarMudancas(a, b); assertEquals(partesDaNota(a), m.filter { it.marca != MarcaDaParte.ENTRA }.map { it.texto }); assertEquals(partesDaNota(b), m.filter { it.marca != MarcaDaParte.SAI }.map { it.texto }) } }

    /* ---------- imagem ---------- */
    private class Fotos : RedeImagens, ArquivosImagem { val servidor = HashMap<String, ByteArray>(); val disco = LinkedHashMap<String, ByteArray>(); var fora = false; var codigo = 0; var pedidos = 0
        override suspend fun mandar(id: String, bytes: ByteArray): Int { pedidos++; if (fora) throw SemRede(); if (codigo != 0) return codigo; servidor[id] = bytes; return 201 }
        override suspend fun buscar(id: String): ByteArray? { if (fora) throw SemRede(); return servidor[id] }
        override fun ler(id: String) = disco[id]; override fun gravar(id: String, bytes: ByteArray) { disco[id] = bytes }; override fun apagar(id: String) { disco.remove(id) }; override fun todos() = disco.keys.toList() }
    @Test fun linhaDaImagem() {
        val i = novaImagem(1600, 1200); assertEquals(i, imagemDaLinha("  " + i.linha() + " ")); assertTrue(Regex("img_[a-z0-9]{20}").matches(i.id)); assertEquals(i.copy(largura = 0, altura = 0), imagemDaLinha(i.copy(largura = 0).linha()))
        assertEquals("![um dois](imagem:${i.id})", ImagemNota(i.id, "um]\ndois").linha().replace("  ", " ")); for (x in listOf("![Foto](https://x/y.png)", "texto ${i.linha()}", "![Foto](imagem:img_curto)", "")) assertNull(imagemDaLinha(x)); assertEquals(listOf(i, i), imagensDaNota("a ${i.linha()}\n${i.linha()} b"))
        // a 1.7.0 e a web leem com este leitor: aparece "Foto", sem link e sem endereço
        assertEquals(listOf(Trecho("Foto")), lerLinha(i.linha())); assertEquals("Foto.", previaLimpa(i.linha()))
    }
    @Test fun `foto sem rede fica guardada, sobrevive ao app fechado e sobe depois`() = runTest {
        val f = Fotos(); val m = Memoria(); var s = ImagensNotas(f, f, m); val a = novaImagem(1, 1); val b = novaImagem(1, 1); f.fora = true; s.guardar(a, byteArrayOf(1)); s.guardar(b, byteArrayOf(2)); assertEquals(emptyList(), s.enviar()); assertEquals(setOf(a.id, b.id), s.esperando)
        s = ImagensNotas(f, f, m); assertEquals(1, s.ler(a.id)!![0]); s.arrumar(emptyList(), emptyList()); assertEquals(2, f.disco.size) // o que não subiu não sai do aparelho
        f.fora = false; f.codigo = 503; s.enviar(); assertEquals(2, s.esperando.size); f.codigo = 401; assertFailsWith<SemSessao> { s.enviar() }; f.codigo = 0; assertEquals(emptyList(), s.enviar()); assertEquals(setOf(a.id, b.id), f.servidor.keys); assertTrue(s.esperando.isEmpty())
        val p = f.pedidos; s.enviar(); assertEquals(p, f.pedidos); s.arrumar(listOf(nota(a.linha())), emptyList()); assertEquals(listOf(a.id), f.todos()); assertEquals(2, s.ler(b.id)!![0]); assertEquals(2, f.disco.size); assertNull(s.ler(novaImagem(1, 1).id))
        s.arrumar(emptyList(), listOf(prop(b.linha()))); assertEquals(listOf(b.id), f.todos()); f.codigo = 413; val g = novaImagem(1, 1); s.guardar(g, byteArrayOf(3)); assertEquals(listOf(g.id), s.enviar()); assertTrue(s.esperando.isEmpty() && g.id in f.disco)
    }

    @Test fun `foto que não abre desta vez, ou fila que não abre, não conta como enviada`() = runTest {
        val f = Fotos(); val m = Memoria(); val a = novaImagem(1, 1); val b = novaImagem(1, 1); ImagensNotas(f, f, m).let { it.guardar(a, byteArrayOf(1)); it.guardar(b, byteArrayOf(2)) }; var presa = true; var fechada = true
        val s = ImagensNotas(f, object : ArquivosImagem by f { override fun ler(id: String) = if (presa && id == a.id) throw java.io.IOException("não abriu") else f.ler(id) }, object : Armazem by m { override fun ler(mod: String) = if (fechada) throw java.io.IOException("não abriu") else m.ler(mod) })
        assertEquals(emptyList(), s.enviar()); assertFalse(s.acabou, "a fila não foi lida"); fechada = false
        assertEquals(emptyList(), s.enviar()); assertEquals(setOf(b.id), f.servidor.keys); assertFalse(s.acabou); assertEquals(setOf(a.id), s.esperando); presa = false; s.enviar(); assertEquals(setOf(a.id, b.id), f.servidor.keys); assertTrue(s.acabou)
    }
    /* ---------- grupos e conflito ---------- */
    @Test fun ordemDosGrupos() { val d = objeto("items" to emptyList<String>(), "groups" to listOf("casa" to "Casa", "aula" to "Aula", "viag" to "Viagem").map { objeto("id" to it.first, "name" to it.second, "color" to "gold") })
        assertEquals(listOf("aula", "casa", "viag"), gruposEmOrdem(d).map { it.id }); val o = arrumarGrupos(d, listOf("viag", "aula", "casa")); assertEquals(listOf("viag", "aula", "casa"), gruposEmOrdem(o).map { it.id }); assertEquals("gold", gruposEmOrdem(o)[0].txt("color"))
        assertEquals(listOf("viag", "aula", "casa", "novo"), gruposEmOrdem(o.com("groups" to JsonArray(listOf(objeto("id" to "novo", "name" to "Antes")) + o["groups"]!!.jsonArray))).map { it.id }) }
    @Test fun conflitoGuardaAsDuasEDeixaEscolher() {
        val b = "um\ndois\ntrês\nquatro"; val n = gravarNota(listOf(nota(b.replace("três", "três B"))), "n", "T", b, "T", b.replace("três", "três A").replace("um", "UM"), 9, null).itens.single()
        assertEquals("UM\ndois\ntrês A\ntrês B\nquatro", n.txt("body")); val c = conflitosDaNota(n).single(); assertEquals(listOf("três A", "três B", "três A\ntrês B"), listOf(c.a, c.b, n.txt("body").substring(c.inicio, c.fim))); assertEquals(5L, c.em)
        assertEquals(listOf("UM\ndois\ntrês A\nquatro", "UM\ndois\ntrês B\nquatro", n.txt("body")), Escolha.entries.map { resolverConflito(n, c, it, 10).txt("body") }); for (e in Escolha.entries) resolverConflito(n, c, e, 10).let { assertNull(it["conf"]); assertEquals(1, it.int("futuro")) }
        assertTrue(conflitosDaNota(n.com("body" to "UM\ndois\ntrês C\nquatro")).isEmpty()) // ele já mexeu ali
    }
    @Test fun `dois aparelhos sem rede mudam a mesma nota e nada se perde`() = runTest {
        val sv = ServidorFalso(); val a = Sincronia(sv, Memoria()); val b = Sincronia(sv, Memoria()); val corpo = "um\ndois\ntrês"
        a.mudar("notes") { objeto("items" to listOf(nota(corpo)), "groups" to emptyList<String>()) }; a.sincronizar(); b.sincronizar()
        fun escreve(s: Sincronia, x: String, em: Long) = s.mudarItens("notes") { l -> l.map { it.com("body" to x, "updated" to em) } }
        escreve(a, "um A\ndois\ntrês\nquatro", 20); escreve(b, "um B\ndois\ntrês!", 30); a.sincronizar(); b.sincronizar(); a.sincronizar()
        fun la(s: Sincronia) = s.docs.value["notes"]!!["items"]!!.jsonArray.single().jsonObject
        assertEquals(la(a), la(b)); val t = la(a).txt("body"); for (x in listOf("um A", "um B", "dois", "três!", "quatro")) assertTrue(x in t, "$x em $t"); val c = conflitosDaNota(la(a)); assertTrue(c.isNotEmpty() && c[0].a == "um B" && c[0].b == "um A" && c[0].em == 20L, "$t ${la(a)["conf"]}")
        // resolvido num aparelho, resolvido nos dois
        a.mudarItens("notes") { l -> l.map { resolverConflito(it, conflitosDaNota(it)[0], Escolha.A, 40) } }; a.sincronizar(); b.sincronizar(); assertEquals(la(a), la(b)); assertFalse("um A" in la(b).txt("body")); assertEquals(c.size - 1, conflitosDaNota(la(b)).size)
    }
    @Test fun `proposta aceita sem rede num aparelho some do outro`() = runTest {
        val sv = ServidorFalso(); val a = Sincronia(sv, Memoria()); val b = Sincronia(sv, Memoria()); a.mudar("notes") { objeto("items" to listOf(nota(base)), "groups" to emptyList<String>()) }; a.mudar("propostas") { objeto("items" to listOf(prop("$base\n- [ ] Pilha"))) }; a.sincronizar(); b.sincronizar()
        val p = propostaDaNota(b.docs.value["propostas"]!!["items"]!!.jsonArray.map { it.jsonObject }, "n")!!; b.mudarItens("notes") { aceitarProposta(it, p, 50) }; b.mudarItens("propostas") { l -> l.filter { it.id != p.id } }; a.mudarItens("notes") { l -> l.map { it.com("body" to "Antes de tudo\n" + it.txt("body")) } }
        b.sincronizar(); a.sincronizar(); b.sincronizar(); for (s in listOf(a, b)) { assertTrue(s.docs.value["propostas"]!!["items"]!!.jsonArray.isEmpty()); val t = s.docs.value["notes"]!!["items"]!!.jsonArray[0].jsonObject.txt("body"); assertEquals("Antes de tudo\n$base\n- [ ] Pilha", t) }
    }
    /** A tela diz "neste celular, 10:12" e "no computador, 10:20": as duas horas e o aparelho vão escritos no conflito. */
    @Test fun `o conflito diz de onde e de quando veio cada versao`() { val era = ESTE_APARELHO; try { ESTE_APARELHO = "celular"
        val d = { c: String, q: Long -> objeto("items" to listOf(objeto("id" to "n", "title" to "t", "body" to c, "updated" to q))) }; val r = juntarNotas(d("um\ndois", 5), d("um\ndois meu", 30), d("um\ndois dele", 20), d("um\ndois meu", 30))["items"].lista()!![0].obj()!!
        val c = conflitosDaNota(r).single(); assertEquals(setOf("dois meu", "dois dele"), setOf(c.a, c.b)); assertEquals(20L, c.em); assertEquals(30L, c.quandoA); assertEquals("celular", c.aparelhoA); assertEquals("dois meu", c.a)
        // de um app que não conhece os campos: continua valendo, só não sabe dizer
        val velho = r.com("conf" to listOf(objeto("a" to c.a, "b" to c.b, "em" to 20))); conflitosDaNota(velho).single().let { assertEquals(0L, it.quandoA); assertEquals("", it.aparelhoA) }
    } finally { ESTE_APARELHO = era } }
}
