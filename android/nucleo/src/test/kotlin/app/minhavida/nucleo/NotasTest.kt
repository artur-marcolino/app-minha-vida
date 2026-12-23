package app.minhavida.nucleo

import kotlinx.serialization.json.*
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.*

class NotasTest {
    @Test fun datasDaLista() {
        for (c in casos("notas-datas")) {
            val hoje = LocalDate.parse(c.txt("hoje")); val ms = LocalDate.parse(c.txt("dia")).atTime(LocalTime.parse(c.txt("hm"))).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val s = secaoDaNota(objeto("updated" to ms), hoje)
            assertEquals(c.txt("sec"), s.name.lowercase(), c.toString()); assertEquals(c.txt("lista"), dataDaNota(ms, s, hoje), c.toString())
            assertEquals(c.txt("fixa"), dataDaNota(ms, SecaoNotas.FIXADAS, hoje), c.toString()); assertEquals(c.txt("ed"), dataCompletaDaNota(ms, hoje), c.toString())
        }
        assertEquals("", dataDaNota(0, SecaoNotas.ANTES, LocalDate.of(2026, 1, 1)))
    }
    @Test fun nomes() { for (c in casos("notas-nomes")) { assertEquals(c.txt("nome"), arquivoDaNota(c.txt("t"))); assertEquals(c.txt("previa"), previaDaNota(c.txt("t").repeat(30))) } }
    @Test fun formatar() { for (c in casos("notas-formatar")) assertEquals(c.txt("r") to c.int("pos"), formatarLinha(c.txt("t"), c.int("p"), when (c.txt("f")) { "h" -> Formato.TITULO; "ul" -> Formato.LISTA; else -> Formato.CAIXA }), c.toString()) }

