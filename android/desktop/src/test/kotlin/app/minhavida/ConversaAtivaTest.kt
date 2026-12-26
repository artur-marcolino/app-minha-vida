package app.minhavida

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runDesktopComposeUiTest // tudo numa linha só, como no programa de verdade
import app.minhavida.dados.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.Kobo
import kotlin.test.*

/** A sessão continua enquanto um agente trabalha: a conversa aparece ativa em todo lugar, e deixa de aparecer quando ele acaba, sem o dono tocar em nada. */
@OptIn(ExperimentalTestApi::class)
class ConversaAtivaTest {
    private val sv = ServidorDeConversas.also { it.servidor }
    private val app = App().also { it.getSharedPreferences("prefs", 0).edit().clear().commit(); it.getSharedPreferences("sessao", 0).edit().putString("t", "teste").commit(); Cena.guardar(it) }

    private fun janela(inicio: List<Rota>, larg: Int = 1366, f: DesktopComposeUiTest.(Navegador) -> Unit) = runDesktopComposeUiTest(larg, 820) {
        lateinit var nav: Navegador
        setContent { CompositionLocalProvider(LocalContext provides app) { Kobo { nav = remember { Navegador(inicio) }; CascaPc(nav) } } }
        f(nav)
    }
    private fun ComposeUiTest.ha(t: String) = onAllNodes(hasText(t, true, true) or hasContentDescription(t, true, true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun ComposeUiTest.textos() = onAllNodes(hasText("", true), useUnmergedTree = true).fetchSemanticsNodes().flatMap { it.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Text) { emptyList() } }.map { it.text.take(60) }
    /** O relógio do teste anda junto com o de verdade: as leituras do servidor têm espera. */
    private fun ComposeUiTest.ate(oque: String, s: Int = 12, f: () -> Boolean) { val fim = System.nanoTime() + s * 1_000_000_000L; while (!f()) { if (System.nanoTime() > fim) fail("não aconteceu: $oque. Na tela: ${textos()}. Lista: ${Conversas.de(app).lista} ${Conversas.de(app).erroLista}. Pedidos: ${sv.pedidos.takeLast(25)}"); mainClock.advanceTimeBy(100); waitForIdle(); Thread.sleep(60) } }

    @Test fun `agente trabalhando deixa a conversa ativa na lista, na entrada, dentro dela e na barra, e ela apaga quando ele acaba`() {
        sv.conversa("c1", "Correção da Agenda", 30, "arruma a Agenda", "Pus um agente nisso."); sv.conversa("c2", "Lista do mercado", 5, "oi", "oi"); for (i in 1..3) sv.conversa("r$i", "Recente $i", 1, "oi", "oi")
        val a = ServidorDeConversas.Ag("ag1", "c1", "Publicar a correção", "fila"); sv.agentes += a
        // a barra, com outra área aberta e o painel mostrando outra conversa
        app.mv.prefs.edit().putBoolean("pc.painel", false).commit(); Conversas.de(app).passos = 500L to 500L
        janela(listOf(Rota(Area.HOJE))) { nav ->
            ate("barra: na fila") { ha("1 agente na fila") }; a.estado = "rodando"; ate("barra: trabalhando") { ha("1 agente trabalhando") }
            a.pede = true; ate("barra: precisa dele") { ha("precisa de você") }; a.pede = false
            // a entrada: a conversa já não está entre as três últimas, e aparece por estar ativa
            runOnIdle { nav.ir(Area.RAMI) }; ate("entrada") { ha("CONVERSAS RECENTES") && ha("Correção da Agenda") && ha("1 agente trabalhando") }
            a.estado = "pronto"; ate("entrada: acabou, com a tela parada") { !ha("1 agente trabalhando") && !ha("Correção da Agenda") }
            // a lista
            a.estado = "rodando"; runOnIdle { nav.ir(Area.RAMI, "lista") }; ate("lista") { ha("CONVERSAS.DIR") && ha("1 agente trabalhando") }
            a.pede = true; ate("lista: precisa dele") { ha("precisa de você") }; a.pede = false; a.estado = "falhou"; ate("lista: falhou, com a tela parada") { !ha("1 agente trabalhando") && !ha("precisa de você") }
        }
    }
    @Test fun `dentro da conversa o agente aparece trabalhando e escrever continua livre`() {
        val c = sv.conversa("d1", "Relatório", 1, "faz o relatório", "Pus um agente nisso."); val a = ServidorDeConversas.Ag("ag2", "d1", "Relatório de gastos", "rodando"); sv.agentes += a
        janela(listOf(Rota(Area.HOJE), Rota(Area.RAMI, "conversa:d1"))) {
            ate("a faixa diz que ele trabalha") { ha("1 agente trabalhando") && ha("Pus um agente nisso.") }; assertFalse(ha("Parar resposta"))
            onNodeWithContentDescription("Fale com a Rami").performTextInput("e aí?"); onNodeWithContentDescription("Enviar mensagem").performClick()
            ate("a mensagem foi na hora") { c.recebidas.toList() == listOf("e aí?") }; ate("agora é a Rami que pensa") { ha("Parar resposta") }; assertFalse(ha("[FILA]"))
            sv.diz("d1", "Quase"); ate("resposta chegando") { ha("Quase") }; sv.termina("d1", "Quase pronto."); ate("volta ao agente") { ha("1 agente trabalhando") && !ha("Parar resposta") }
            a.pede = true; ate("ele precisa do dono") { ha("1 agente espera o seu OK") && ha("APROVAR.DLG") }
            onAllNodesWithContentDescription("Aprovar: Relatório de gastos").onLast().performClick(); ate("aprovado sai na hora") { !ha("espera o seu OK") }
            a.estado = "pronto"; ate("acabou, com a tela parada") { !ha("1 agente trabalhando") }
            assertEquals(emptyList(), sv.desconhecidos.toList())
        }
    }
}
