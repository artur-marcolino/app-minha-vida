package app.minhavida.nucleo

import kotlinx.serialization.json.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.*

/** O VR dá o mesmo resultado do protótipo, e sabe esperar pelo dia da recarga. */
class VrTest {
    private fun JsonElement?.n() = (this as JsonPrimitive).double
    private fun perto(e: Double, v: Double, m: String) = assertTrue(abs(e - v) <= 1e-9 * max(1.0, abs(e)), "$m: esperado $e, veio $v")
    private fun reg(id: String, dia: String, valor: Double, desc: String = "Almoço") = registroVr(id, valor, dia, desc)

    @Test fun igualAoPrototipo() {
        val vistos = HashSet<String>()
        for ((i, c) in casos("proto-vr").withIndex()) {
            val d = c["D"]!!.jsonObject; val e = c["v"]!!.jsonObject; val q = "caso $i"; val vr = d["vr"]!!.jsonObject; val hoje = d.txt("hoje")
            val lista = vr["registros"]!!.jsonArray.map { it.jsonObject } + JsonObject(vr - "registros").com("id" to "ajustes")
            val gastos = d["tx"]!!.jsonArray.map { it.jsonObject }.map { Gasto(it.id, it.txt("dia"), it.txt("desc"), it.num("valor")!!, it.txt("cat"), Natureza.de(it.txt("nat"))!!) }
            val v = vale(lista, gastos, hoje)!!
            assertEquals(listOf(e.txt("de"), e.txt("ate"), e.txt("acabou")), listOf(v.de, v.ate, v.acabou.orEmpty()), q); assertEquals(listOf("total", "passados", "faltam", "reg").map { e.int(it) }, listOf(v.total, v.passados, v.faltam, v.reg.size), q)
            for ((k, x) in listOf("credito" to v.credito, "veio" to v.veio, "gasto" to v.gasto, "saldo" to v.saldo, "porDia" to v.porDia, "ritmo" to v.ritmo, "chance" to v.chance, "sobra" to v.sobra, "fora" to v.fora, "foraMes" to v.foraMes, "vrMes" to v.vrMes)) perto(e.num(k)!!, x, "$q $k")
            assertEquals(e["fim"].lista()?.map { it.n().toInt() }, v.fim, q); assertEquals(e.txt("estado"), v.estado.name.lowercase(), q); assertEquals(e.num("parado")?.toInt(), v.parado, q); vistos += e.txt("estado")
            e["ciclos"]!!.jsonArray.map { it.jsonArray }.also { assertEquals(it.size, v.ciclos.size, q) }.forEachIndexed { j, a -> val y = v.ciclos[j]; assertEquals(listOf(a[0].jsonPrimitive.content, a[1].jsonPrimitive.content, a[5].jsonPrimitive.contentOrNull), listOf(y.de, y.ate, y.fim), "$q ciclo $j"); perto(a[2].n(), y.credito, "$q ciclo $j"); perto(a[4].n(), y.saldo, "$q ciclo $j") }
        }
        assertEquals(EstadoVr.entries.size, vistos.size, "os casos precisam passar por todos os estados: $vistos")
    }
    @Test fun semODiaDaRecargaNaoInventa() {
        var l = listOf(reg("a", "2026-12-28", 32.0)); assertNull(vale(l, emptyList(), "2026-12-29")); assertEquals(0.0, ajustesVr(l, "2026-12-29").valor); assertFalse(ajustesVr(ajustarVr(l, "2026-12-29", recarga = 5), "2026-12-29").sabeRecarga, "sem o valor não há conta"); assertFalse("valor" in ajustarVr(l, "2026-12-29", recarga = 5).last(), "nem número inventado gravado"); assertTrue(ajustesVr(l, "2026-12-29").acumula)
        l = ajustarVr(l, "2026-12-29", valor = 1800.0, recarga = 5); assertEquals("2026-12-28", ajustesVr(l, "2026-12-30").inicio); val v = vale(l, emptyList(), "2026-12-29")!!
        assertEquals(listOf("2026-12-05", "2027-01-05"), listOf(v.de, v.ate)); assertEquals(1768.0, v.saldo)
        // ele diz quanto o aplicativo mostra: a diferença entra e o saldo fica certo
        val a = acertoVr("s", v, 410.0, "2026-12-29")!!; assertEquals("Não registrado", a.txt("desc")); assertEquals(1358.0, a.valor()); val w = vale(l + a, emptyList(), "2026-12-29")!!; assertEquals(410.0, w.saldo); assertNull(acertoVr("t", w, 410.0, "2026-12-29"))
        assertEquals("Ajuste a favor", acertoVr("t", w, 500.0, "2026-12-29")!!.txt("desc")); assertEquals(500.0, vale(l + a + acertoVr("t", w, 500.0, "2026-12-29")!!, emptyList(), "2026-12-29")!!.saldo)
        l = ajustarVr(l, "2027-02-01", valor = 2000.0, acumula = false); assertEquals("2026-12-28", ajustesVr(l, "2027-02-01").inicio); assertEquals(5, ajustesVr(l, "2027-02-01").recarga); assertEquals(1, l.count { it.id == "ajustes" })
    }
    private fun JsonObject.valor() = num("valor")
    @Test fun repetidoNoBancoEAtalhos() {
        fun g(desc: String, valor: Double, banco: Boolean = true) = Gasto("g", "2027-01-08", desc, valor, "Restaurantes", Natureza.VARIA, doBanco = banco)
        val dia = "2027-01-08"
        assertNotNull(jaNoBanco(listOf(g("CANTINA X", 32.5)), 32.5, dia, "Almoço")); assertNull(jaNoBanco(listOf(g("CANTINA X", 32.0)), 32.0, dia, "Almoço")); assertNotNull(jaNoBanco(listOf(g("Almoco Ltda", 32.0)), 32.0, dia, "Almoço")); assertNull(jaNoBanco(listOf(g("CANTINA X", 32.5, false)), 32.5, dia, "Almoço"))
        val l = listOf(reg("1", "2027-01-01", 9.0, "Padaria"), reg("2", "2027-01-02", 30.0), reg("3", "2027-01-03", 33.0), reg("4", "2027-01-04", 200.0, "Mercado")); assertEquals(listOf("3", "1"), rapidosVr(l).map { it.id })
        val v = vale(ajustarVr(l, "2027-01-05", valor = 1800.0, recarga = 1), emptyList(), "2027-01-05")!!; assertEquals(listOf(0 to 1791.0, 1 to 1761.0, 2 to 1728.0, 3 to 1528.0), degrausVr(v))
    }
}