    /* ---------- markdown: o mesmo HTML do original ---------- */
    // texto e estilos, sem depender da ordem em que as tags se fecham
    private fun plano(l: List<Trecho>) = l.filter { it.texto.isNotEmpty() }.fold(ArrayList<Trecho>()) { a, t -> val u = a.lastOrNull(); if (u != null && u.copy(texto = "") == t.copy(texto = "")) a[a.lastIndex] = u.copy(texto = u.texto + t.texto) else a += t; a }
    private fun fila(b: List<Bloco>, out: MutableList<Any>) {
        for (x in b) when (x) {
            is Titulo -> { out += "h${x.nivel}"; out.add(plano(x.texto)) }
            is Paragrafo -> { out += "p"; out.add(plano(x.texto)) }
            is Codigo -> { out += "pre ${x.lingua}"; out += x.texto }
            is Divisoria -> out += "hr"
            is Citacao -> { out += "("; fila(x.blocos, out); out += ")" }
            is Tabela -> { out += "tabela"; for (l in listOf(x.cabeca) + x.linhas) { out += "tr"; l.forEachIndexed { i, c -> out += "td " + x.alinhar[i]; out.add(plano(c)) } } }
            is Lista -> { out += if (x.numerada) "ol ${x.inicio}" else "ul"; for (i in x.itens) { out += "li ${i.caixa}"; out.add(plano(i.texto)); fila(i.filhas, out); out += "/li" }; out += "/l" }
        }
    }
    /** Lê o HTML do original na mesma forma. */
    private fun doHtml(h: String): List<Any> {
        val out = ArrayList<Any>(); var t = ArrayList<Trecho>(); var n = 0; var i = 0; var r = 0; var c = false; var link: String? = null; var aberto = false
        fun des(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&")
        fun fecha() { if (aberto) { out.add(plano(t)); t = ArrayList(); aberto = false } }
        fun abre() { aberto = true }
        var pre = false
        for (m in Regex("<(/?)([a-z0-9]+)([^>]*)>|([^<]+)").findAll(h)) {
            val txt = m.groupValues[4]; if (txt.isNotEmpty()) { if (pre) out += des(txt) else t += Trecho(des(txt), n > 0, i > 0, r > 0, c, link); continue }
            val f = m.groupValues[1] == "/"; val a = m.groupValues[3]; val al = Regex("align:(\\w+)").find(a)?.groupValues?.get(1).let { when (it) { "center" -> Alinhar.CENTRO; "right" -> Alinhar.DIREITA; "left" -> Alinhar.ESQUERDA; else -> Alinhar.NENHUM } }
            when (val g = m.groupValues[2]) {
                "strong" -> n += if (f) -1 else 1; "em" -> i += if (f) -1 else 1; "del" -> r += if (f) -1 else 1
                "code" -> if (!pre) c = !f else if (f && out.last().toString().startsWith("pre ")) out += ""
                "a" -> link = if (f) null else des(Regex("href=\"([^\"]*)\"").find(a)!!.groupValues[1]); "br" -> t += Trecho("\n")
                "p", "h1", "h2", "h3", "h4", "h5", "h6" -> if (f) fecha() else { out += g; abre() }
                "hr" -> out += "hr"; "blockquote" -> out += if (f) ")" else "("
                "table" -> if (!f) out += "tabela"; "tr" -> if (!f) out += "tr"; "th", "td" -> if (f) fecha() else { out += "td $al"; abre() }
                "ul", "ol" -> if (f) { fecha(); out += "/l" } else { fecha(); out += if (g == "ul") "ul" else "ol ${Regex("start=\"(\\d+)\"").find(a)?.groupValues?.get(1) ?: 1}" }
                "li" -> if (f) { fecha(); out += "/li" } else { out += "li " + if ("md-task" in a) "#" else "null"; abre() }
                "input" -> out[out.lastIndex] = "li ${"checked" in a}"
                "pre" -> { pre = !f; if (!f) out += "pre " + Regex("data=\"([^\"]*)\"").find(a)!!.groupValues[1] }
            }
        }
        return out
    }
    @Test fun markdown() {
        var n = 0
        for (c in casos("markdown")) {
            val t = c.txt("t"); if (t.contains("\"simples") || "<b>" in t) continue
            val h = c.txt("r").replace(Regex("<div class=\"md-code-wrap\"><div class=\"md-code-head\"><span class=\"md-code-lang\">([^<]*)</span><button[^>]*>Copiar</button></div><pre class=\"md-pre\">"), "<pre data=\"$1\">").replace("</pre></div>", "</pre>").replace(Regex("</?(div|span)[^>]*>"), "")
            val veio = ArrayList<Any>().also { fila(lerMarkdown(semTitulo(t)), it) }
            assertEquals(doHtml(h).joinToString("\n"), veio.joinToString("\n"), "«$t»\n${c.txt("r")}"); n++
        }
        assertTrue(n > 1000)
    }
    @Test fun htmlViraTexto() { val p = lerMarkdown("<b>html</b> & \"aspas\"").single() as Paragrafo; assertEquals("<b>html</b> & \"aspas\"", p.texto.joinToString("") { it.texto }) }
    @Test fun linksSoSeguros() {
        fun l(s: String) = lerLinha(s).mapNotNull { it.link }
        assertEquals(listOf("https://a.com/x_(y)", "mailto:a@b.c"), l("[s](https://a.com/x_(y)) [m](mailto:a@b.c) [x](javascript:alert(1)) [d](data:text/html,1) [f](file:///etc) [i](intent://x) [t](tel:1)"))
        assertEquals(listOf("https://a.com"), l("<https://a.com>")); assertEquals(listOf("https://a.com/b"), l("\"https://a.com/b\"."))
    }
    @Test fun marcarCaixas() {
        val t = "# Lista\n- [ ] um\n- [x] dois\n  - [ ] três [ ]\n```\n- [ ] código\n```\n> - [ ] quatro\r\n\nfim"
        assertEquals("# Lista\n- [x] um\n- [x] dois\n  - [ ] três [ ]\n```\n- [ ] código\n```\n> - [ ] quatro\n\nfim", marcarCaixa(t, 0, true))
        assertTrue("- [ ] dois" in marcarCaixa(t, 1, false)); assertTrue("- [x] três [ ]" in marcarCaixa(t, 2, true)); assertTrue("> - [x] quatro" in marcarCaixa(t, 3, true)); assertEquals(t, marcarCaixa(t, 9, true))
    }

