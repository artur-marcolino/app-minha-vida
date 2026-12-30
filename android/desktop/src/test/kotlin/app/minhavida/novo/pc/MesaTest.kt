package app.minhavida.novo.pc

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import app.minhavida.App
import app.minhavida.naoPintar
import app.minhavida.sossega
import app.minhavida.dados.Http
import app.minhavida.novo.base.*
import kotlin.test.*

/** A mesa por dentro, com telas de mentira: para onde vai cada pedido, o que volta, o que fica guardado. */
@OptIn(ExperimentalTestApi::class)
class MesaTest {
    private val soltos = ArrayList<String>()
    private fun tela(id: String, min: Int = 440, pc: Boolean = false): Tela { val d: @Composable (TelaViva) -> Unit = { t -> Column(Modifier.padding(60.dp)) { T("$id ${t.txt("id")}"); Text2("ir de $id") { t.ir(id.substringBefore('/') + "/detalhe", "id" to 7) }; if (id == "agenda/inicio") t.UsaCaixa(Caixa("Criar", enviar = { x -> soltos += x; true })) } }
        return Tela(id, larguraMin = min, pc = if (pc) ({ t -> T("$id no computador"); d(t) }) else null, celular = d) }
    @Composable private fun Text2(t: String, f: () -> Unit) = Botao(t, f)
    private val areas = listOf(Area("chat", "Conversas", null, "chat/inicio", 0, listOf("inicio", "conversa", "agentes", "agente", "planos", "ajustes", "busca", "conversas", "arquivo").map { tela("chat/$it") }),
        Area("agenda", "Agenda", Icone.calendarBlank, "agenda/inicio", 10, listOf(tela("agenda/inicio", pc = true), tela("agenda/detalhe")), novo = { it.ir("agenda/detalhe", "id" to "novo") }),
        Area("notas", "Notas", Icone.note, "notas/inicio", 30, listOf(tela("notas/inicio"), tela("notas/detalhe"))),
        Area("controle", "Controle", Icone.slidersHorizontal, "controle/geral", 50, listOf(tela("controle/geral", 760, true))))

    private fun mesa(larg: Int = 1920, alt: Int = 1080, limpa: Boolean = true, f: ComposeUiTest.(MesaPc, Casca) -> Unit) {
        val app = App(); if (limpa) app.mv.prefs.edit().clear().commit(); lateinit var c: Casca
        val mudo = okhttp3.OkHttpClient.Builder().addInterceptor { throw java.io.IOException("sem rede no teste") }.build(); for (n in listOf("cliente", "aoVivo")) Http::class.java.getDeclaredField(n).apply { isAccessible = true }.set(app.mv.http, mudo)
        runDesktopComposeUiTest(larg, alt) { naoPintar(); mainClock.autoAdvance = false; val a = Aparencia(app, app.mv.prefs)
            setContent { CompositionLocalProvider(LocalContext provides app, LocalMv provides app.mv) { ComAparencia(a) { c = rememberCasca(areas, "chat/inicio", true); CascaPc(c) } } }
            passa(); f(c.mesa!!, c); passa() }
    }
    private fun ComposeUiTest.passa(n: Int = 40) = repeat(n) { mainClock.advanceTimeByFrame(); if (it % 10 == 0 || it == n - 1) sossega() }
    private fun MesaPc.telas() = colunas.map { it.tela.id + it.tela.txt("id").let { x -> if (x.isEmpty()) "" else ":$x" } }

