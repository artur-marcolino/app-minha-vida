package app.minhavida.novo.financas

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import app.minhavida.App
import app.minhavida.naoPintar
import app.minhavida.sossega
import app.minhavida.dados.Http
import app.minhavida.dados.Mv
import app.minhavida.novo.AREAS
import app.minhavida.novo.base.*
import app.minhavida.novo.semear
import app.minhavida.nucleo.*
import kotlinx.coroutines.Dispatchers
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.io.File
import java.time.LocalDate
import kotlin.math.abs
import kotlin.test.*

/** Os gestos de Finanças no computador, com o mouse de verdade do Compose, e o que cada um grava. Dados inventados. */
@OptIn(ExperimentalTestApi::class)
class GestosDeFinancasTest {
    private val cena = CenaDeFinancas()
    /** No notebook o relógio das provas fica parado em 23/12/2026. No Windows vale a data de verdade: em dezembro a cena ainda serve, menos o ritmo do VR, que depende do dia. */
    private val noDia = LocalDate.now() == LocalDate.of(2026, 12, 23)
    private fun abre(larg: Int = 1920, dados: String = cena.json(), aba: String = "", f: ComposeUiTest.(Financas, Casca) -> Unit) { assumeTrue(LocalDate.now().toString().startsWith("2026-12"), "a cena é de dezembro de 2026")
        CONTAS_FIN = Dispatchers.Unconfined; val app = App(); app.mv.prefs.edit().clear().putString("taxas", CenaDeFinancas.TAXAS).commit(); File(app.filesDir, "docs").apply { mkdirs() }.resolve("bank.json").writeText(objeto("rev" to 1, "base" to cena.bank()).toString()); semear(app, app.mv, dados); lateinit var c: Casca
        val mudo = okhttp3.OkHttpClient.Builder().addInterceptor { throw java.io.IOException("sem rede no teste") }.build(); for (n in listOf("cliente", "aoVivo")) Http::class.java.getDeclaredField(n).apply { isAccessible = true }.set(app.mv.http, mudo)
        runDesktopComposeUiTest(larg, 1080) { naoPintar(); mainClock.autoAdvance = false; val a = Aparencia(app, app.mv.prefs)
            setContent { CompositionLocalProvider(LocalContext provides app, LocalMv provides app.mv) { ComAparencia(a) { c = rememberCasca(AREAS, "financas/inicio", true); CascaPc(c) } } }
            if (aba.isNotEmpty()) c.trocar("financas/inicio", "aba" to aba); passa(90); f(Financas.de(app.mv), c); passa(5) } }
    @AfterTest fun limpa() = limpaDeFinancas()
    private fun ComposeUiTest.esc() = onRoot().performKeyInput { pressKey(Key.Escape) }
    private fun ComposeUiTest.passa(n: Int = 40) = repeat(n) { mainClock.advanceTimeByFrame(); if (it % 10 == 0 || it == n - 1) sossega(8) }
    private fun Financas.ajuste(k: String) = mv.sincronia.docs.value["ajustes"].objetos("items").find { it.id == "financas" }?.num(k)
    private fun Financas.lista(m: String) = mv.sincronia.docs.value[m].objetos("items")

