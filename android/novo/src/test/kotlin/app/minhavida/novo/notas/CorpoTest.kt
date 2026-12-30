package app.minhavida.novo.notas

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

/** Escrever na nota, tecla a tecla, sem tela. O esperado vem do ESPEC.md das Notas e do que qualquer editor faz. "|" é o cursor. */
class CorpoTest {
    private val PARATY = "Ir na quinta à noite e voltar na segunda cedo. De ônibus são seis horas, saindo do Tietê.\n## Levar\n- [x] Capa de chuva\n- [ ] Tênis velho\n## Barco\nSai às 10h do cais e volta às 15h."
    private val FECHA = "O que a Bia pediu, na ordem:\n1. Conferir a base\n2. Refazer o gráfico\n  - com a cor do relatório\n3. Mandar para revisão\n> Só muda o texto se a diretoria pedir.\n| Mês | Meta | Feito |\n|---|---|---|\n| Outubro | 120 | 118 |"
    /** A mão dele: o texto, o cursor e as teclas. */
    private class Mao(md: String) { var c = lerCorpo(md); var a = c.texto.length; var b = a; var forte: Boolean? = null; var solto: Estilo? = null
        fun em(t: String, depois: Boolean = false): Mao { a = c.texto.indexOf(t).also { require(it >= 0) { "sem \"$t\" em ${c.texto}" } } + if (depois) t.length else 0; b = a; return this }
        fun marca(t: String): Mao { em(t); b = a + t.length; return this }
        private fun poe(p: Passo) { c = p.corpo; solto = p.solto; a = p.cursor; b = a; confere(c) }
        fun digita(s: String): Mao { for (x in s) { poe(c.digitar(a, b, x.toString(), if (a == b) a else -1, forte, solto = solto)) }; return this }
        fun cola(s: String): Mao { poe(c.digitar(a, b, s, if (a == b) a else -1, colado = true)); return this }
        fun troca(t: String, por: String): Mao { val k = c.texto.indexOf(t); poe(c.digitar(k, k + t.length, por, a)); return this }
        fun apaga(n: Int = 1): Mao { repeat(n) { if (a != b) poe(c.digitar(a, b, "", -1)) else if (a > 0) poe(c.digitar(a - 1, a, "", a)) }; return this }
        fun del(): Mao { if (b < c.texto.length) poe(c.digitar(a, a + 1, "", a)); return this }
        val md get() = c.md()
        val vista get() = StringBuilder(c.texto).insert(a, "|").toString().replace(OBJETO, '□') }
    companion object { fun confere(c: Corpo) { assertEquals("linhas", c.texto.count { it == '\n' } + 1, c.linhas.size); c.linhas.forEachIndexed { i, l -> if (l.tipo == Tipo.OBJ) assertEquals(OBJETO.toString(), c.linha(i)) else assertFalse("objeto numa linha ${l.tipo}: $c", OBJETO in c.linha(i)) }; for (m in c.marcas) assertTrue("$m em ${c.texto.length}", m.ini in 0 until m.fim && m.fim <= c.texto.length) } }

