package app.minhavida.novo.pc

import androidx.compose.runtime.*
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import app.minhavida.App
import app.minhavida.CenaPc
import app.minhavida.ServidorDeConversas
import app.minhavida.dados.*
import app.minhavida.naoPintar
import app.minhavida.pintando
import app.minhavida.sossega
import app.minhavida.novo.*
import app.minhavida.novo.base.*
import app.minhavida.nucleo.*
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.fail

/** O app novo inteiro no computador, contra o servidor de mentira. MV_FOTOS=pasta: cada foto() vira um arquivo lá, para comparar com o protótipo. Cada classe roda no seu processo. */
@OptIn(ExperimentalTestApi::class)
abstract class ProvaDoNovoPc {
    init { System.setProperty("kotlinx.coroutines.test.default_timeout", "4m") }
    protected val sv = ServidorDeConversas.also { it.servidor; it.convs.clear(); it.agentes.clear(); it.fora = false; it.trava = null; it.corpos.clear(); it.quadro = null }
    protected val app = App().also { it.getSharedPreferences("prefs", 0).edit().clear().commit(); Sessao(it).token = "teste" } // pela Sessao: no Windows ela é cifrada, e em texto puro o app se acharia fora da conta e limparia as conversas no meio da prova
    protected val cs get() = Conversas.de(app)
    /** O que está copiado nesta prova; nulo, a área de transferência da cena. */
    protected var copiado: androidx.compose.ui.platform.Clipboard? = null
    // Conversas é uma por processo: a resposta aberta numa prova não pode seguir na outra
    init { Conversas.Companion::class.java.let { }; Conversas::class.java.getDeclaredField("unica").apply { isAccessible = true }.set(null, null) }
    protected fun cena() { sv.filaDeVerdade = true; semear(app, app.mv, "{}"); CenaPc.conversas(); for (i in listOf("", "c1", "c2", "c3")) cs.aberta(i).let { it.escrever(""); it.anexos = emptyList() }; sv.uso = USO; sv.opcoes = OPCOES; sv.pref = PREF }

    protected fun janela(larg: Int = 1920, alt: Int = 1080, escuro: Boolean = false, limpa: Boolean = true, areas: List<Area> = AREAS, inicio: String = "chat/inicio", f: DesktopComposeUiTest.(MesaPc) -> Unit) {
        app.mv.prefs.edit().apply { if (limpa) { remove("novo.pc.mesa"); remove("novo.pc.menu"); remove("novo.pc.painel") }; putString("novo.tema", if (escuro) "ESCURO" else "CLARO") }.commit(); lateinit var c: Casca
        runDesktopComposeUiTest(larg, alt) { naoPintar(); val a = Aparencia(app, app.mv.prefs)
            setContent { CompositionLocalProvider(LocalContext provides app, LocalMv provides app.mv, LocalClipboard provides (copiado ?: LocalClipboard.current)) { ComAparencia(a) { c = rememberCasca(areas, inicio, true); CascaPc(c) } } }
            waitForIdle(); f(c.mesa!!) }
    }
    protected fun ComposeUiTest.ha(t: String) = onAllNodes(hasText(t, true, true) or hasContentDescription(t, true, true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    protected fun ComposeUiTest.textos() = onAllNodes(hasText("", true), useUnmergedTree = true).fetchSemanticsNodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.map { it.text.take(50) }
    protected fun ComposeUiTest.ate(oque: String, s: Int = 12, f: () -> Boolean) { val fim = System.nanoTime() + s * 1_000_000_000L
        while (!f()) { if (System.nanoTime() > fim) fail("não aconteceu: $oque. Na tela: ${textos()}. Pedidos: ${sv.pedidos.takeLast(20)}"); mainClock.advanceTimeBy(100); waitForIdle(); Thread.sleep(40) } }
    protected fun ComposeUiTest.anda(ms: Long = 700) { mainClock.advanceTimeBy(ms); waitForIdle(); sossega(); waitForIdle() }
    protected fun ComposeUiTest.tecla(k: Key, ctrl: Boolean = false, alt: Boolean = false) { onRoot().performKeyInput { if (ctrl) keyDown(Key.CtrlLeft); if (alt) keyDown(Key.AltLeft); pressKey(k); if (alt) keyUp(Key.AltLeft); if (ctrl) keyUp(Key.CtrlLeft) }; waitForIdle() }
    protected fun ComposeUiTest.clica(nome: String) { onAllNodes(hasText(nome) or hasContentDescription(nome)).onFirst().performClick(); waitForIdle() }
    protected fun ComposeUiTest.foto(nome: String) { val p = System.getenv("MV_FOTOS") ?: return; repeat(4) { anda(300); Thread.sleep(60) }; val f = File(p, "$nome.png").apply { parentFile.mkdirs() }
        pintando { val r = onAllNodes(isRoot()); val l = List(r.fetchSemanticsNodes().size) { r[it].captureToImage().toAwtImage() } // menu e folha abertos são outra raiz: onRoot() recusa, e a prova caía só quando havia foto
            l[0].createGraphics().run { l.drop(1).forEach { drawImage(it, 0, 0, null) }; dispose() }; ImageIO.write(l[0], "png", f) } }

    companion object {
        val AGORA = java.time.Instant.now()
        val USO = objeto("coletado" to AGORA.minusSeconds(120).toString(), "planos" to listOf(
            objeto("id" to "claude", "nome" to "Claude", "janelas" to listOf(objeto("id" to "5h", "usado" to 37, "renova" to AGORA.plusSeconds(8000).toString()), objeto("id" to "semana", "usado" to 68, "renova" to AGORA.plusSeconds(200_000).toString()))),
            objeto("id" to "gpt", "nome" to "ChatGPT Plus", "janelas" to listOf(objeto("id" to "5h", "usado" to 12, "renova" to AGORA.plusSeconds(9000).toString()), objeto("id" to "semana", "usado" to 41, "renova" to AGORA.plusSeconds(300_000).toString())))))
        private fun modelo(id: String, nome: String, nota: String) = objeto("id" to id, "nome" to nome, "nota" to nota, "principal" to true, "raciocinio" to listOf("leve" to "Leve", "medio" to "Médio", "alto" to "Alto", "max" to "Máximo").map { (i, n) -> objeto("id" to i, "nome" to n) })
        val OPCOES = listOf(modelo("opus", "Claude Opus 5.6", "O mais capaz"), modelo("sonnet", "Claude Sonnet 5.6", "Rápido, gasta menos"), modelo("haiku", "Claude Haiku 5.5", "Para coisa curta"), modelo("gpt", "GPT 5.5", "Do ChatGPT Plus")).let { l -> objeto("rami" to objeto("modelos" to l), "claude" to objeto("modelos" to l)) }
        val PREF = objeto("rami" to objeto("modelo" to "opus", "esforco" to "alto"), "claude" to objeto("modelo" to "sonnet", "esforco" to "medio"))
    }
}