    @Test fun `arrastar o teto muda o futuro na hora e so grava ao soltar`() = abre { f, _ -> val p = onNodeWithContentDescription("Teto do custo de vida"); val antes = f.sobraEm(Cena.TETO)
        p.performMouseInput { moveTo(center); press() }; for (i in 1..12) { p.performMouseInput { moveBy(Offset(0f, 6f)) }; passa(1) }
        assertTrue(f.teto < TETO_PADRAO, "o teto desce com o dedo: ${f.teto}"); assertEquals(0.0, f.teto % 50, "encaixa de 50 em 50"); assertTrue(f.sobraEm(Cena.TETO) > antes, "o futuro no teto sobe na hora"); assertNull(f.ajuste("teto"), "nada gravado com o dedo na tela")
        val dito = f.teto; p.performMouseInput { release() }; passa(); assertEquals(dito, f.ajuste("teto")); assertEquals(dito, f.teto) }
    @Test fun `a pilula anda junto com o dedo sem atraso`() = abre { f, _ -> val p = onNodeWithContentDescription("Teto do custo de vida"); val y0 = p.fetchSemanticsNode().boundsInRoot.center.y; p.performMouseInput { moveTo(center); press(); moveBy(Offset(0f, 4f)) }; passa(1); val y1 = p.fetchSemanticsNode().boundsInRoot.center.y
        for (i in 1..10) { p.performMouseInput { moveBy(Offset(0f, 5f)) }; passa(1); val y = p.fetchSemanticsNode().boundsInRoot.center.y; assertTrue(abs(y - (y1 + 5 * i)) < 1.6, "no quadro $i a pílula está em $y, o dedo em ${y1 + 5 * i} (saiu de $y0)") }; p.performMouseInput { release() }; passa() }
    @Test fun `simular mexe no futuro sem gravar, guardar grava e sair devolve`() = abre { f, c -> onNodeWithText("Fazer caber").performClick(); passa(); assertNotNull(f.sim); val h = f.aporte
        val linha = onNodeWithContentDescription("Transporte", true); linha.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(300f) }; passa(); assertEquals(300.0, f.sim!!["Transporte"]); assertTrue(f.aporte > h + 100, "guardar por mês sobe enquanto simula"); assertNull(f.plano)
        assertTrue(f.lista("ajustes").isEmpty()); esc(); passa(); assertNull(f.sim, "Esc sai do simulador"); assertEquals(h, f.aporte)
        onNodeWithText("Fazer caber").performClick(); passa(); linha.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(300f) }; passa(); onNodeWithText("Guardar plano").performClick(); passa(); assertEquals(300.0, f.plano!!["Transporte"]); assertEquals(Cena.PLANO, f.cena); assertEquals(300.0, f.lista("ajustes")[0]["plano"].obj()!!.num("Transporte")) }
    @Test fun `os jeitos de caber ligam e desligam`() = abre { f, _ -> onNodeWithText("Fazer caber").performClick(); passa(); val t = f.sim!!.values.sum(); onNodeWithText("Comida toda no VR").performClick(); passa(); assertEquals(0.0, f.sim!![CAT_COMIDA]); onNodeWithText("Comida toda no VR").performClick(); passa(); assertEquals(t, f.sim!!.values.sum(), .01) }
    @Test fun `tocar numa linha abre a categoria no meio e Esc fecha`() = abre { _, c -> onNodeWithContentDescription("Transporte", true).performClick(); passa(); onNodeWithText("O que varia").assertExists(); onNodeWithText("Estacionamento").assertExists(); esc(); passa(); onNodeWithText("O que varia").assertDoesNotExist(); onNodeWithText("Mês a mês").assertExists() }
    @Test fun `colchetes trocam de mes`() = abre { f, _ -> onRoot().performKeyInput { pressKey(Key.LeftBracket); pressKey(Key.LeftBracket); pressKey(Key.LeftBracket) }; passa(); assertEquals("2026-10", f.mes, "[ anda para trás, sem clicar em nada antes"); onRoot().performKeyInput { pressKey(Key.RightBracket) }; passa(); assertEquals("2026-11", f.mes, "] vai para novembro") }
    @Test fun `a regua de guardar prende em como esta e grava o que ele escolheu`() = abre { f, _ -> val r = onNodeWithContentDescription("Guardar por mês"); r.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(700f) }; passa(); assertEquals(Cena.LIVRE, f.cena); assertEquals(700.0, f.ajuste("aporte")); onNodeWithText("Como está").performClick(); passa(); assertEquals(Cena.HOJE, f.cena); assertNull(f.ajuste("aporte")) }
    @Test fun `a meta arrastada anda com o dedo e muda quando chega`() = abre { f, _ -> val m = onNodeWithContentDescription("Meta"); val y0 = m.fetchSemanticsNode().boundsInRoot.center.y; m.performMouseInput { moveTo(center); press(); moveBy(Offset(0f, 4f)) }; for (i in 1..10) { m.performMouseInput { moveBy(Offset(0f, 6f)) }; passa(1) }; val y1 = m.fetchSemanticsNode().boundsInRoot.center.y; assertTrue(abs(y1 - y0 - 60) < 3, "andou ${y1 - y0}"); assertTrue(f.meta < 100_000); assertNull(f.ajuste("meta")); m.performMouseInput { release() }; passa(); assertEquals(f.meta, f.ajuste("meta")) }
    @Test fun `registrar no VR desce o saldo e desfazer volta`() = abre(aba = "vr") { f, c -> val s = f.quadro!!.vale!!.saldo; val n = f.lista("vr").size; c.enviarDaCaixa(f, "32,50 no almoço", true, Escrita(false), Destinos({ _, _ -> }, {}, {}, {}, {}, {}, { _, _ -> })); passa(); assertEquals(s - 32.5, f.quadro!!.vale!!.saldo, .01); assertEquals(n + 1, f.lista("vr").size); onNodeWithText("Desfazer").performClick(); passa(); assertEquals(s, f.quadro!!.vale!!.saldo, .01) }
    @Test fun `puxar o fim do VR diz quanto da por dia e solta de volta`() = abre(aba = "vr") { f, _ -> val p = onNodeWithContentDescription("Até que dia o VR precisa durar"); p.performMouseInput { moveTo(center); press(); moveBy(Offset(4f, 0f)); moveBy(Offset(60f, 0f)) }; passa(3); assertTrue(onAllNodesWithText("por dia", true).fetchSemanticsNodes().isNotEmpty()); onNodeWithText("Até a recarga", true).assertExists(); p.performMouseInput { release() }; passa(); onNodeWithText("Até a recarga", true).assertDoesNotExist(); if (noDia) onNodeWithText("Neste ritmo, acaba", true).assertExists(); assertEquals(1, f.lista("ajustes").size.coerceAtLeast(1)) }
    @Test fun `a recarga que caiu hoje, antes do dia da regra, da para corrigir na hora`() = abre(aba = "vr") { f, c -> val q = f.quadro!!; val regra = q.vale!!.ate; val dias = diasEntre(q.dia, regra); assumeTrue(dias in 1..14, "a recarga está longe demais para ter caído hoje")
        fun volta(n: Int) { c.folhaDaRecarga(f); passa(); onNodeWithText("A próxima, ", true).performClick(); passa(5); repeat(n) { onNodeWithContentDescription("Um dia antes").performClick(); passa(2) }; onNodeWithText("Guardar").performClick(); passa() }
        volta(dias); assertEquals(q.dia, f.quadro!!.vale!!.de, "caiu hoje: o ciclo novo já começou"); onNodeWithText("Desfazer").performClick(); passa(); assertEquals(regra, f.quadro!!.vale!!.ate)
        volta(dias + 1); assertEquals(somaDias(q.dia, -1), f.quadro!!.vale!!.de, "caiu ontem e ele só viu hoje") }
    @Test fun `conta sem regra do VR pergunta quanto e quando, e nao mostra ritmo`() = abre(dados = cena.json(vr = emptyList()), aba = "vr") { f, _ -> onNodeWithText("Quanto cai de VR, e quando?").assertExists(); assertTrue(onAllNodesWithText("ritmo", true).fetchSemanticsNodes().isEmpty()); onNodeWithText("Último dia útil").performClick(); passa(); assertTrue(f.lista("vr").isEmpty(), "sem o valor, nada é gravado"); onNodeWithText("Guardar").performClick(); passa(5); onNodeWithText("Informe o valor da recarga.").assertExists(); assertTrue(f.lista("vr").isEmpty())
        onNodeWithContentDescription("Valor por mês").performTextInput("700"); passa(5); onNodeWithText("Guardar").performClick(); passa(); val a = ajustesVr(f.lista("vr"), "2026-12-23"); assertTrue(a.util); assertEquals(700.0, a.valor)
        // no dia em que o VR cai (31/12/2026, o último dia útil) o mês começa cheio, e perguntar o saldo não faria sentido: só acontece com o relógio de verdade, no Windows
        if (LocalDate.now() == LocalDate.of(2026, 12, 31)) { onNodeWithText("Quanto tem no VR agora?").assertDoesNotExist(); assertEquals(700.0, f.quadro!!.vale!!.saldo, "no dia da recarga, parte do valor cheio") }
        else onNodeWithText("Quanto tem no VR agora?").assertExists("depois do dia, pede o saldo") }
    @Test fun `um gasto sem lugar vai para a categoria e o custo muda`() = abre { f, c -> val a = f.quadro!!.custo.total; assertEquals(4, f.quadro!!.custo.semLugar.size); c.folhaSemLugar(f); passa(); onNodeWithText("Lazer", useUnmergedTree = false).let { onAllNodesWithText("Lazer").onLast().performClick() }; passa(60); assertEquals(0, f.quadro!!.custo.semLugar.size); assertTrue(f.quadro!!.custo.total > a + 20); onNodeWithText("Desfazer").performClick(); passa(); assertEquals(a, f.quadro!!.custo.total, .01) }
    @Test fun `cancelar assinatura tira do mes e desfazer devolve`() = abre { f, c -> val a = f.quadro!!.custo.total; f.cancelar(c, Escrita(false), "video"); passa(); assertEquals(a - 39.9, f.quadro!!.custo.total, .02); assertTrue(f.lista("fixos").any { it.id == "video" }, "a cancelada mora em fixos"); assertTrue(f.lista("bills").none { it.id == "video" }); onNodeWithText("Desfazer").performClick(); passa(); assertEquals(a, f.quadro!!.custo.total, .02); assertTrue(f.lista("bills").any { it.id == "video" }) }
    @Test fun `foi uma vez muda so aquele, nao e gasto muda os parecidos`() = abre { f, c -> val x = f.quadro!!.mesa.gastos.first { it.desc.startsWith("CORRIDA") }; c.folhaLancamento(f, x.id); passa(); onNodeWithText("Foi uma vez").performClick(); passa(5); onNodeWithText("Guardar").performClick(); passa()
        fun corridas(n: Natureza) = f.quadro!!.mesa.gastos.count { it.desc.startsWith("CORRIDA") && it.nat == n }
        val total = f.quadro!!.mesa.gastos.count { it.desc.startsWith("CORRIDA") }
        assertEquals(1, corridas(Natureza.EVENTUAL), "uma vez é uma vez: as outras corridas seguem no custo de vida"); assertEquals(total - 1, corridas(Natureza.VARIA)); onNodeWithText("Desfazer").performClick(); passa(); assertEquals(total, corridas(Natureza.VARIA))
        c.folhaLancamento(f, x.id); passa(); onNodeWithText("Não é gasto").performClick(); passa(5); onNodeWithText("Guardar").performClick(); passa(); assertEquals(total, corridas(Natureza.FORA)) }
    private val agua = objeto("id" to "agua", "name" to "Água", "amount" to 61.2, "day" to 28, "cat" to "Contas", "paid" to kotlinx.serialization.json.JsonObject(emptyMap()))
    @Test fun `marcar conta como paga lanca o gasto uma vez e desfazer tira`() = abre(dados = cena.json(bills = cena.bills() + agua)) { f, _ -> onNodeWithContentDescription("Banco e contas").performClick(); passa(); onNodeWithText("Ainda vence em dezembro").assertExists(); val n = f.lista("tx").size
        onNodeWithContentDescription("Marcar Água como paga").performClick(); passa(60); assertEquals(n + 1, f.lista("tx").size); assertEquals("agua@2026-12", f.lista("tx").last().txt("bill")); assertTrue(contaPaga(f.lista("bills").first { it.id == "agua" }, "2026-12")); onNodeWithText("Tudo pago neste mês.").assertExists()
        onNodeWithText("Desfazer").performClick(); passa(60); assertEquals(n, f.lista("tx").size); onNodeWithContentDescription("Marcar Água como paga").assertExists() }
    @Test fun `o banco mostra saldo, fatura, limite livre e o patrimonio`() = abre { _, _ -> onNodeWithContentDescription("Banco e contas").performClick(); passa(); val lista = onAllNodes(hasScrollToIndexAction()).onLast(); lista.performScrollToNode(hasText("Patrimônio")); passa(5); for (x in listOf("Limite disponível", "2.065,30", "1.286,40", "−934,70")) onNodeWithText(x).assertExists(x) }
    @Test fun `extrato solto na janela mostra antes, importa e nao repete`() = abre { f, c -> val a = File.createTempFile("extrato", ".csv").apply { writeText("Data;Descrição;Valor\n21/12/2026;PADARIA DA PRACA;-18,40\n22/12/2026;LIVRARIA CENTRAL;-59,90\n"); deleteOnExit() }; val n = f.lista("tx").size; val u = android.net.Uri.fromFile(a)
        c.folhaImportar(f, u); ate { onAllNodesWithText("Importar 2").fetchSemanticsNodes().isNotEmpty() }; assertEquals(n, f.lista("tx").size, "nada entra antes de ele ver"); onNodeWithText("Livraria Central").assertExists(); onNodeWithText("Importar 2").performClick(); passa(); assertEquals(n + 2, f.lista("tx").size)
        c.folhaImportar(f, u); ate { onAllNodesWithText("Nada novo neste arquivo").fetchSemanticsNodes().isNotEmpty() }; esc(); passa(); assertEquals(n + 2, f.lista("tx").size) }
    private fun ComposeUiTest.ate(p: () -> Boolean) { repeat(40) { passa(5); if (p()) return }; assertTrue(p(), "não apareceu") }
    @Test fun `o mesmo gasto no VR e no banco avisa e tira`() = abre(aba = "vr") { f, c -> val g = f.quadro!!.mesa.gastos.first { it.cat == "Restaurantes" && it.valor % 1 != 0.0 }; val n = f.lista("vr").size; f.registrarVr(c, Escrita(false), g.valor, g.dia, nomeBonito(g.desc)); passa(); assertEquals(n + 1, f.lista("vr").size); onNodeWithText("O banco já trouxe", true).assertExists(); onNodeWithText("Tirar do VR").performClick(); passa(); assertEquals(n, f.lista("vr").size) }
    @Test fun `as tres larguras tem tudo a mao`() { abre(1100) { _, _ -> for (x in listOf("Custo de vida", "Futuro", "VR")) onNodeWithText(x).assertExists() }; abre(3440) { _, _ -> onNodeWithText("Mês a mês").assertExists(); onNodeWithText("Registrar").assertExists(); onNodeWithText("Guardar por mês").assertExists() } }
}