    /* ---------- ler e guardar ---------- */
    @Test fun `abrir e fechar nao muda uma letra`() { for (md in listOf(PARATY, FECHA, "", "\n", "a\n\n\nb\n", "* um\n+ dois\n### Três ###\n1) a\n1) b\n7. c", "**a** __b__ *c* _d_ ~~e~~ `f` [g](https://h.com) https://i.com", "  texto recuado", "```\nval x = 1\n\n- nada\n```\nfim", "![Foto](imagem:img_abc?800x600)\n![Áudio](audio1)", "```\nsem fim", "- [x]sem espaço\n-sem\n#sem", "2*3*4 e a_b_c", "\ttab\n\t- item")) { val c = lerCorpo(md); confere(c); assertEquals(md, c.md()) } }
    @Test fun `as marcas nao aparecem`() { val c = lerCorpo(PARATY); assertEquals("Ir na quinta à noite e voltar na segunda cedo. De ônibus são seis horas, saindo do Tietê.\nLevar\nCapa de chuva\nTênis velho\nBarco\nSai às 10h do cais e volta às 15h.", c.texto); assertEquals(listOf(Tipo.P, Tipo.H, Tipo.CX, Tipo.CX, Tipo.H, Tipo.P), c.linhas.map { it.tipo }); assertEquals(listOf(true, false), c.linhas.filter { it.tipo == Tipo.CX }.map { it.ok }) }
    @Test fun `lista dentro de lista, citacao e tabela`() { val c = lerCorpo(FECHA); assertEquals(listOf(Tipo.P, Tipo.OL, Tipo.OL, Tipo.LI, Tipo.OL, Tipo.CIT, Tipo.OBJ), c.linhas.map { it.tipo }); assertEquals(1, c.linhas[3].nivel); assertEquals(listOf(0, 1, 2, 0, 3, 0, 0), c.numeros().toList()); assertEquals("| Mês | Meta | Feito |\n|---|---|---|\n| Outubro | 120 | 118 |", c.linhas[6].cru) }
    @Test fun `negrito, link e codigo viram trechos`() { val c = lerCorpo("a **b c** d [e](https://f.com) `g` ~~h~~ *i*"); assertEquals("a b c d e g h i", c.texto); assertEquals(setOf("b c" to Estilo.NEGRITO, "e" to Estilo.LINK, "g" to Estilo.CODIGO, "h" to Estilo.RISCADO, "i" to Estilo.ITALICO), c.marcas.map { c.texto.substring(it.ini, it.fim) to it.estilo }.toSet()); assertEquals("https://f.com", c.marcas.first { it.estilo == Estilo.LINK }.url) }
    @Test fun `conta com asterisco nao e italico`() = assertEquals(emptyList<Marca>(), lerCorpo("2*3*4").marcas)

    /* ---------- escrever ---------- */
    @Test fun `escrever muda so a linha escrita`() = assertEquals(PARATY.replace("- [ ] Tênis velho", "- [ ] Tênis bem velho"), Mao(PARATY).em(" velho").digita(" bem").md)
    @Test fun `enter continua a lista e a caixa nasce desmarcada`() { val m = Mao("- [x] Capa").digita("\nBota"); assertEquals("- [x] Capa\n- [ ] Bota", m.md); assertEquals("Capa\nBota|", m.vista) }
    @Test fun `enter no item vazio sai da lista, um passo por vez`() { val m = Mao("- a\n  - b").digita("\n"); assertEquals("- a\n  - b\n  - ", m.md); m.digita("\n"); assertEquals("- a\n  - b\n- ", m.md); m.digita("\n"); assertEquals("- a\n  - b\n", m.md); m.digita("c"); assertEquals("- a\n  - b\nc", m.md) }
    @Test fun `enter depois do titulo volta a ser texto`() = assertEquals("## Levar\ncapa", Mao("## Levar").digita("\ncapa").md)
    @Test fun `enter no meio parte a linha`() { val m = Mao("- um dois").em(" dois", true).em("dois").digita("\n"); assertEquals("- um \n- dois", m.md); assertEquals("um \n|dois", m.vista) }
    @Test fun `enter no comeco abre espaco acima e nao mexe na linha`() { val m = Mao("## Levar\n- [x] Capa").em("Levar").digita("\n"); assertEquals("\n## Levar\n- [x] Capa", m.md); m.em("Capa").digita("\n"); assertEquals("\n## Levar\n- [ ] \n- [x] Capa", m.md); assertEquals("\nLevar\n\n|Capa", m.vista) }
    @Test fun `numeros se acertam quando a lista muda`() { assertEquals("1. a\n2. x\n3. b", Mao("1. a\n2. b").em("a", true).digita("\nx").md); assertEquals("O que a Bia pediu, na ordem:\n1. Conferir a base\n2. Mandar para revisão", Mao("O que a Bia pediu, na ordem:\n1. Conferir a base\n2. Refazer\n3. Mandar para revisão").marca("Refazer\n").apaga().md) }
    @Test fun `apagar no comeco tira o recuo, depois a marca, e so entao junta`() { val m = Mao("texto\n  - item").em("item"); m.apaga(); assertEquals("texto\n- item", m.md); m.apaga(); assertEquals("texto\nitem", m.md); m.apaga(); assertEquals("textoitem", m.md); assertEquals("texto|item", m.vista) }
    @Test fun `del no fim junta a de baixo sem a marca`() = assertEquals("umdois", Mao("um\n- dois").em("um", true).del().md)
    @Test fun `apagar um trecho de varias linhas junta as pontas`() { val m = Mao(PARATY); m.a = m.c.texto.indexOf("Levar") + 2; m.b = m.c.texto.indexOf("velho"); m.apaga(); assertEquals("Ir na quinta à noite e voltar na segunda cedo. De ônibus são seis horas, saindo do Tietê.\n## Levelho\n## Barco\nSai às 10h do cais e volta às 15h.", m.md) }
    @Test fun `apagar tudo deixa a nota vazia e pronta`() { val m = Mao(PARATY); m.a = 0; m.b = m.c.texto.length; m.apaga(); assertEquals("", m.c.texto); m.digita("oi"); assertTrue(m.md, m.md.endsWith("oi")) }

