package app.minhavida.nucleo

import kotlinx.serialization.json.*
import java.io.File
import java.time.LocalDate
import kotlin.test.*

class HabitosTest {
    private val h = LocalDate.parse("2026-12-22")
    private fun perto(a: Double, b: JsonElement?, m: String) = assertEquals(b!!.jsonPrimitive.double, a, 1e-9, m)

    @Test fun contasIguaisAsDoWeb() {
        for (c in casos("habitos")) {
            val x = Habito(c["h"]!!.jsonObject, LocalDate.parse(c.txt("hoje"))); val r = c["r"]!!.jsonObject; val q = c.toString().take(900)
            assertEquals(r.txt("inicio"), x.inicio.iso, q)
            assertEquals(r.int("seq"), x.sequencia, "sequência $q"); assertEquals(r.int("recorde"), x.recorde, "recorde $q")
            assertEquals(r.int("reps"), x.repeticoes, q); assertEquals(r.sim("faltou"), x.faltou, "faltou $q")
            if (r["taxa"] is JsonNull) assertNull(x.constancia(), q) else perto(x.constancia()!!, r["taxa"], "constância $q")
            perto(x.forca, r["forca"], "força $q"); assertEquals(r.int("serie"), x.serie.size, q)
            assertEquals(r.txt("freq"), x.frequencia, q); assertEquals(r.txt("seqTxt"), x.emTexto(x.sequencia), q)
            for (d in r["dias"]!!.jsonArray.map { it.jsonObject }) {
                val dia = LocalDate.parse(d.txt("d")); val m = "$dia $q"
                perto(x.bruto(dia), d["bruto"], m); perto(x.parte(dia), d["parte"], m)
                assertEquals(listOf(d.sim("feito"), d.sim("previsto"), d.sim("devido"), d.int("semana")), listOf(x.feito(dia), x.previsto(dia), x.devido(dia), x.naSemana(dia)), m)
            }
        }
    }
    @Test fun gruposIguaisAosDoWeb() {
        for (c in casos("habitos-grupos")) {
            val dia = LocalDate.parse(c.txt("hoje")); val todos = habitos(c["L"]!!.jsonArray.map { it.jsonObject }, dia); val l = todos.filter { !it.arquivado }; val r = c["r"]!!.jsonObject
            assertEquals(r.sim("completo"), diaCompleto(todos, dia))
            if (l.isEmpty()) continue
            val s = porDiaDaSemana(l, dia)
            val esperado = r["semana"]!!.jsonArray.map { it.jsonPrimitive.content }
            if (esperado.isEmpty()) assertTrue(s.all { it == null }) else assertEquals(esperado, s.map { v -> if (v == null) "—" else "${Math.floor(v * 100 + .5).toInt()}%" })
            assertEquals(r["mapa"]!!.jsonArray.map { it.jsonArray.map { x -> x.jsonPrimitive.content } }, mapaDoAno(l, dia).map { m ->
                listOf(m.dia.iso, if (m.nivel < 0) "pre" else "l${m.nivel}", if (m.nivel < 0) "antes dos seus hábitos" else if (m.previstos == 0) "nenhum previsto" else "${m.feitos} de ${m.previstos} ${plural(m.previstos, "hábito")}")
            })
        }
    }
    @Test fun iconePeloNome() {
        val c = CatalogoHabitos(File("../app/src/main/assets/kobo/habitos.json").readText())
        for (x in casos("habitos-icones")) assertEquals(x.txt("r"), c.automatico(x.txt("t")), x.txt("t"))
        assertEquals("agua", c.escolhido(objeto("icon" to "\uD83D\uDCA7"))); assertEquals("estrela", c.de(objeto("name" to "xyz")))
        assertTrue(c.buscar("agua").any { it.id == "copo" }); assertTrue(c.buscar("zzzz").isEmpty()); assertEquals(c.icones.size, c.buscar("").size)
    }
    @Test fun registrarSoMexeNoDia() {
        val o = lerJson("""{"id":"a","name":"Água","goal":8,"start":"2026-12-01","log":{"2026-12-20":true,"2026-12-21":3},"novo":1}""").jsonObject
        val n = registrar(o, h, 5.0, h)
        assertEquals("5", n["log"]!!.jsonObject["2026-12-22"]!!.toString()); assertEquals("true", n["log"]!!.jsonObject["2026-12-20"].toString()); assertEquals(1, n.int("novo"))
        assertEquals("true", registrar(o.com("goal" to 0), h, 1.0, h)["log"]!!.jsonObject["2026-12-22"].toString())
        assertFalse("2026-12-21" in registrar(o, h.minusDays(1), 0.0, h)["log"]!!.jsonObject)
        // desfazer devolve o valor de antes, e desiste se o dia mudou de novo
        val m = registrar(o, h.minusDays(1), 8.0, h)
        assertEquals(o["log"], desfazerRegistro(m, h.minusDays(1), JsonPrimitive(8), JsonPrimitive(3))!!["log"])
        assertNull(desfazerRegistro(registrar(m, h.minusDays(1), 2.0, h), h.minusDays(1), JsonPrimitive(8), JsonPrimitive(3)))
    }
    @Test fun naoMarcaAntesDoInicioNemNoFuturo() {
        val x = Habito(objeto("id" to "a", "start" to "2026-12-20"), h)
        assertEquals(listOf(false, true, true, false), listOf(19, 20, 22, 23).map { x.podeMarcar(LocalDate.of(2026, 12, it)) })
        assertFalse(Habito(objeto("id" to "a", "start" to "2026-12-20", "arch" to 1), h).podeMarcar(h))
    }
    @Test fun mudarMetaMantemOFeito() {
        val o = lerJson("""{"id":"a","goal":2,"log":{"2026-12-20":2,"2026-12-21":1,"2026-12-22":true}}""").jsonObject
        assertEquals("""{"2026-12-20":true,"2026-12-21":1,"2026-12-22":true}""", editarHabito(o, mapOf("goal" to 5), h)["log"].toString())
        assertEquals(o["log"], editarHabito(o, mapOf("name" to "x"), h)["log"])
    }
    @Test fun marcos() {
        fun l(vararg d: Int) = habitos(listOf(objeto("id" to "a", "name" to "Ler", "start" to "2026-12-01", "log" to d.associate { "2026-12-$it" to true })), h)
        assertEquals("3 dias seguidos de Ler.", marco(l(20, 21), l(20, 21, 22), "a", h)); assertEquals("Dia completo! Todos os hábitos de hoje feitos.", marco(l(21), l(21, 22), "a", h)); assertNull(marco(l(22), l(22), "a", h))
    }
}
