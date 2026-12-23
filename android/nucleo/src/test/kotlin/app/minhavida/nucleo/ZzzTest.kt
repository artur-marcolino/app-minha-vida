package app.minhavida.nucleo

import kotlinx.serialization.json.*
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.*

/** Contas do ZZZ contra o JavaScript original (tools/paridade-zzz.mjs) e o que as telas gravam. */
class ZzzTest {
    private val sp = ZoneId.of("America/Sao_Paulo")
    private val c by lazy { ZzzCatalogo.de { n -> generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "public/zzz/$n") }.first { it.exists() }.readText() } }
    private fun JsonObject.itens(k: String) = this[k]!!.jsonArray.map { it.jsonObject }
    private fun mapa(o: JsonElement?) = o!!.jsonObject.map { (k, v) -> k.toInt() to v.jsonPrimitive.double }.toMap()

    @Test fun catalogo() {
        assertEquals(65, c.agentes.size); assertEquals(106, c.motores.size); assertEquals(43, c.bangboos.size); assertEquals(32, c.discos.size)
        assertEquals("denny", c.fonte(10)?.chave); assertEquals(false, c.fonte(100941)?.farmavel); assertNull(c.fonte(999))
    }

    @Test fun paridadeDaConta() {
        val todos = casos("zzz"); assertTrue(todos.size > 100)
        for ((i, x) in todos.withIndex()) {
            val agora = x.longo("agora"); val conta = ZzzConta(x.itens("doc"), agora); val onde = "caso $i"
            x["bat"]!!.jsonObject.let { e -> val b = zzzBateria(conta.cfg, c.regras, agora)
                assertEquals(listOf(e.int("cur"), e.int("max"), e.longo("fullAt"), e.longo("ms"), e.txt("src") == "hoyolab", e.txt("txt")), listOf(b.atual, b.max, b.cheiaEm, b.faltaMs, b.daConta, zzzHoraCheia(b.cheiaEm, agora, sp)), "$onde bateria") }
            x["resets"]!!.jsonObject.let { e -> val r = zzzResets(c.regras, conta.cal, agora)
                assertEquals(listOf(e.longo("d"), e.longo("w"), e.longo("s"), e.longo("a"), e.sim("sync")), listOf(r.diario, r.semanal, r.shiyu, r.deadly, r.daConta), "$onde resets") }
            val teto = zzzTeto(conta.interKnot, c).nivelMax; assertEquals(x.int("teto"), teto, onde)
            val time = conta.equipes(teto).single(); val falta = zzzFaltaParaEquipe(time, conta, c)
            assertEquals(mapa(x["mats"]), falta.toMap(), "$onde materiais da equipe")
            val a0 = conta.itens.first { it.txt("tipo") == "ag" }.int("aid")
            assertEquals(mapa(x["agente"]), zzzFaltaParaAgente(c.agente[a0]!!, conta.agente(a0), ZzzAlvos(teto, 11, 6, teto), c).toMap(), "$onde materiais do agente")
            val e = x["plano"]!!.jsonObject; val p = zzzPlanoDeFarm(falta, conta, c, agora, LocalDate.parse(x.txt("hoje")))
            assertEquals(mapa(e["need"]), p.falta, "$onde falta"); assertEquals(e.int("total"), p.bateria, onde); assertEquals(e.int("porDia"), p.porDia, onde)
            assertEquals(e["grupos"]!!.jsonArray.map { it.jsonPrimitive.content }, p.grupos.keys.toList(), onde)
            assertEquals(e.itens("tarefas").map { listOf(it.txt("id"), it.txt("t"), it.txt("g"), it.txt("m"), it.txt("l"), it.num("q"), it.int("r"), it.int("b"), it.int("p"), it.sim("f"), it.txt("c")) }, p.tarefas.map { listOf(it.id, it.titulo, it.grupo, it.modo, it.local, it.qtd, it.lutas, it.bateria, it.prio, it.farmavel, zzzPassoCurto(it.titulo)) }, "$onde tarefas")
            assertEquals(e.itens("dias").map { d -> listOf(d.int("dia"), d.txt("data"), d.int("usada"), d["passos"]!!.jsonArray.map { s -> s.jsonArray.let { Triple(it[0].jsonPrimitive.content, it[1].jsonPrimitive.int, it[2].jsonPrimitive.int) } }) }, p.dias.map { d -> listOf(d.dia, d.data.iso, d.usada, d.passos.map { Triple(it.titulo, it.lutas, it.bateria) }) }, "$onde dias")
            val ags = time.agentes.mapNotNull { c.agente[it] }
            assertEquals(x["sinergia"]!!.jsonArray.map { it.jsonPrimitive.content }, ags.map { zzzSinergia(it, ags).name }, "$onde sinergia")
            assertEquals(x.itens("banners").map { b -> listOf(b.txt("id"), b.txt("t"), b["m"]!!.jsonArray.map { it.jsonPrimitive.int }, b.txt("n"), b.txt("f")) }, conta.banners(c).map { listOf(it.id, it.titulo, it.motoresS, it.nota, zzzFase(it, agora).name) }, "$onde banners")
            val s = x["sinais"]!!.jsonObject; val t = ZzzTiros(conta.gacha); val o = zzzObjetivo(conta, conta.banners(c), agora)
            assertEquals(listOf(s.int("tiros"), s.int("certo"), s.int("suave"), s.int("garantido")), listOf(t.agora, t.ateCerto, t.ateSuave, t.ateGarantido), "$onde tiros")
            assertEquals(s.num("total") == null, o == null, "$onde objetivo")
            if (o != null) assertEquals(listOf(s.int("extra"), s.int("total"), s.int("dias"), s.int("membro"), s.int("eventos"), s.int("falta90"), s.int("faltaG")), listOf(o.extra, o.total, o.dias, o.diasMembro, o.polyEventos, o.faltaCerto, o.faltaGarantido), "$onde objetivo")
            if (conta.meusAgentes.isNotEmpty()) assertEquals(x.txt("csv"), zzzCsv(conta, c), "$onde csv")
        }
    }
    @Test fun paridadePityEFalta() {
        for (x in casos("zzz-pity")) assertEquals(x["r"]!!.jsonArray.map { it.jsonPrimitive.contentOrNull }, zzzTiroDoS(x.itens("l").map { ZzzPuxada(it.id, it.int("tp"), it.txt("rk"), "", "", 0, "") }))
        for (x in casos("zzz-falta")) assertEquals(x.txt("r"), zzzFalta(x.longo("ms")))
    }
    @Test fun paridadePlanos() {
        for ((i, x) in casos("planos").withIndex()) {
            val agora = x.longo("agora"); val u = PlanosUso(x["uso"].obj()); val onde = "caso $i"
            assertEquals(x.txt("titulo") to x.txt("texto"), u.previsao(agora, sp), onde); assertEquals(x.txt("dica"), u.dica(agora, sp), onde); assertEquals(x.txt("ha"), planosHa(u.coletado, agora), onde)
            assertEquals(x.itens("planos").map { p -> listOf(p.txt("nome"), p.txt("sub"), p.sim("limite"), p.txt("erro"), p.sim("semUso"), p["janelas"]!!.jsonArray.map { j -> j.jsonArray.map { it.jsonPrimitive.content } }) },
                u.planos.map { p -> listOf(p.nome, p.detalhe, p.noLimite, p.erro ?: "", p.semUso, if (p.erro != null || p.semUso) emptyList() else p.visiveis.map { listOf(it.longo, it.curto, "${it.pct}%", it.quandoRenova(agora, sp)) }) }, onde)
        }
        assertEquals("Sem leitura de uso", PlanosUso(null).previsao(0).first)
        val u = PlanosUso(objeto("coletado" to "2026-12-22T12:00:00Z", "planos" to emptyList<Any>())); val t = u.coletado!!
        assertFalse(u.velha(t + 30 * 60_000)); assertTrue(u.velha(t + 31 * 60_000))
    }
    /** A linha do plano na conversa: nunca mostra número de janela que já renovou. */
    @Test fun mostradorDaConversa() {
        fun uso(erro: String = "", vararg j: JsonObject) = objeto("coletado" to "2026-12-23T14:00:00Z", "planos" to listOf(objeto("id" to "gpt", "nome" to "ChatGPT", "janelas" to listOf(objeto("id" to "5h", "usado" to 99))), objeto("id" to "claude", "nome" to "Claude (Hermes)", "erro" to erro, "janelas" to j.toList())))
        val j5 = objeto("id" to "5h", "nome" to "Sessão (5 h)", "usado" to 12.6, "renova" to "2026-12-23T15:20:00Z"); val sem = objeto("id" to "semana", "nome" to "Semana", "usado" to 91, "renova" to "2026-12-28T07:00:00Z"); val fable = objeto("id" to "semana-fable", "nome" to "Semana (Fable)", "usado" to 32, "renova" to "2026-12-28T07:00:00Z")
        val t = zzzInstante("2026-12-23T14:05:00Z")!!; val h = 3_600_000L
        val m = mostradorDoPlano(uso("", j5, sem, fable), t, sp)
        assertEquals(listOf(MarcaDoPlano("5h", "5h", "5 horas", 13, "renova 12:20", "até 12:20"), MarcaDoPlano("semana", "sem.", "semana", 91, "renova seg. 04:00", "até seg.")), m.marcas)
        assertEquals("", m.idade); assertEquals(listOf(false, true), m.marcas.map { it.alto })
        assertEquals("Uso do plano Claude: 5 horas em 13%, renova 12:20; semana em 91%, renova seg. 04:00", m.descricao)
        // computador desligado: a janela de 5 horas já renovou, a da semana ainda vale, com a idade à vista
        val v = mostradorDoPlano(uso("", j5, sem), t + 3 * h, sp)
        assertEquals(listOf(null, 91), v.marcas.map { it.pct }); assertEquals(listOf("renovou 12:20", "renova seg. 04:00"), v.marcas.map { it.renova }); assertEquals("", v.marcas[0].ate); assertEquals("há 3 h 5 min", v.idade)
        // nada que sirva: tudo renovado, leitura com erro, plano ausente, sem uso nenhum
        for (x in listOf(mostradorDoPlano(uso("", j5, sem), t + 9 * 24 * h, sp), mostradorDoPlano(uso("fora", j5), t, sp), mostradorDoPlano(uso(""), t, sp), mostradorDoPlano(null, t, sp), mostradorDoPlano(objeto("planos" to emptyList<Any>()), t, sp))) { assertTrue(x.marcas.isEmpty()); assertEquals("Uso do plano Claude: sem leitura", x.descricao) }
        // na renovação do dia, a hora basta; sem horário, só o número
        assertEquals("até 04:00", mostradorDoPlano(uso("", sem), zzzInstante("2026-12-28T05:00:00Z")!!, sp).marcas[0].ate)
        assertEquals(listOf(40, ""), mostradorDoPlano(uso("", objeto("id" to "5h", "usado" to 40)), t, sp).marcas[0].let { listOf(it.pct, it.renova + it.ate) })
    }

    private val agora = 1_800_000_000_000L
    private val ficha = ZzzFormAgente(true, 45, 4, 2, 3, listOf(8, 3, 4, 9, 7), 14140, 50, 1, 31000, 31300, 33600, 0, false)
    @Test fun salvarAgente() {
        val l = zzzSalvarAgente(listOf(objeto("id" to "wp:14140", "tipo" to "wp", "wid" to 14140, "owned" to false, "lv" to 60, "ref" to 1, "qty" to 2, "obt" to 1)), 1401, ficha)
        val a = l.first { it.id == "ag:1401" }; assertEquals(45, a.int("lv")); assertEquals("[8,3,4,9,7]", a["sk"].toString()); assertEquals("andamento", a.txt("dst"))
        val w = l.first { it.id == "wp:14140" }; assertTrue(w.sim("owned")); assertEquals(60, w.int("lv")); assertEquals(2, w.int("qty")); assertEquals(1, w.int("obt"))
    }
    @Test fun agenteDaContaSoMudaAsMetas() {
        val antes = objeto("id" to "ag:1401", "tipo" to "ag", "aid" to 1401, "owned" to true, "src" to "hoyolab", "lv" to 30, "sk" to listOf(1, 1, 1, 1, 1), "detAt" to 5)
        val a = zzzSalvarAgente(listOf(antes), 1401, ficha.copy(prontos = true)).single()
        assertEquals(antes.com("d4g" to 33600, "d2g" to 0, "dst" to "pronto"), a)
    }
    @Test fun gravacoesPreservamOResto() {
        val l = listOf(objeto("id" to "cfg", "bat" to 100, "batAt" to agora - 3_600_000, "novidade" to "x", "inv" to objeto("10" to 5, "11" to 7), "gacha" to objeto("poly" to 9)), objeto("id" to "outro"))
        fun cfg(r: List<JsonObject>) = r.first { it.id == "cfg" }.also { assertEquals("x", it.txt("novidade")); assertEquals(l[1], r[1]) }
        assertEquals(70, cfg(zzzSomarBateria(l, -40, c.regras, agora)).int("bat")) // 100 + 10 da hora que passou - 40
        assertEquals(240, cfg(zzzPorBateria(l, 999, agora)).int("bat"))
        assertEquals("{\"10\":8}", cfg(zzzSalvarInventario(l, mapOf(10 to 8L, 11 to 0L), agora))["inv"].toString())
        assertEquals("{\"poly\":9,\"alvo\":\"b\"}", cfg(zzzMudarGacha(l, agora) { it.com("alvo" to "b") })["gacha"].toString())
        val d = zzzMarcarDiaria(l, "cafe", true, "2026-12-22", agora); assertTrue(zzzDiaria(cfg(d), "cafe", "2026-12-22")); assertFalse(zzzDiaria(cfg(d), "cafe", "2026-12-23")); assertFalse(zzzDiaria(cfg(d), "vhs", "2026-12-22"))
        val sem = zzzResets(c.regras, null, agora).semanal; val n = zzzMarcarCacas(l, 2, sem, agora); assertEquals(2, zzzCacas(cfg(n), sem)); assertEquals(0, zzzCacas(cfg(n), sem + 1))
        val w = zzzDesejar(zzzDesejar(l, "ag", 1401, 1, "M0", agora, "a"), "ag", 1401, 3, "", agora, "b"); assertEquals(listOf(3), ZzzConta(w).desejos.map { it.prio })
    }
    @Test fun contaVaziaGanhaConfiguracao() { val r = zzzSomarBateria(emptyList(), -40, c.regras, agora).single(); assertEquals("cfg", r.id); assertEquals(140, r.int("bat")); assertEquals(50, ZzzConta(emptyList()).interKnot) }
    @Test fun equipeEFarmSemRepetir() {
        val l = zzzSalvarEquipe(emptyList(), "tm:1", "  Fogo ", listOf(1601, 0, 1601, 1401), 54005, ZzzAlvos(60, 99, 6, 60)); val conta = ZzzConta(l, agora); val t = conta.equipes(60).single()
        assertEquals("Fogo", t.nome); assertEquals(listOf(1601, 1401), t.agentes); assertEquals(12, t.alvos.sk)
        val p = zzzPlanoDeFarm(zzzFaltaParaEquipe(t, conta, c), conta, c, agora, LocalDate.of(2027, 1, 15))
        val um = zzzTarefasDeFarm(t.nome, p.dias.take(1), emptyList()); assertTrue(um.isNotEmpty() && um.all { it.txt("title").startsWith("[ZZZ · Fogo] ") && it.txt("due") == "2027-01-15" })
        assertTrue(zzzTarefasDeFarm(t.nome, p.dias.take(1), um).isEmpty()); assertEquals(um.size, zzzTarefasDeFarm(t.nome, p.dias.take(1), um.map { it.com("done" to true) }).size)
    }
    @Test fun intervalosDaLeituraAutomatica() {
        val min = 60_000L; val cfg = objeto("syncAt" to 1, "syncNote" to objeto("at" to agora - 9 * min), "pullsAt" to agora - 14 * min)
        assertFalse(zzzRelerNota(cfg, 0, agora)); assertTrue(zzzRelerNota(cfg, 0, agora + min)); assertFalse(zzzRelerNota(cfg, agora, agora + min)); assertFalse(zzzRelerNota(cfg.com("syncAt" to 0), 0, agora + min))
        assertFalse(zzzRelerSinais(cfg, 0, agora)); assertTrue(zzzRelerSinais(cfg, 0, agora + min)); assertFalse(zzzRelerSinais(cfg.com("gacha" to objeto("syncAt" to agora)), 0, agora + min))
    }
}