    /* ---------- escreveu a marca ---------- */
    @Test fun `traco, caixa, jogo da velha, numero e maior viram formato`() { for ((t, md) in listOf("- a" to "- a", "* a" to "- a", "[] a" to "- [ ] a", "[ ] a" to "- [ ] a", "# a" to "# a", "## a" to "## a", "1. a" to "1. a", "> a" to "> a")) { val m = Mao("").digita(t); assertEquals(t, md, m.md); assertEquals("a|", m.vista) } }
    @Test fun `no meio da frase o traco e so um traco`() = assertEquals("de 10 - 12", Mao("").digita("de 10 - 12").md)
    @Test fun `dentro da lista, colchete vira caixa`() = assertEquals("- a\n- [ ] b", Mao("- a").digita("\n[] b").md)
    @Test fun `asteriscos digitados viram negrito e somem`() { val m = Mao("").digita("vai **sair** hoje"); assertEquals("vai sair hoje|", m.vista); assertEquals("vai **sair** hoje", m.md) }
    @Test fun `italico, riscado e codigo digitados`() { assertEquals("*a* ~~b~~ `c` d", Mao("").digita("*a* ~~b~~ `c` d").md); assertEquals("a b c d|", Mao("").digita("*a* ~~b~~ `c` d").vista); assertEquals("2*3*4", Mao("").digita("2*3*4").md); assertEquals(emptyList<Marca>(), Mao("").digita("2*3*4").c.marcas); assertEquals("a_b_c", Mao("").digita("a_b_c").vista.dropLast(1)) }
    @Test fun `link digitado vira link`() { val m = Mao("").digita("ver [o site](https://a.com/b) já"); assertEquals("ver o site já|", m.vista); assertEquals("ver [o site](https://a.com/b) já", m.md) }

