package app.minhavida.nucleo

import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** As regras da Mesa do computador que não dependem de tela. */
class BancadaTest {
    private val hoje = LocalDate.of(2026, 12, 31); private fun em(d: Int, h: Int, m: Int = 0) = LocalDate.of(2026, 12, d).atTime(h, m).atZone(ZoneId.of("America/Sao_Paulo")).toInstant().toEpochMilli()

    @Test fun `as medidas mudam nos cortes da folha`() { assertEquals(listOf(ModoDaMesa.GAVETA, ModoDaMesa.PEQUENA, ModoDaMesa.PEQUENA, ModoDaMesa.PEQUENA, ModoDaMesa.MEDIA, ModoDaMesa.MEDIA, ModoDaMesa.LARGA, ModoDaMesa.LARGA), listOf(1099f, 1100f, 1366f, 1699f, 1700f, 2599f, 2600f, 3440f).map(ModoDaMesa::de)) }
    @Test fun `uma entrada por conversa, na ordem da ultima chegada`() { val l = listaDaMesa(listOf(NaLista("a1", "a", em(31, 9), false), NaLista("b1", "b", em(31, 10), true), NaLista("a2", "a", em(31, 11), false), NaLista("a0", "a", em(30, 9), false)), hoje)
        assertEquals(listOf("a2", "b1"), l.hoje.map { it.primeira.id }); assertEquals(listOf("a1", "a0"), l.hoje[0].resto.map { it.id }); assertTrue(l.antes.isEmpty()) }
    @Test fun `ontem e antes ficam por dia, e a nova nunca fica escondida ali`() { val l = listaDaMesa(listOf(NaLista("x", "x", em(30, 9), false), NaLista("y", "y", em(29, 9), false), NaLista("z", "z", em(29, 8), true), NaLista("w", "w", em(30, 8), false)), hoje)
        assertEquals(listOf("z"), l.hoje.map { it.primeira.id }); assertEquals(listOf("Ontem" to listOf("x", "w"), "29/12" to listOf("y")), l.antes.map { (d, e) -> d to e.map { it.primeira.id } }); assertEquals(3, l.quantasAntes) }
    @Test fun `ler nao muda a ordem`() { val a = listOf(NaLista("a", "a", em(31, 9), true), NaLista("b", "b", em(31, 8), true)); val b = a.map { NaLista(it.id, it.junto, it.em, false) }; assertEquals(listaDaMesa(a, hoje).hoje.map { it.primeira.id }, listaDaMesa(b, hoje).hoje.map { it.primeira.id }) }

    private fun p(id: String, partes: Int = 1, alto: Float = 100f) = PecaPorPor(id, partes, alto)
    private fun conferir(l: List<PecaPorPor>, n: Int): Map<String, LugarNaColuna> { val (r, alt) = lugaresNasColunas(l, n, 14f); assertEquals(l.map { it.id }.toSet(), r.keys); val q = l.map { it to r.getValue(it.id) }
        for ((x, a) in q) { assertTrue(a.c + x.partes.coerceAtMost(n) <= n); assertTrue(a.y + x.alto <= alt + .5f); for ((y, b) in q) if (x !== y) assertTrue(a.c + x.partes <= b.c || b.c + y.partes <= a.c || a.y + x.alto + 14 <= b.y + .5f || b.y + y.alto + 14 <= a.y + .5f, "${x.id} e ${y.id} se tocam") }; return r }
    @Test fun `vao mais alto, sem sobrepor`() { val r = conferir(listOf(p("a", alto = 200f), p("b"), p("c")), 2); assertEquals(0 to 0f, r["a"]!!.let { it.c to it.y }); assertEquals(1 to 0f, r["b"]!!.let { it.c to it.y }); assertEquals(1 to 114f, r["c"]!!.let { it.c to it.y }) }
    @Test fun `a aberta fica onde estava e a vizinha desce`() { val r = conferir(listOf(p("a"), p("b", 2, 300f), p("c")), 2); assertEquals(0f, r["b"]!!.y); assertEquals(314f, r["a"]!!.y); assertEquals(0f, conferir(listOf(p("a", 2, 300f), p("b")), 2)["a"]!!.y) }
    @Test fun `muitas abertas nao se tocam`() { val g = java.util.Random(7); repeat(300) { val n = 1 + g.nextInt(4); conferir(List(1 + g.nextInt(24)) { p("p$it", if (g.nextInt(4) == 0) minOf(2, n) else 1, 60f + g.nextInt(400)) }, n) } }

    @Test fun `isso com palavra inteira`() { for (x in listOf("refaz isso", "e esta?", "muda a cor dela", "Isso ficou bom")) assertTrue(falaDisso(x), x); for (x in listOf("processo novo", "gosto da festa", "compara as duas", "visitou")) assertTrue(!falaDisso(x), x) }
    @Test fun `o sinal da frente entra no titulo que tem o nome dela`() { val f = listOf(Frente("j", "j", "Jogo", "", "#000000", "JO"), Frente("e", "e", "Economia", "", "#000000", "EC")); val r = partesPorFrente("Começo.\n\n## 1. Jogo\nfoi\n\n### Outra coisa\nx\n\n## **Economia**\nvai\n```\n# Jogo\n```", f)
        assertEquals(listOf(null, "Jogo", "Economia"), r.map { it.first?.nome }); assertEquals("foi\n\n### Outra coisa\nx", r[1].second); assertTrue("# Jogo" in r[2].second); assertEquals(listOf(null to "sem título"), partesPorFrente("sem título", f)) }
    @Test fun `as marcas da Mesa somem do texto, tambem pela metade`() { for (x in listOf("Oi [[assunto: Chefe da fase]]", "Oi\n[[titulo: Jogo]]\n[[assunto: Chefe]]", "Oi\n[[assunto: Che", "Oi [[ass", "Oi [[destaque: arq_1 | nome: x", "Oi [[d", "Oi [[")) assertEquals("Oi", semMarcaTitulo(x), x); assertEquals("a lista [[1,2]] fica", semMarcaTitulo("a lista [[1,2]] fica")); assertEquals("Oi", semMarcadores("Oi\n[[assunto: x y z]]")) }
}
