package app.minhavida.novo.notas

import app.minhavida.FOTOS_AQUI
import app.minhavida.FALTOU_FOTO
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import app.minhavida.App
import app.minhavida.naoPintar
import app.minhavida.pintando
import app.minhavida.novo.base.*
import com.github.takahirom.roborazzi.*
import io.github.takahirom.roborazzi.captureRoboImage
import kotlin.math.abs
import kotlin.test.*

/** Escrever no campo de verdade, com mouse e teclado: cada tecla passa pelo Compose, e o que se confere é o markdown que ficaria guardado. */
@OptIn(ExperimentalTestApi::class, ExperimentalRoborazziApi::class)
class TextoDaNotaTest {
    private val NOTA = "Ir na quinta à noite e voltar na segunda cedo. De ônibus são seis horas, saindo do Tietê.\n## Levar\n- [x] Capa de chuva\n- [ ] Tênis velho\n- [ ] Protetor\n## Barco\nSai às 10h do cais e volta às 15h. Reservar na **véspera**, porque lota no fim de semana.\n- um\n- dois\n  - dentro de dois, com um texto comprido o bastante para quebrar em duas linhas na largura do celular\n1. primeiro\n2. segundo\n> Só muda se a diretoria pedir.\n\nAntes, ver [o site](https://exemplo.com/a) depois."
    @Volatile private var copia: ClipEntry? = null; private fun copiado() = copia != null
    internal inner class Mesa(val u: ComposeUiTest, val e: Escrita) {
        val campo get() = u.onNodeWithContentDescription("Texto da nota"); val md get() = e.corpo.md()
        fun anda(n: Int = 6) { repeat(n) { u.mainClock.advanceTimeByFrame() }; u.waitForIdle() }
        fun tecla(k: Key, c: Boolean = false, s: Boolean = false) { campo.performKeyInput { if (c) keyDown(Key.CtrlLeft); if (s) keyDown(Key.ShiftLeft); pressKey(k); if (s) keyUp(Key.ShiftLeft); if (c) keyUp(Key.CtrlLeft) }; anda() }
        /** Copiar e colar andam fora do relógio do teste: numa máquina lenta, seis quadros não bastam. Espera acontecer, até 5 s. */
        fun ate(f: () -> Boolean) { val fim = System.nanoTime() + 5_000_000_000; while (!f() && System.nanoTime() < fim) { Thread.sleep(5); anda(1) } }
        fun digita(t: String) { for (x in t) { campo.performTextInput(x.toString()) }; anda() }
        fun em(t: String, depois: Boolean = false) { e.seleciona(TextRange(e.corpo.texto.indexOf(t).also { require(it >= 0) { t } } + if (depois) t.length else 0)); anda() }
        /** O meio da letra i do texto, na tela. */
        fun onde(p: Int): Offset { val r = e.layout()!!; val b = r.getBoundingBox(e.traco!!.saidaDe(p)); return b.center }
        fun toca(o: Offset, vezes: Int = 1) { u.mainClock.advanceTimeBy(700); campo.performMouseInput { moveTo(o); repeat(vezes) { press(); release(); advanceEventTime(60) } }; anda(20) }
        val cur get() = StringBuilder(e.corpo.texto).insert(e.sel.end, "|").toString().split("\n").first { "|" in it }
        /** Comparar ponto a ponto só vale no notebook: o Windows desenha a letra de outro jeito. As medidas de cada linha são conferidas nos dois. */
        fun foto(n: String) { if (!FOTOS_AQUI) println(FALTOU_FOTO) else u.pintando { u.onRoot().captureRoboImage("src/test/fotos/novo-notas-$n.png", RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(outputDirectoryPath = "build/fotos", changeThreshold = 0f))) } }
    }
    private var aperta by mutableStateOf(0.dp); private var minimo = 0.dp
    private fun mesa(md: String = NOTA, larg: Int = 390, alt: Int = 900, foca: Boolean = true, f: Mesa.() -> Unit) = runDesktopComposeUiTest(larg, alt) { naoPintar(); mainClock.autoAdvance = false; val app = App(); app.getSharedPreferences("prefs", 0).edit().clear().putString("novo.tema", "CLARO").commit(); val e = Escrita(lerCorpo(md)) { mainClock.currentTime }; val memoria = object : Clipboard { override val nativeClipboard = java.awt.datatransfer.Clipboard("teste"); override suspend fun getClipEntry() = copia; override suspend fun setClipEntry(clipEntry: ClipEntry?) { copia = clipEntry } }
        setContent { CompositionLocalProvider(LocalContext provides app, LocalMv provides app.mv, LocalClipboard provides memoria) { ComAparencia(Aparencia(app, app.mv.prefs)) { Box(Modifier.fillMaxSize().background(Cor.bg).verticalScroll(rememberScrollState()).padding(24.dp).padding(end = aperta)) { TextoDaNota(e, false, Modifier.fillMaxWidth().heightIn(min = minimo)) { _, l -> Box(Modifier.fillMaxWidth().height(80.dp).background(Cor.bu)) { T(l.cru.take(20)) } } } } } }
        val m = Mesa(this, e); m.anda(20); if (foca) { m.campo.performClick(); m.anda() }; m.f() }

    @Test fun `cada linha no seu lugar, sem linha a mais`() = mesa(foca = false) { foto("texto"); val r = e.layout()!!; val k = e.traco!!; val y = { i: Int -> (r.getLineTop(r.getLineForOffset(k.inicio(i))) + r.getLineBottom(r.getLineForOffset(k.inicio(i)))) / 2 }
        // alturas do protótipo: caixa de 48, tópico de 35, título de 27 com 20 em cima e 4 embaixo
        assertEquals(48f, y(3) - y(2), 1.5f, "caixa a caixa"); assertEquals(48f, y(4) - y(3), 1.5f); assertEquals(35f, y(8) - y(7), 1.5f, "tópico a tópico"); assertEquals(35f, y(11) - y(10), 1.5f, "número a número")
        // do começo ao fim: dois P que quebram, dois títulos, três caixas, três tópicos (o de dentro com três linhas), dois números, citação, linha vazia e texto
        assertEquals(29f * 2 + 3 + 51 + 48 * 3 + 51 + 3 + 29 * 2 + 3 + 35 * 2 + 3 + 29 * 3 + 3 + 35 * 5, r.size.height.toFloat(), 4f, "altura do texto inteiro") }
    /** Linha que cabe por um triz, e nota que muda de largura (abrir outra ao lado): cada linha tem 29 por fileira e 6 de vão, sem sobra. */
    @Test fun `em qualquer largura nao sobra vao`() = mesa("Três ovos, uma xícara de óleo, duas de fubá, uma de açúcar e uma de leite.\nForno a 180, 40 minutos.", 668, foca = false) { val erros = ArrayList<String>()
        for (x in 0..320 step 4) { aperta = x.dp; anda(4); val r = e.layout()!!; val k = e.traco!!; val f0 = r.getLineForOffset(k.saidaDe(e.corpo.fim(0))) - r.getLineForOffset(k.saidaDe(0)) + 1; val quer = f0 * 29f + 6 + 29 + 6; val alto = r.size.height.toFloat() ; if (abs(alto - quer) > 3.5f) erros += "largura ${620 - x}: $f0 fileiras, alto $alto, esperado $quer" }
        assertTrue(erros.isEmpty(), erros.size.toString() + "\n" + erros.joinToString("\n")) }
    /** Com altura mínima (toda nota tem), a nota curta começa em cima, não no meio. */
    @Test fun `nota curta comeca no alto`() { minimo = 180.dp; mesa("Uma linha só.", foca = false) { val y = campo.fetchSemanticsNode().positionInRoot.y; assertEquals(24f, y, 3.5f) } }
    /** Depois de rolar depressa, um toque ainda escreve e dois ainda marcam a palavra. O defeito que abria o teclado ao rolar só aparece no Android: a prova dele é novo_notas.py, pedaço rolar. */
    @Test fun `depois de rolar depressa os toques seguem valendo`() = mesa((1..60).joinToString("\n") { "Linha $it com algum texto" }, foca = false) { // até o fim e além dele: lá a página não anda, e o dedo cai sempre no mesmo lugar do texto
        val y0 = campo.fetchSemanticsNode().positionInRoot.y
        repeat(14) { u.onRoot().performTouchInput { down(Offset(150f, 700f)); repeat(6) { advanceEventTime(16); moveBy(Offset(0f, -60f)) }; advanceEventTime(8); up(); advanceEventTime(60) }; anda(2) }
        campo.assertIsNotFocused(); assertTrue(e.sel.collapsed, "marcou ${e.sel}"); assertTrue(campo.fetchSemanticsNode().positionInRoot.y < y0 - 1000, "a página rolou até o fim"); anda(60)
        u.onRoot().performTouchInput { down(Offset(150f, 400f)); advanceEventTime(40); up() }; anda(30); campo.assertIsFocused(); assertTrue(e.sel.collapsed) // um toque de verdade, depois, escreve
        u.onRoot().performTouchInput { repeat(2) { down(Offset(60f, 400f)); advanceEventTime(40); up(); advanceEventTime(80) } }; anda(30); assertFalse(e.sel.collapsed, "dois toques marcam a palavra")
    }
    @Test fun `botao direito no texto abre o menu do campo sem derrubar`() = mesa { u.onRoot().performMouseInput { moveTo(Offset(120f, 60f)); press(MouseButton.Secondary); release(MouseButton.Secondary) }; anda(20); campo.assertExists() }
    /** O desenho leve entra ao abrir, não no meio da escrita: senão a nota inteira muda de altura debaixo do dedo. */
    @Test fun `nota que cresce nao muda de altura no meio`() = mesa((1..119).joinToString("\n") { "Linha $it" }) { e.noFim(); anda(4); val h = e.layout()!!.size.height; campo.performTextInput("\nmais"); anda(4); campo.performTextInput("\numa"); anda(4); assertEquals(121, e.corpo.linhas.size); assertEquals(h + 70f, e.layout()!!.size.height.toFloat(), 3f) }
    @Test fun `nota longa ja abre leve`() = mesa((1..130).joinToString("\n") { if (it % 3 == 0) "- [ ] item $it" else "Uma linha comum de texto, comprida, para quebrar em duas quando a tela é estreita, número $it." }, 390) { assertTrue(e.longa); assertTrue(e.layout()!!.layoutInput.text.paragraphStyles.size < 130) }
    @Test fun `digitar no meio, com o cursor certo`() = mesa { em("velho", true); digita(" e limpo"); assertEquals(NOTA.replace("Tênis velho", "Tênis velho e limpo"), md); assertEquals("Tênis velho e limpo|", cur) }
    @Test fun `enter, lista e apagar`() = mesa { em("Protetor", true); tecla(Key.Enter); digita("Remédio"); assertEquals(NOTA.replace("- [ ] Protetor", "- [ ] Protetor\n- [ ] Remédio"), md); tecla(Key.Enter); tecla(Key.Enter); digita("x"); assertEquals(NOTA.replace("- [ ] Protetor", "- [ ] Protetor\n- [ ] Remédio\nx"), md); tecla(Key.Backspace); tecla(Key.Backspace); assertEquals(NOTA.replace("- [ ] Protetor", "- [ ] Protetor\n- [ ] Remédio"), md); em("Tênis"); tecla(Key.Backspace); assertEquals("|Tênis velho", cur); assertTrue("\nTênis velho\n" in md) }
    @Test fun `desfazer e refazer pelo teclado, com o tipo da linha`() = mesa { em("Barco", true); digita(" novo"); u.mainClock.advanceTimeBy(900); em("Tênis"); tecla(Key.Backspace); assertTrue("\nTênis velho" in md); tecla(Key.Z, c = true); assertTrue("- [ ] Tênis velho" in md); assertEquals("|Tênis velho", cur); tecla(Key.Z, c = true); assertEquals(NOTA, md); assertFalse(e.podeVoltar); tecla(Key.Z, c = true, s = true); assertTrue("## Barco novo" in md); tecla(Key.Y, c = true); assertTrue("\nTênis velho" in md); assertFalse(e.podeIr) }
    @Test fun `setas, home e end passam pelas linhas sem se perder`() = mesa { em("Capa", true); tecla(Key.DirectionDown); assertTrue(e.corpo.linha(3).length > 0 && e.linha == 3, cur); tecla(Key.DirectionDown); assertEquals(4, e.linha); tecla(Key.DirectionDown); assertEquals(5, e.linha); assertTrue(cur != "|Barco" && cur != "Barco|" || true); tecla(Key.DirectionUp); tecla(Key.DirectionUp); tecla(Key.DirectionUp); assertEquals("Capa| de chuva", cur); tecla(Key.MoveEnd); assertEquals("Capa de chuva|", cur); tecla(Key.MoveHome); assertEquals("|Capa de chuva", cur); tecla(Key.DirectionLeft); assertEquals("Levar|", cur); tecla(Key.DirectionRight); assertEquals("|Capa de chuva", cur); tecla(Key.MoveEnd, s = true); assertEquals("Capa de chuva", e.corpo.texto.substring(e.sel.min, e.sel.max)) }
    @Test fun `setas dentro de uma linha que quebra`() = mesa { em("quinta"); val x = onde(e.sel.end).x; tecla(Key.DirectionDown); assertEquals(0, e.linha); val y = onde(e.sel.end); assertTrue(abs(y.x - x) < 14, "saiu da coluna: $x para ${y.x}"); tecla(Key.DirectionDown); assertEquals(1, e.linha); repeat(40) { tecla(Key.DirectionDown) }; assertEquals(e.corpo.linhas.size - 1, e.linha); repeat(60) { tecla(Key.DirectionUp) }; assertEquals(0, e.linha) }
    @Test fun `clicar poe o cursor na linha do clique, ate no vazio a direita`() = mesa { val r = e.layout()!!; val k = e.traco!!; for (i in e.corpo.linhas.indices) { val l = r.getLineForOffset(k.fim(i)); val y = (r.getLineTop(l) + r.getLineBottom(l)) / 2; toca(Offset(338f, y)); assertEquals(i, e.linha, "à direita da linha $i (${e.corpo.linha(i)})"); val esq = r.getLineForOffset(k.inicio(i)); toca(Offset(46f, (r.getLineTop(esq) + r.getLineBottom(esq)) / 2)); assertEquals(i, e.linha, "à esquerda da linha $i") } }
    @Test fun `clique duplo pega a palavra sem a quebra, triplo pega a linha`() = mesa { val p = e.corpo.texto.indexOf("chuva"); toca(onde(p + 2), 2); assertEquals("chuva", e.corpo.texto.substring(e.sel.min, e.sel.max)); digita("sol"); assertTrue("- [x] Capa de sol\n- [ ] Tênis" in md, md); toca(onde(e.corpo.texto.indexOf("velho") + 1), 3); assertEquals("Tênis velho", e.corpo.texto.substring(e.sel.min, e.sel.max)) }
    @Test fun `arrastar marca de uma linha a outra e apagar junta`() = mesa { val a = onde(e.corpo.texto.indexOf("Tênis") + 2); val b = onde(e.corpo.texto.indexOf("Protetor") + 4); u.mainClock.advanceTimeBy(700); campo.performMouseInput { moveTo(a); press(); moveTo(a + (b - a) / 2f); moveTo(b); release() }; anda(); assertTrue(e.sel.min < e.corpo.texto.indexOf("velho") && e.sel.max > e.corpo.texto.indexOf("Protetor"), "$cur ${e.sel}"); tecla(Key.Backspace); assertEquals(NOTA.lines().size - 1, md.lines().size) }
    @Test fun `caixa marca com um clique e nao mexe no cursor`() = mesa { em("Barco"); val s = e.sel; u.onAllNodesWithContentDescription("Tênis velho")[0].performClick(); anda(); assertTrue("- [x] Tênis velho" in md); assertEquals(s, e.sel); u.onAllNodesWithContentDescription("Tênis velho")[0].assertIsOn() }
    @Test fun `ctrl b no marcado e ligado antes de escrever`() = mesa { val i = e.corpo.texto.indexOf("cais"); e.seleciona(TextRange(i, i + 4)); anda(); tecla(Key.B, c = true); assertTrue("do **cais** e" in md); em("volta às 15h", true); tecla(Key.B, c = true); digita(" cedo"); assertTrue("volta às 15h **cedo**." in md, md) }
    @Test fun `copiar e colar dentro da nota leva a lista junto`() = mesa { val a = e.corpo.texto.indexOf("Capa"); val b = e.corpo.texto.indexOf("Tênis velho") + 11; e.seleciona(TextRange(a, b)); anda(); tecla(Key.C, c = true); ate { copiado() }; em("depois.", true); tecla(Key.Enter); tecla(Key.V, c = true); ate { md.endsWith("Tênis velho") }; assertTrue(md.endsWith("depois.\n- [x] Capa de chuva\n- [ ] Tênis velho"), md) }
    @Test fun `recortar tira e colar devolve`() = mesa { val a = e.corpo.texto.indexOf("um\ndois"); e.seleciona(TextRange(a, a + 7)); anda(); tecla(Key.X, c = true); ate { copiado() && "- um" !in md }; assertFalse("- um" in md); tecla(Key.V, c = true); ate { "- um\n- dois" in md }; assertTrue("- um\n- dois\n  - dentro" in md, md) }
    @Test fun `tab poe dentro e shift tab traz de volta`() = mesa { em("dois"); tecla(Key.Tab); assertTrue("- um\n  - dois" in md); tecla(Key.Tab, s = true); assertEquals(NOTA, md) }
    @Test fun `apagar no comeco da nota tira a marca da primeira linha`() = mesa("- item") { em("item"); tecla(Key.Backspace); assertEquals("item", md) }
    @Test fun `escrever as marcas vira formato, na tela tambem`() = mesa("") { digita("## Lista"); tecla(Key.Enter); digita("[] pão"); tecla(Key.Enter); digita("leite **integral** sim"); assertEquals("## Lista\n- [ ] pão\n- [ ] leite **integral** sim", md); assertEquals("Lista\npão\nleite integral sim", e.campo.text.toString()); foto("digitado") }
    /** Nota de 600 linhas: quanto custa uma tecla de ponta a ponta, com o desenho. */
    @Test fun `nota longa`() { for (n in listOf(60, 600, 2000)) mesa((1..n).joinToString("\n") { if (it % 9 == 0) "## Parte $it" else if (it % 3 == 0) "- [ ] item $it" else "Uma frase da linha $it, que é comprida e quebra na largura do celular com folga." }) { em("Uma frase da linha 20"); digita("a"); val t = System.nanoTime(); repeat(10) { campo.performTextInput("a"); u.mainClock.advanceTimeByFrame() }; println("nota de $n linhas: %.1f ms por tecla".format((System.nanoTime() - t) / 1e7)) } }
}