    /* ---------- negrito e formato pela barra ---------- */
    @Test fun `negrito no trecho marcado, e de novo tira`() { val m = Mao("na terça, 19 cedo").marca("terça, 19"); m.c = m.c.estilo(m.a, m.b, Estilo.NEGRITO, true); assertEquals("na **terça, 19** cedo", m.md); assertTrue(m.c.tem(m.a, m.b, Estilo.NEGRITO)); m.c = m.c.estilo(m.a + 2, m.b, Estilo.NEGRITO, false); assertEquals("na **te**rça, 19 cedo", m.md) }
    @Test fun `negrito em varias linhas fecha em cada uma`() { val m = Mao("- um\n- dois"); assertEquals("- **um**\n- **dois**", m.c.estilo(0, m.c.texto.length, Estilo.NEGRITO, true).md()) }
    @Test fun `escrever no fim do negrito continua, desligado para`() { assertEquals("**ab** c", Mao("**a** c").em("a", true).digita("b").md); val m = Mao("**a** c").em("a", true); m.forte = false; assertEquals("**a**b c", m.digita("b").md) }
    @Test fun `negrito ligado antes de escrever`() { val m = Mao("ver ").also { it.forte = true }.digita("isto"); assertEquals("ver **isto**", m.md) }
    @Test fun `escrever no fim do link nao entra no link`() = assertEquals("[a](https://b.com)x", Mao("[a](https://b.com)").digita("x").md)
    @Test fun `corretor troca a palavra e guarda o estilo`() { assertEquals("**amanhã** cedo", Mao("**amanha** cedo").troca("amanha", "amanhã").md); assertEquals("- [ ] Tênis", Mao("- [ ] Tenis").troca("Tenis", "Tênis").md) }
    @Test fun `espaco na ponta do negrito nao quebra o markdown`() { val m = Mao("a bc d").marca("bc "); assertEquals("a **bc** d", m.c.estilo(m.a, m.b, Estilo.NEGRITO, true).md()) }
    @Test fun `titulo, topico, caixa e lista pela barra, e de novo volta`() { val c = lerCorpo("um\ndois\ntrês"); val x = c.formatar(0, c.texto.length, Tipo.CX); assertEquals("- [ ] um\n- [ ] dois\n- [ ] três", x.md()); assertEquals("um\ndois\ntrês", x.formatar(0, x.texto.length, Tipo.CX).md()); assertEquals("um\n## dois\ntrês", c.formatar(4, 4, Tipo.H).md()); assertEquals("1. um\n2. dois\ntrês", c.formatar(0, 5, Tipo.OL).md()); assertEquals("trocar de lista guarda o passo", "- a\n  1. b", lerCorpo("- a\n  - b").formatar(2, 2, Tipo.OL).md()) }
    @Test fun `recuo vai ate dois passos`() { var c = lerCorpo("- a\n- b"); c = c.recuar(2, 3, 1)!!; assertEquals("- a\n  - b", c.md()); c = c.recuar(2, 3, 1)!!; assertNull(c.recuar(2, 3, 1)); c = c.recuar(2, 3, -1)!!.recuar(2, 3, -1)!!; assertNull(c.recuar(2, 3, -1)); assertEquals("- a\n- b", c.md()); assertNull(lerCorpo("texto").recuar(0, 0, 1)) }
    @Test fun `marcar a caixa muda so ela`() = assertEquals(PARATY.replace("- [ ] Tênis", "- [x] Tênis"), lerCorpo(PARATY).marcar(3).md())

    /* ---------- colar e copiar ---------- */
    @Test fun `colar texto de varias linhas`() { val m = Mao("antes depois").em("depois").cola("um\ndois "); assertEquals("antes um\ndois depois", m.md); assertEquals("antes um\ndois |depois", m.vista) }
    @Test fun `colar na lista faz itens`() = assertEquals("- a\n- um\n- dois", Mao("- a\n- ").cola("um\ndois").md)
    @Test fun `colar markdown vira formato`() { val m = Mao("").cola("## Título\n- a\n- [x] b\nfim **forte**"); assertEquals("Título\na\nb\nfim forte|", m.vista); assertEquals("## Título\n- a\n- [x] b\nfim **forte**", m.md) }
    @Test fun `colar no meio de uma linha com lista dentro`() = assertEquals("ab\n- c\n- dx", Mao("ax").em("x").cola("b\n- c\n- d").md)
    @Test fun `copiar leva a formatacao e colar devolve`() { val c = lerCorpo(FECHA); val s = c.mdDe(0, c.texto.length); assertEquals(FECHA, s); assertEquals(FECHA, Mao("").cola(s).md); assertEquals("a **b**", lerCorpo("- xa **b** c").mdDe(1, 4)); assertEquals("- a\n- b", lerCorpo("- a\n- b\n- c").mdDe(0, 3)) }
    @Test fun `colar o que o windows copia`() = assertEquals("a\nb\nc", Mao("").cola("a\r\nb\r\nc").md)