    @Test fun `trocar guarda as conversas e elas voltam como estavam`() = mesa { m, _ ->
        m.abreConversa("a"); m.aoLado("chat/conversa", mapOf("id" to "b")); passa(); assertEquals(listOf("chat/conversa:a", "chat/conversa:b"), m.telas()); val duas = m.colunas.toList()
        m.trocar("agenda/inicio"); passa(); assertEquals(listOf("agenda/inicio"), m.telas())
        m.abreConversa("b"); passa(); assertEquals(listOf("chat/conversa:a", "chat/conversa:b"), m.telas()); assertSame(duas[1], m.uso); assertSame(duas[0], m.colunas[0])
    }
    @Test fun `a mesma conversa nao abre duas vezes e sao seis no maximo`() = mesa(3440, 1440) { m, _ ->
        m.abreConversa("0"); for (i in 1..5) m.aoLado("chat/conversa", mapOf("id" to "$i")); passa(); assertEquals(6, m.vistas.size)
        m.aoLado("chat/conversa", mapOf("id" to "2")); assertEquals(6, m.colunas.size); assertEquals("2", m.uso.idDaConversa)
        m.aoLado("chat/conversa", mapOf("id" to "9")); passa(); assertEquals(6, m.colunas.size); onNodeWithText("São seis ao mesmo tempo, no máximo. Tire uma da tela para abrir outra.").assertExists()
    }
    @Test fun `t ir dentro da area empilha na coluna e Esc volta`() = mesa { m, _ ->
        m.trocar("agenda/inicio"); passa(); onNodeWithText("ir de agenda/inicio").performClick(); passa(); assertEquals(listOf("agenda/detalhe:7"), m.telas()); assertEquals(2, m.uso.casca.pilha.size)
        onNodeWithContentDescription("Voltar").assertExists(); assertTrue(m.voltar()); passa(); assertEquals(listOf("agenda/inicio"), m.telas()); assertFalse(m.voltar())
    }
    @Test fun `uma tela que pede outra area troca o centro, e a coluna antiga nao fica com ela`() = mesa { m, _ ->
        m.abreConversa("a"); m.aoLado("chat/conversa", mapOf("id" to "b")); passa(); m.colunas[0].casca.trocar("notas/inicio"); passa(); assertEquals(listOf("notas/inicio"), m.telas())
        m.abreConversa("a"); passa(); assertEquals(listOf("chat/conversa:a", "chat/conversa:b"), m.telas())
    }
    @Test fun `agente e arquivo abrem ao lado da conversa, a busca vira janela`() = mesa { m, _ ->
        m.abreConversa("a"); passa(); m.uso.casca.ir("chat/agente", "id" to "g1"); passa(); assertEquals(listOf("chat/conversa:a"), m.telas()); assertEquals("chat/agente", m.painel?.coluna?.tela?.id)
        m.uso.casca.ir("chat/busca"); passa(); assertNotNull(m.paleta); assertEquals(listOf("chat/conversa:a"), m.telas()); m.voltar(); passa(); assertNull(m.paleta); assertNotNull(m.painel)
        m.fechaPainel(); passa(); assertNull(m.painel)
    }
    @Test fun `o mesmo aviso tocado duas vezes abre as duas`() = mesa { m, c ->
        c.trocar("chat/conversa", "id" to "a"); passa(); assertEquals(listOf("chat/conversa:a"), m.telas()); m.trocar("agenda/inicio"); passa(); c.trocar("chat/conversa", "id" to "a"); passa(); assertEquals(listOf("chat/conversa:a"), m.telas())
    }
    @Test fun `o detalhe fica ao lado enquanto um menu abre e fecha`() = mesa { m, _ ->
        m.trocar("agenda/inicio"); passa(); val casca = m.uso.casca; var fechou = 0; casca.painel("Dentista", aoFechar = { fechou++ }) { T("detalhe") }; passa(); onNodeWithText("detalhe").assertExists()
        casca.opcoes("Opções", listOf(Opcao(Icone.trash, "Apagar") { })); passa(); onNodeWithText("Apagar").assertExists(); onNodeWithText("detalhe").assertExists(); m.voltar(); passa(); onNodeWithText("Apagar").assertDoesNotExist(); onNodeWithText("detalhe").assertExists()
        casca.painel("Mercado") { f -> T("outro"); Botao("Pronto", { f.fechar() }) }; passa(); assertEquals(1, fechou); onNodeWithText("detalhe").assertDoesNotExist(); onNodeWithText("Pronto").performClick(); passa(); assertNull(m.painel)
    }
    @Test fun `aviso com desfazer, pelo botao e por Ctrl Z, e aoSair uma vez so`() = mesa { m, _ ->
        m.trocar("agenda/inicio"); passa(); val casca = m.uso.casca; var desfez = 0; var saiu = 0
        casca.aviso("Apagado", desfazer = { desfez++ }, aoSair = { saiu++ }); passa(); onNodeWithText("Desfazer").performClick(); passa(); assertEquals(1 to 0, desfez to saiu); onNodeWithText("Apagado").assertDoesNotExist()
        casca.aviso("De novo", desfazer = { desfez++ }, aoSair = { saiu++ }); passa(); onRoot().performKeyInput { keyDown(Key.CtrlLeft); pressKey(Key.Z); keyUp(Key.CtrlLeft) }; passa(); assertEquals(2 to 0, desfez to saiu)
        casca.aviso("Fica", desfazer = { desfez++ }, aoSair = { saiu++ }); passa(500); assertEquals(2 to 0, desfez to saiu); onNodeWithText("Fica").assertExists() // o mouse ficou em cima dele: não some
        onRoot().performMouseInput { moveTo(androidx.compose.ui.geometry.Offset(5f, 5f)) }; passa(500); assertEquals(2 to 1, desfez to saiu); onNodeWithText("Fica").assertDoesNotExist()
    }
    @Test fun `atalhos do teclado`() = mesa { m, _ ->
        fun ctrl(k: Key) { onRoot().performKeyInput { keyDown(Key.CtrlLeft); pressKey(k); keyUp(Key.CtrlLeft) }; passa() }
        ctrl(Key.Two); assertEquals(listOf("agenda/inicio"), m.telas()); ctrl(Key.N); assertEquals(listOf("agenda/detalhe:novo"), m.telas()); ctrl(Key.Comma); assertEquals(listOf("chat/ajustes"), m.telas())
        assertFalse(m.recolhido); ctrl(Key.B); assertTrue(m.recolhido); ctrl(Key.B); assertFalse(m.recolhido); ctrl(Key.J); assertEquals("chat/agentes", m.painel?.coluna?.tela?.id); ctrl(Key.J); assertNull(m.painel)
        ctrl(Key.K); assertNotNull(m.paleta); onNodeWithContentDescription("Buscar", useUnmergedTree = true) ; onRoot().performKeyInput { pressKey(Key.Escape) }; passa(); assertNull(m.paleta)
    }
    @Test fun `o Controle recolhe o menu grande em 1920 e nao em 3440`() { mesa { m, _ -> m.trocar("controle/geral"); passa(); assertTrue(m.recolhido); m.trocar("agenda/inicio"); passa(); assertFalse(m.recolhido) }; mesa(3440, 1440) { m, _ -> m.trocar("controle/geral"); passa(); assertFalse(m.recolhido) } }
    @Test fun `lado a lado volta ao abrir o programa de novo, com as larguras`() {
        mesa { m, _ -> m.abreConversa("a"); m.aoLado("chat/conversa", mapOf("id" to "b")); passa(); m.puxa(1, m.larguraDe(1), 200f); passa(60); assertTrue(m.vistas[0].w > m.vistas[1].w + 300) }
        mesa(limpa = false) { m, _ -> assertEquals(listOf("chat/conversa:a", "chat/conversa:b"), m.telas()); assertEquals("b", m.uso.idDaConversa); assertTrue(m.vistas[0].w > m.vistas[1].w + 300) }
        mesa(limpa = false) { m, _ -> m.fecha(m.colunas[1]); passa(60) }; mesa(limpa = false) { m, _ -> assertEquals(listOf("chat/inicio"), m.telas()) }
    }
    @Test fun `a caixa de uma area envia com Enter e limpa`() = mesa { m, _ ->
        m.trocar("agenda/inicio"); passa(); onNode(hasSetTextAction()).performClick(); passa(); onNode(hasSetTextAction()).performTextInput("dentista sexta 15h"); passa(); onNode(hasSetTextAction()).performKeyInput { pressKey(Key.Enter) }; passa(); assertEquals(listOf("dentista sexta 15h"), soltos); assertEquals("", m.uso.tela.escrito.text.toString())
    }
    @Test fun `estreita mostra a composicao do celular`() = mesa(1920) { m, _ ->
        m.trocar("agenda/inicio"); passa(); onNodeWithText("agenda/inicio no computador").assertExists(); m.aoLado("notas/inicio"); m.aoLado("chat/conversa", mapOf("id" to "a")); passa(); assertEquals(3, m.vistas.size); onNodeWithText("agenda/inicio no computador").assertDoesNotExist()
    }
    @Test fun `aviso de uma coluna que acabou de fechar ainda aparece`() = mesa { m, _ ->
        m.trocar("agenda/inicio"); passa(); val c = m.uso.casca; c.trocar("notas/inicio"); c.aviso("Evento apagado"); passa(); onNodeWithText("Evento apagado").assertExists(); assertEquals(listOf("notas/inicio"), m.telas())
    }
}
