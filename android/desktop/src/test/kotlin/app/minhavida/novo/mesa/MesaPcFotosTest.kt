package app.minhavida.novo.mesa

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import app.minhavida.novo.chat.*
import kotlin.test.*

/** As mesmas situações da maquete aprovada, com o mesmo conteúdo, nos três tamanhos, claro e escuro. Só com MV_FOTOS=pasta: os nomes são os de mesa-pc/png. MV_LARGURAS e MV_SO escolhem um pedaço. */
@OptIn(ExperimentalTestApi::class)
class MesaPcFotosTest : ProvaDaMesa() {
    private val so = System.getenv("MV_SO")?.split(',')
    private fun em(cena: String = "cheia", chega: Boolean = false, nome: String, letra: Float = 1f, antes: () -> Unit = {}, f: DesktopComposeUiTest.() -> Unit = {}) { if (System.getenv("MV_FOTOS") == null || so != null && so.none { nome.startsWith(it) }) return
        for (w in (System.getenv("MV_LARGURAS") ?: "1366,1920,3440").split(',').map { it.toInt() }) for (e in listOf(false, true)) mesa(cena, w, escuro = e, chega = chega, letra = letra, antes = antes) { _ -> anda(800); f(); anda(500); foto("$nome-$w-${if (e) "escuro" else "claro"}") } }
    @Test fun f01() = em(chega = true, nome = "1-cheia"); @Test fun f02() = em("pico", true, "2-pico")
    @Test fun f03() = em(nome = "3-peca") { clicaEm(peca("Gasto desta semana").center) }
    @Test fun f04() = em(nome = "4-pedido") { onAllNodes(hasText("Prefere o golpe", true) and hasClickAction()).onLast().performClick() }
    @Test fun f05() = em(chega = true, nome = "5-icone") { if (b.listas.size > 1) icone("Arquivos") else icone("Agentes") }
    @Test fun f06() = em(nome = "6-icone-peca") { if (b.listas.size < 2) icone("Agentes"); clicaEm(procura("Comparar três jeitos").center) }
    @Test fun f07() = em(nome = "7-conversa") { onAllNodes(hasContentDescription("Abrir a conversa Economia")).onFirst().performClick() }
    @Test fun f08() = em(nome = "8-ocupado") { clicaEm(peca("Gasto desta semana").center); DaMaquete.chega(s, "dcel", "dpc"); ate("chegou", 20) { b.naFila.isNotEmpty() } }
    @Test fun f09() = em("calma", nome = "9-calma"); @Test fun f10() = em("vazia", nome = "10-vazia")
    @Test fun f11() = em(nome = "11-busca") { if (b.pequena) icone("Arquivos"); onNodeWithContentDescription("Buscar em tudo").performTextInput("ponte") }
    @Test fun f13() = em("resumo", nome = "13-resumo"); @Test fun f14() = em("resumo", nome = "14-resumo-fim") { repeat(6) { tecla(Key.PageDown); anda(400) } }
    @Test fun f15() = em("resumo", nome = "15-duas-imagens") { clicaEm(peca("Fotos da tela").center) }
    @Test fun f17() = em(chega = true, nome = "17-coluna-aberta") { if (b.pequena) icone("Respostas"); if (!b.pequena) { onAllNodesWithText("Ontem e antes").onFirst().performClick(); anda() }; onAllNodes(hasContentDescription("anteriores de", true)).onFirst().performClick() }
    @Test fun f18() { if (System.getenv("MV_LARGURAS")?.contains("1366") != false) em(chega = true, nome = "18-respostas") { if (b.pequena) icone("Respostas") } }
    /* ---- o que a folha dizia que faltava ---- */
    @Test fun g1() = em(nome = "20-sem-rede") { sv.fora = true; ate("percebeu", 40) { ha("Sem conexão") } }
    @Test fun g2() = em(nome = "21-carregando", antes = { sv.fora = true }) { ate("sem nada guardado", 30) { ha("Sem conexão") } }
    @Test fun g3() = em(nome = "22-letra-grande", letra = 1.3f)
    @Test fun g6() = em(nome = "26-voz", antes = { semMicrofone() }) { onNodeWithContentDescription("Conversar por voz").performClick(); ate("voz") { ha("Ouvindo") } }
    @Test fun g7() = em(nome = "27-ditado", antes = { semMicrofone() }) { onNodeWithContentDescription("Ditar").performClick(); ate("ouvindo") { b.est.caixa.ditado != null } }
    @Test fun g8() = em(nome = "28-anexo") { anexa("planilha.txt"); ate("na caixa") { ha("planilha.txt") }; caixa().performTextReplacement("resume isto") }
    @Test fun g9() = em(nome = "24-erro-ao-responder") { sv.fora = true; clica("Instalar"); ate("voltou", 30) { b.lei.aviso != null && b.pedidos.any { it.id == "pc_ppub" } } }
    @Test fun g5() { if (System.getenv("MV_FOTOS") == null || so != null && so.none { "23-janela".startsWith(it) }) return; for (w in listOf(1000, 720)) for (e in listOf(false, true)) mesa(larg = w, alt = 768, escuro = e, chega = true) { _ -> foto("23-janela-$w-${if (e) "escuro" else "claro"}"); icone("Abrir a mesa"); foto("23-janela-$w-mesa-${if (e) "escuro" else "claro"}"); icone("Respostas"); foto("23-janela-$w-lista-${if (e) "escuro" else "claro"}") } }
}