    /* ---------- imagem e tabela ---------- */
    private val IMG = "![Foto](imagem:img_x?800x600)"
    @Test fun `imagem entra numa linha so dela e sobra onde escrever`() { val p = lerCorpo("um\ndois").inserir(2, IMG); confere(p.corpo); assertEquals("um\n$IMG\ndois", p.corpo.md()); val q = lerCorpo("um").inserir(1, IMG); assertEquals("um\n$IMG\n", q.corpo.md()); assertEquals(q.corpo.texto.length, q.cursor); assertEquals("$IMG\n", lerCorpo("").inserir(0, IMG).corpo.md()) }
    @Test fun `escrever colado na imagem abre linha`() { assertEquals("$IMG\noi", Mao(IMG).digita("oi").md); val m = Mao("$IMG\nfim"); m.a = 0; m.b = 0; m.digita("oi"); assertEquals("oi\n$IMG\nfim", m.md) }
    @Test fun `apagar logo abaixo da imagem tira a imagem, e o texto fica`() { val m = Mao("um\n$IMG\ndois").em("dois").apaga(); assertEquals("um\ndois", m.md); assertEquals("um\n|dois", m.vista) }
    @Test fun `apagar a linha vazia acima da imagem`() { val m = Mao("um\n\n$IMG"); m.a = 4; m.b = 4; m.apaga(); assertEquals("um\n$IMG", m.md) }
    @Test fun `trocar e tirar a tabela`() { val c = lerCorpo(FECHA); assertEquals(FECHA.replace("118", "119"), c.trocarObjeto(6, c.linhas[6].cru.replace("118", "119")).md()); assertEquals(FECHA.substringBefore("\n| Mês"), c.trocarObjeto(6, "").md()); val d = lerCorpo("$IMG\nfim"); assertEquals("fim", d.trocarObjeto(0, "").md()); assertEquals("", lerCorpo(IMG).trocarObjeto(0, "").md()) }
    @Test fun `enderecos soltos`() { val s = "ver https://a.com/b, e (http://c.org)."; assertEquals(listOf("https://a.com/b", "http://c.org"), enderecosEm(s).map { s.substring(it) }) }