    /* ---------- gravar sem perder o que mudou em outro aparelho ---------- */
    @Test fun juntar() {
        val b = "um\ndois\ntrês\nquatro"
        assertEquals("um!\ndois\ntrês\nquatro\ncinco", juntarTexto(b, "um!\ndois\ntrês\nquatro", "$b\ncinco").run { assertFalse(conflito); texto })
        assertEquals("um\ntrês\nquatro!", juntarTexto(b, "um\ntrês\nquatro", "um\ndois\ntrês\nquatro!").run { assertFalse(conflito); texto })
        juntarTexto(b, "um\ndois A\ntrês\nquatro", "um\ndois B\ntrês\nquatro").run { assertTrue(conflito); assertEquals("um\ndois A\ndois B\ntrês\nquatro", texto) }
        assertEquals("x", juntarTexto(b, b, "x").texto); assertEquals("x", juntarTexto(b, "x", b).texto); juntarTexto("", "a", "b").run { assertTrue(conflito); assertTrue("a" in texto && "b" in texto) }
        // acaso: linha nova de qualquer lado nunca some
        val r = kotlin.random.Random(98)
        repeat(2000) {
            val x = List(r.nextInt(8)) { "l$it" }
            fun mexer(q: String) = x.toMutableList().also { l -> repeat(r.nextInt(4)) { n -> if (l.isNotEmpty() && r.nextBoolean()) l.removeAt(r.nextInt(l.size)) else l.add(r.nextInt(l.size + 1), "$q$n") } }
            val m = mexer("m"); val d = mexer("d"); val j = juntarTexto(x.joinToString("\n"), m.joinToString("\n"), d.joinToString("\n")).texto.split("\n")
            for (l in m + d) if (l !in x) assertTrue(l in j, "$x\n$m\n$d\n$j")
            for (l in x) if (l in m && l in d) assertTrue(l in j, "$x\n$m\n$d\n$j")
        }
    }
    @Test fun gravar() {
        val n = lerJson("""{"id":"a","title":"T","body":"um\ndois","pinned":true,"updated":1,"grp":"g","ex":1,"outro":7}""").jsonObject
        gravarNota(listOf(n), "a", "T", "um\ndois", "T", "um\ndois", 9, null).run { assertSame(n, itens.single()) }
        gravarNota(listOf(n), "a", "T", "um\ndois", "T2", "um\ndois", 9, null).itens.single().run { assertEquals("""{"id":"a","title":"T2","body":"um\ndois","pinned":true,"updated":9,"grp":"g","outro":7}""", toString()) }
        // o corpo mudou lá fora e aqui só o título: fica o corpo de lá
        gravarNota(listOf(n.com("body" to "de lá", "grp" to "h")), "a", "T", "um\ndois", "T2", "um\ndois", 9, null).run { assertEquals("de lá", corpo); assertEquals("h", itens.single().txt("grp")); assertFalse(conflito) }
        gravarNota(listOf(n.com("body" to "um\ndois\nlá")), "a", "T", "um\ndois", "T", "aqui\ndois", 9, null).run { assertEquals("aqui\ndois\nlá", corpo) }
        assertTrue(gravarNota(emptyList(), "n", "", "", " ", "\n", 9, objeto("pinned" to false)).itens.isEmpty())
        gravarNota(listOf(n), "n", "", "", "Nova", "", 9, objeto("pinned" to false)).run { assertEquals(listOf("n", "a"), itens.map { it.id }) }
    }
    @Test fun grupos() {
        val d = lerJson("""{"items":[{"id":"a","grp":"g"},{"id":"b","grp":"h"},{"id":"c","grp":"g"}],"groups":[{"id":"g","name":"Zê","color":"mint"},{"id":"h","name":"Água"},{"id":"x","name":" "}],"at":1}""").jsonObject
        assertEquals(listOf("h", "g"), gruposDeNotas(d).map { it.id })
        val s = apagarGrupo(d, "g"); assertEquals(listOf("", "h", ""), s["items"]!!.jsonArray.map { it.jsonObject.txt("grp") }); assertEquals(listOf("h"), gruposDeNotas(s).map { it.id })
        val mexido = s.com("items" to s["items"]!!.jsonArray.map { it.jsonObject.let { n -> if (n.id == "c") n.com("grp" to "h") else n } })
        devolverGrupo(mexido, d["groups"]!!.jsonArray[0].jsonObject, setOf("a", "c")).run { assertEquals(listOf("g", "h", "h"), this["items"]!!.jsonArray.map { it.jsonObject.txt("grp") }); assertEquals(2, gruposDeNotas(this).size) }
    }
    @Test fun ordem() { assertEquals(listOf("c", "b", "a"), ordenarNotas(listOf(objeto("id" to "a", "updated" to 1), objeto("id" to "b", "updated" to 2), objeto("id" to "c", "updated" to 0, "pinned" to true))).map { it.id }) }
    @Test fun cursor() { assertEquals(2, cursorDepois("abc", "abcd", 2)); assertEquals(5, cursorDepois("abc", "xxabc", 3)); assertEquals(0, cursorDepois("abc", "", 3)) }
}
