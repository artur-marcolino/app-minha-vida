package app.minhavida.nucleo

import kotlinx.serialization.json.*
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Casos gerados pelo JavaScript original (tools/paridade.mjs). */
fun casos(nome: String): List<JsonObject> = lerJson(object {}.javaClass.getResource("/paridade/$nome.json")!!.readText()).jsonArray.map { it.jsonObject }

class ParidadeTest {
    @Test fun merge() {
        val todos = casos("merge")
        assertTrue(todos.size > 2000)
        for ((i, c) in todos.withIndex()) {
            val r = merge3(c["b"], c["m"], c["t"], null, Contexto(c.txt("mod"), c.sim("nb")))
            assertTrue(igual(r, c["r"]), "caso $i ${c.txt("mod")}\nb=${c["b"]}\nm=${c["m"]}\nt=${c["t"]}\nesperado=${c["r"]}\nveio=$r")
        }
    }
    @Test fun iguais() { for (c in casos("igual")) assertEquals(c.sim("r"), igual(c["a"], c["b"]), c.toString()) }
    @Test fun leituraRapida() {
        for (c in casos("rapida")) {
            val e = c["r"]!!.jsonObject
            assertEquals(TarefaRapida(e.txt("title"), e.txt("due"), e.int("prio"), e.txt("hora").ifEmpty { null }), lerTarefaRapida(c.txt("t"), LocalDate.parse(c.txt("h"))), "«${c.txt("t")}» em ${c.txt("h")}")
        }
    }
}