    /* ---------- o que ninguém escreveria à mão ---------- */
    /** Milhares de teclas sorteadas: o texto bate com o de um editor simples, e guardar e abrir de novo dá a mesma nota. */
    @Test fun `teclas sorteadas nao estragam a nota`() { val partes = listOf("a", "bê", "c ", " ", "Zé", "12", ".", "ç", "😀"); var feitas = 0
        for (semente in 1..400) { val r = Random(semente); var c = lerCorpo(listOf(PARATY, FECHA, "", "$IMG\n- a\n$IMG", "**x y** z\n1. a\n2. b\n  1. c")[semente % 5]); val passos = ArrayList<String>()
            repeat(60) { val n = c.texto.length; val a = r.nextInt(n + 1); val b = if (r.nextInt(3) == 0) r.nextInt(a, minOf(n, a + 30) + 1) else a; val antes = c
                try { c = when (r.nextInt(12)) { 0, 1, 2, 3 -> partes.random(r).let { x -> passos += "poe $a,$b '$x'"; c.digitar(a, b, x, if (a == b) a else -1, listOf(null, true, false).random(r)).also { p -> assertTrue("cursor", p.cursor in 0..p.corpo.texto.length) }.corpo }; 4 -> { passos += "enter $a,$b"; c.digitar(a, b, "\n", if (a == b) a else -1).corpo }; 5, 6 -> if (a == b) { if (a == 0) c else { passos += "apaga $a"; c.digitar(a - 1, a, "", a).corpo } } else { passos += "apaga $a,$b"; c.digitar(a, b, "", -1).corpo }
                    7 -> { val t = Tipo.entries.filter { it != Tipo.OBJ }.random(r); passos += "formata $a,$b $t"; c.formatar(a, b, t) }; 8 -> { passos += "estilo $a,$b"; if (a < b) c.estilo(a, b, Estilo.entries.filter { it != Estilo.LINK && it != Estilo.CODIGO }.random(r), r.nextBoolean()) else c }; 9 -> { passos += "recua"; c.recuar(a, b, if (r.nextBoolean()) 1 else -1) ?: c }
                    10 -> { val s = listOf("um\ndois", "- a\n- b", "## T\n$IMG", IMG, "x").random(r); passos += "cola $a,$b '$s'"; c.digitar(a, b, s, if (a == b) a else -1, colado = true).also { p -> assertTrue("cursor ${p.cursor}", p.cursor in 0..p.corpo.texto.length) }.corpo }; else -> { passos += "imagem $a"; c.inserir(a, IMG).also { assertTrue(it.cursor in 0..it.corpo.texto.length) }.corpo } }
                    confere(c); val md = c.md(); assertEquals("guardar e guardar de novo", md, lerCorpo(md).md()); feitas++
                } catch (e: Throwable) { throw AssertionError("semente $semente, antes $antes\n${passos.takeLast(3)}\nmd=${antes.md()}", e) } } }
        assertTrue(feitas > 20000) }
    /** Só letras e espaços, sem nada que pareça marca: abrir de novo mostra o mesmo texto, com os mesmos tipos. */
    @Test fun `o que ele ve e o que volta`() { for (semente in 1..300) { val r = Random(semente); var c = lerCorpo(PARATY)
        repeat(40) { val n = c.texto.length; val a = r.nextInt(n + 1); c = when (r.nextInt(5)) { 0, 1 -> c.digitar(a, a, "xyz"[r.nextInt(3)].toString(), a).corpo; 2 -> c.digitar(a, a, "\n", a).corpo; 3 -> if (a > 0) c.digitar(a - 1, a, "", a).corpo else c; else -> c.formatar(a, a, listOf(Tipo.H, Tipo.LI, Tipo.CX, Tipo.OL, Tipo.CIT).random(r)) } }
        val v = lerCorpo(c.md()); assertEquals("semente $semente", c.texto, v.texto); assertEquals(c.linhas.map { Triple(it.tipo, it.nivel, it.ok) }, v.linhas.map { Triple(it.tipo, it.nivel, it.ok) }) } }
    @Test fun `diferenca minima`() { assertEquals(Triple(2, 3, "x"), diferenca("abcd", "abxd")); assertEquals(Triple(1, 1, "a"), diferenca("aab", "aaab", 1)); assertEquals(Triple(3, 3, ""), diferenca("abc", "abc")) }
    /** Nota de 200 mil letras: uma tecla custa bem menos que um quadro. */
    @Test fun `nota longa responde na hora`() { val md = (1..4000).joinToString("\n") { "- [ ] item $it com **negrito** e mais um pouco de texto" }; val c0 = lerCorpo(md); assertTrue(c0.texto.length > 120000); var c = c0; repeat(200) { c = c.digitar(60000, 60000, "a", 60000).corpo }; val t = System.nanoTime(); repeat(50) { c = c.digitar(60000, 60000, "a", 60000).corpo; c.linhaDe(60001) }; val ms = (System.nanoTime() - t) / 5e7; println("tecla em nota longa: %.2f ms".format(ms)); assertTrue("uma tecla levou $ms ms", ms < 8) }
}
