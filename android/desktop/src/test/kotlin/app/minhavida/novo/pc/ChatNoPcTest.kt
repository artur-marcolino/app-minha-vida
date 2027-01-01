package app.minhavida.novo.pc

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import app.minhavida.naoPintar
import app.minhavida.avisos.Avisos
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import app.minhavida.novo.chat.TelaEntrar
import app.minhavida.nucleo.*
import java.io.File
import kotlin.test.*

/** O chat no computador, da primeira mensagem ao aviso: o que ele escreve chega ao servidor, na conversa certa, com e sem rede. */
@OptIn(ExperimentalTestApi::class)
class ChatNoPcTest : ProvaDoNovoPc() {
    private fun ComposeUiTest.caixas() = onAllNodes(hasSetTextAction() and (hasContentDescription("Responder") or hasContentDescription("Fale com a Rami")))
    private fun ComposeUiTest.escrito() = caixas().fetchSemanticsNodes().map { it.config[SemanticsProperties.EditableText].text }
    private fun ComposeUiTest.comFoco() = caixas().fetchSemanticsNodes().indexOfFirst { it.config[SemanticsProperties.Focused] }
    private fun ComposeUiTest.abre(m: MesaPc, vararg ids: String) { ate("lista") { cs.lista?.isNotEmpty() == true }; runOnIdle { m.abreConversa(ids[0]); for (i in ids.drop(1)) m.aoLado("chat/conversa", mapOf("id" to i)) }; ate("conversas abertas") { ids.all { cs.aberta(it).carregada } && caixas().fetchSemanticsNodes().size == ids.size }; anda() }

    @Test fun `a primeira mensagem faz a conversa nascer e a caixa desce`() { cena(); janela { m ->
        ate("saudação") { ha(", Artur.") }; ate("o teclado já está na caixa") { comFoco() == 0 }; val antes = caixas()[0].getBoundsInRoot().top; assertTrue(antes in 440.dp..560.dp, "a caixa começa no meio: $antes")
        caixas()[0].performTextInput("o que tem hoje?"); tecla(Key.Enter); ate("o servidor recebeu") { sv.convs.values.any { it.recebidas.toList() == listOf("o que tem hoje?") } }; val c = sv.convs.values.first { it.recebidas.isNotEmpty() }
        ate("virou conversa") { m.uso.idDaConversa == c.id && ha("Pensando") }; anda(); assertTrue(caixas()[0].getBoundsInRoot().top > 900.dp); assertFalse(ha(", Artur.")); assertEquals(0, comFoco(), "continua escrevendo sem clicar"); assertEquals(listOf(""), escrito())
        sv.diz(c.id, "Hoje tem dentista"); ate("texto chegando") { ha("Hoje tem dentista") }; assertTrue(ha("Parar a resposta")); sv.termina(c.id, "Hoje tem dentista às 14h30."); ate("pronta") { ha("às 14h30.") && !ha("Parar a resposta") }; assertTrue(onNodeWithText("o que tem hoje?").getBoundsInRoot().top < 110.dp, "a pergunta para no alto")
    } }
    @Test fun `duas conversas respondem juntas, cada uma na sua, e o rascunho nao troca`() { cena(); janela { m -> abre(m, "c1", "c3")
        assertEquals(1, comFoco()); caixas()[0].performTextInput("para c1"); caixas()[1].performTextInput("para c3"); assertEquals(listOf("para c1", "para c3"), escrito())
        caixas()[0].performClick(); tecla(Key.Enter); ate("c1 recebeu") { sv.convs["c1"]!!.recebidas.toList() == listOf("para c1") }; assertEquals(listOf("", "para c3"), escrito()); assertTrue(sv.convs["c3"]!!.recebidas.isEmpty())
        caixas()[1].performClick(); tecla(Key.Enter); ate("c3 recebeu") { sv.convs["c3"]!!.recebidas.toList() == listOf("para c3") }; sv.diz("c1", "Alfa chegando"); sv.diz("c3", "Beta chegando"); ate("as duas") { ha("Alfa chegando") && ha("Beta chegando") }
        assertTrue(onNodeWithText("Alfa chegando", true).getBoundsInRoot().right < onNodeWithText("Beta chegando", true).getBoundsInRoot().left); assertTrue(Avisos.vendo(app, "c1") && Avisos.vendo(app, "c3")); assertFalse(Avisos.vendo(app, "c2"))
        sv.termina("c1", "Alfa pronta."); sv.termina("c3", "Beta pronta."); ate("prontas") { ha("Alfa pronta.") && ha("Beta pronta.") }
        // foi para outra área e voltou: as duas continuam lá, com o que ele escrevia
        caixas()[1].performTextInput("rascunho"); runOnIdle { m.trocar("chat/ajustes") }; anda(); assertTrue(ha("Aparência")); runOnIdle { m.abreConversa("c3") }; anda(); assertEquals(listOf("", "rascunho"), escrito())
    } }
    /** Um toque troca quem responde, e fica guardado no aparelho. As duas chaves nascem desligadas. */
    @Test fun `voz da conversa escolhe quem responde e a resposta adiantada`() { app.mv.prefs.edit().remove("voz.boca").remove("voz.adiantada").commit(); cena(); cs.mudarBocaRapida(false); cs.mudarAdiantada(false); janela { m -> runOnIdle { m.trocar("chat/ajustes") }; anda(); clica("Voz da conversa"); ate("a folha") { ha("Quem responde") && ha("Só Opus") && ha("Resposta adiantada") }; foto("voz-da-conversa-pc")
        clica("Boca rápida"); ate("ligou") { cs.bocaRapida && app.mv.prefs.getBoolean("voz.boca", false) && ha("passa para o Opus") }; assertFalse(cs.adiantada, "são duas chaves separadas"); clica("Resposta adiantada"); ate("a outra") { cs.adiantada && app.mv.prefs.getBoolean("voz.adiantada", false) }; foto("voz-da-conversa-pc-ligada")
        clica("Só Opus"); ate("voltou") { !cs.bocaRapida && !ha("passa para o Opus") }; assertTrue(cs.adiantada); runOnIdle { cs.mudarAdiantada(false) }
    } }
    @Test fun `na fila, mandar ja e parar com Esc`() { cena(); janela { m -> abre(m, "c3")
        caixas()[0].performTextInput("comece"); tecla(Key.Enter); ate("trabalhando") { ha("Parar a resposta") }; caixas()[0].performTextInput("e também isto"); tecla(Key.Enter); ate("na fila") { ha("Depois: e também isto") }
        clica("Mandar já"); ate("foi como orientação") { sv.convs["c3"]!!.orientacoes.toList() == listOf("e também isto") }; ate("saiu da fila") { !ha("Depois:") }
        tecla(Key.Escape); ate("parar") { ha("Parando") || sv.pedidos.any { it.endsWith("/parar") } }
    } }
    /** A caixa única, com a rede que pisca: a falha volta antes do quadro seguinte, e quem tenta de novo tem de continuar tentando. Sem isso a fala ficava presa em "sai quando a rede voltar" até ele reabrir a conversa. */
    @Test fun `caixa unica, rede que pisca nao prende a fala`() { app.mv.prefs.edit().putBoolean("porta.ligada", true).putBoolean("porta.existe", true).commit(); cena(); val chegaram = java.util.concurrent.CopyOnWriteArrayList<String>()
        sv.quadro = { m, p, b -> if (p != "/api/hermes/porta") null else 200 to if (m == "GET") objeto("ligada" to true, "duvidas" to emptyList<String>()) else { chegaram += b!!.txt("texto"); objeto("fala" to b.txt("id"), "estado" to "levada", "texto" to b.txt("texto"), "em" to System.currentTimeMillis(), "conversa" to objeto("id" to "c3", "titulo" to "Casa", "nova" to false), "run_id" to "", "opcoes" to emptyList<String>()) } }
        janela { _ -> ate("a caixa abriu") { ha("Fale com a Rami") && cs.porta.ligada && cs.una }; anda(); sv.fora = true; caixas()[0].performTextInput("a rede piscou"); tecla(Key.Enter); ate("guardou") { ha("sai quando a rede voltar") }
            repeat(400) { mainClock.advanceTimeBy(1, ignoreFrameDuration = true); Thread.sleep(6) } /* de 1 em 1 ms: a falha chega entre dois quadros */; assertNotEquals(Situacao.SEM_REDE, app.mv.sincronia.situacao.value, "a prova é da rede que volta antes de a sincronia notar"); sv.fora = false
            ate("a fala saiu", 25) { "a rede piscou" in chegaram }; anda(1500); assertEquals(1, chegaram.size); assertFalse(ha("sai quando a rede voltar")) } }
    @Test fun `sem rede guarda, avisa e manda uma vez so quando volta`() { cena(); janela { m -> abre(m, "c3"); sv.fora = true
        caixas()[0].performTextInput("sem rede agora"); tecla(Key.Enter); ate("guardada") { ha("sai quando a rede voltar") }; ate("linha da caixa") { ha("Sem conexão") }; assertEquals(listOf(""), escrito())
        sv.fora = false; ate("chegou", 30) { sv.convs["c3"]!!.recebidas.isNotEmpty() }; anda(3000); assertEquals(listOf("sem rede agora"), sv.convs["c3"]!!.recebidas.toList()); ate("sem marca") { !ha("sai quando a rede voltar") }
    } }
    /** O servidor respondeu que não deu: ela fica na conversa, com o motivo, e ele escolhe. */
    @Test fun `nao enviada, tentar de novo manda uma vez e tirar devolve o texto`() { cena(); var recusa = true
        sv.quadro = { m, p, _ -> if (recusa && m == "POST" && p.endsWith("/enviar")) 503 to objeto("error" to objeto("code" to "hermes_offline", "message" to "O Hermes está fora do ar.")) else null }
        janela { m -> abre(m, "c3"); caixas()[0].performTextInput("compra pilha"); tecla(Key.Enter); ate("não enviada") { ha("não enviada") && ha("O Hermes está fora do ar.") && ha("compra pilha") }; assertEquals(listOf(""), escrito()); foto("nao-enviada")
            caixas()[0].performTextInput("outra"); tecla(Key.Enter); anda(); assertEquals(listOf("outra"), escrito(), "a seguinte espera na caixa"); caixas()[0].performTextReplacement("")
            recusa = false; clica("Tentar de novo"); ate("chegou") { sv.convs["c3"]!!.recebidas.toList() == listOf("compra pilha") }; ate("sem marca") { !ha("não enviada") }; anda(1500); assertEquals(1, sv.convs["c3"]!!.recebidas.size); sv.termina("c3", "Anotado."); ate("pronta") { ha("Anotado.") }
            recusa = true; caixas()[0].performTextInput("melhor não"); tecla(Key.Enter); ate("parou") { ha("não enviada") }; clica("Tirar"); ate("voltou para a caixa") { escrito() == listOf("melhor não") }; ate("saiu da conversa") { !ha("não enviada") }; recusa = false; anda(2500); assertEquals(1, sv.convs["c3"]!!.recebidas.size, "a tirada não vai") } }
    /** Com a caixa vazia, o Ctrl Z é do aviso na tela; antes ele trazia de volta o texto que já tinha ido. Com texto nela, continua sendo dela. */
    @Test fun `Ctrl Z com a caixa vazia desfaz o aviso, e com texto e do texto`() { cena(); janela { m -> abre(m, "c3"); var desfez = 0
        caixas()[0].performTextInput("já foi"); tecla(Key.Enter); ate("chegou") { sv.convs["c3"]!!.recebidas.toList() == listOf("já foi") }; anda(); assertEquals(0, comFoco())
        runOnIdle { m.uso.casca.aviso("Mudou", desfazer = { desfez++ }) }; anda(200); tecla(Key.Z, ctrl = true); anda(200); assertEquals(1, desfez, "o aviso"); assertEquals(listOf(""), escrito(), "o enviado não volta para a caixa")
        caixas()[0].performTextInput("escrevendo"); runOnIdle { m.uso.casca.aviso("Outra", desfazer = { desfez++ }) }; anda(200); tecla(Key.Z, ctrl = true); anda(200); assertEquals(1, desfez, "com texto na caixa, o Ctrl Z é do texto")
    } }
    @Test fun `renomear pelo titulo e apagar com volta`() { cena(); janela { m -> abre(m, "c3")
        clica("Lista do mercado, opções da conversa"); anda(200); clica("Renomear"); anda(200); onNodeWithContentDescription("Nome da conversa").performTextReplacement("Compras"); tecla(Key.Enter); ate("servidor") { sv.convs["c3"]!!.titulo == "Compras" }; ate("na tela") { ha("Compras, opções da conversa") }
        clica("Compras, opções da conversa"); anda(200); clica("Apagar"); anda(300); ate("aviso") { ha("Conversa apagada") }; assertEquals("chat/inicio", m.uso.tela.id); tecla(Key.Z, ctrl = true); anda(6500); assertNotNull(sv.convs["c3"], "o Ctrl Z trouxe de volta"); assertTrue(cs.lista!!.any { it.id == "c3" })
    } }
    @Test fun `o pedido do agente aparece na conversa e responder resolve`() { cena(); janela { m -> abre(m, "c2"); ate("cartão") { ha("servidor/instalar.sh") && ha("Autorizar") || ha("Publicar?") }
        ate("menu diz") { ha("1 pede você") }; onAllNodes(hasText("Não autorizar") or hasText("Não publicar")).onFirst().performClick(); ate("respondeu") { sv.pedidos.any { it.endsWith("run_ag1/aprovacao") } }; ate("o menu apaga") { !ha("1 pede você") }
    } }
    @Test fun `modelo e permissao no balao, YOLO so com confirmacao`() { cena(); janela { m -> abre(m, "c3"); ate("modelo na caixa") { ha("Opus 5.6, Inteligente") }
        onNode(hasContentDescription("Modelo, permissão e plano: Opus 5.6, Inteligente")).performClick(); anda(300); assertTrue(ha("Sonnet 5.6") && ha("Raciocínio") && ha("Quando pedir seu OK"))
        clica("YOLO"); anda(400); assertEquals("smart", sv.convs["c3"]!!.modo); clica("Ligar YOLO"); ate("servidor") { sv.convs["c3"]!!.modo == "yolo" }; ate("desfazer") { ha("YOLO ligado nesta conversa") }; clica("Desfazer"); ate("voltou") { sv.convs["c3"]!!.modo == "smart" }
        clica("Sonnet 5.6"); ate("modelo guardado") { sv.pref["rami"].obj()?.txt("modelo") == "sonnet" }; tecla(Key.Escape); anda(300); ate("na caixa") { ha("Sonnet 5.6, Inteligente") }
    } }
    @Test fun `ditar, gravar e falar tomam a caixa, e Esc devolve`() { cena(); val mics = java.util.concurrent.CopyOnWriteArrayList<BooleanArray>()
        val escuta = { object : Escuta { val on = booleanArrayOf(false).also(mics::add); override fun abrir(ouvir: (ByteArray, Int) -> Unit, perdeu: () -> Unit): String? { on[0] = true; return null }; override fun fechar(depois: () -> Unit) { on[0] = false; depois() } } }; novaEscuta = { escuta() }
        novoAparelhoDeVoz = { object : AparelhoDeVoz { override fun entrar(perdeu: (String) -> Unit): String? = null; override fun sair() {}; override fun microfone(semEco: Boolean) = escuta(); override fun sinal(s: Sinal) {}; override fun verPortugues(e: (PortuguesLocal) -> Unit) = e(PortuguesLocal.NAO_TEM); override fun baixarPortugues(e: (PortuguesLocal) -> Unit) {}; override fun ouvido(mudou: () -> Unit, falhou: (String) -> Unit): Ouvido = error("")
            override fun boca(comecou: (Int) -> Unit, acabou: (Int) -> Unit) = object : Boca { override fun preparar(pronta: (String?) -> Unit) = pronta(null); override fun falar(n: Int, texto: String) {}; override fun calar() {}; override fun fechar() {} } } }
        janela { m -> abre(m, "c1", "c3"); caixas()[1].performTextInput("já tinha"); onAllNodesWithContentDescription("Ditar")[1].performClick(); ate("ouvindo") { cs.aberta("c3").ditado?.fase == Ditado.Fase.OUVINDO && mics.count { it[0] } == 1 }; anda(); foto("ditado")
            onAllNodesWithContentDescription("Ditar")[0].performClick(); ate("um microfone por vez") { cs.aberta("c1").ditado != null && mics.count { it[0] } == 1 }; tecla(Key.Escape); ate("Esc devolve") { cs.aberta("c1").ditado == null }; anda(); assertEquals("já tinha", cs.aberta("c3").texto)
            onAllNodesWithContentDescription("Conversar por voz")[0].performClick(); ate("voz") { ha("Ouvindo") && ha("Encerrar") }; anda(); foto("voz"); clica("Encerrar"); ate("acabou") { cs.porVoz == null && !ha("Encerrar") }; assertEquals(0, mics.count { it[0] })
        } }
    @Test fun `anexo aparece na conversa certa e vai com ela`() { cena(); janela { m -> abre(m, "c1", "c3")
        runOnIdle { cs.anexador.por(cs.aberta("c3"), Anexo("x1", "planilha.txt", "text/plain", 3, File(app.filesDir, "anexos/x1.txt").apply { parentFile.mkdirs(); writeText("abc") })) }; ate("um só") { onAllNodesWithText("planilha.txt").fetchSemanticsNodes().size == 1 }; assertTrue(onNodeWithText("planilha.txt").getBoundsInRoot().left > caixas()[0].getBoundsInRoot().right)
        ate("subiu") { cs.aberta("c3").anexos.all { it.estado == Anexo.Estado.PRONTO } }; caixas()[1].performClick(); tecla(Key.Enter); ate("foi") { sv.convs["c3"]!!.recebidas.any { "[[arquivo:" in it } }; assertTrue(sv.convs["c1"]!!.recebidas.isEmpty())
    } }
    @Test fun `agente e arquivo abrem ao lado, e a conversa ao lado de uma area`() { cena(); janela { m -> abre(m, "c2"); runOnIdle { m.uso.casca.ir("chat/agente", "id" to "ag1") }; ate("agente ao lado") { m.painel != null && ha("Corrigir este agente") }; assertEquals("c2", m.uso.idDaConversa); foto("agente-ao-lado")
        runOnIdle { m.trocar("chat/ajustes") }; anda(); clica("Conversa ao lado"); ate("ao lado") { m.painel?.coluna?.conversa == true && caixas().fetchSemanticsNodes().size == 1 }; caixas()[0].performTextInput("daqui"); tecla(Key.Enter); ate("recebeu") { sv.convs.values.any { "daqui" in it.recebidas } }
    } }
    @Test fun `a entrada e uma coluna estreita no meio da janela`() { runDesktopComposeUiTest(1920, 1080) { naoPintar(); val a = Aparencia(app, app.mv.prefs)
        setContent { CompositionLocalProvider(LocalContext provides app, LocalMv provides app.mv) { ComAparencia(a) { androidx.compose.foundation.layout.Box { TelaEntrar { } } } } }; waitForIdle(); val b = onNode(hasText("Entrar com o Google") and hasClickAction()).getBoundsInRoot()
        assertEquals(420f, (b.right - b.left).value, 1f); assertEquals(960f, (b.left + b.right).value / 2, 1f) } }
    @Test fun `a conta que nao abriu e explicada na entrada, com o botao de entrar`() { for ((l, h) in listOf(1100 to 760, 1920 to 1080, 3440 to 1440)) for (e in listOf(false, true)) runDesktopComposeUiTest(l, h) { naoPintar(); app.mv.prefs.edit().putString("novo.tema", if (e) "ESCURO" else "CLARO").commit(); val a = Aparencia(app, app.mv.prefs); app.mv.recadoLogin.value = CONTA_FECHADA
        setContent { CompositionLocalProvider(LocalContext provides app, LocalMv provides app.mv) { ComAparencia(a) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(Cor.bg)) { TelaEntrar { } } } } }; anda(); onNode(hasText(CONTA_FECHADA)).assertIsDisplayed(); onNode(hasText("Entrar com o Google") and hasClickAction()).assertIsDisplayed().assertIsEnabled(); foto("conta-fechada-$l${if (e) "-escuro" else ""}"); app.mv.recadoLogin.value = null } }
    @Test fun `mouse parado no meio da tela nao escolhe a linha da busca`() { cena(); janela { m -> ate("lista") { cs.lista?.isNotEmpty() == true }; val meio = androidx.compose.ui.geometry.Offset(960f, 640f); onRoot().performMouseInput { moveTo(meio) }; anda(200); tecla(Key.K, ctrl = true); anda(300)
        onRoot().performMouseInput { moveTo(meio) } /* o sistema repete a posição quando algo aparece debaixo do mouse */; anda(200); assertEquals(0, m.paleta!!.em); onAllNodes(hasSetTextAction() and hasContentDescription("Buscar")).onLast().performTextInput("agentes"); onRoot().performMouseInput { moveTo(meio) }; anda(200); tecla(Key.Enter); ate("abriu o que ele escreveu") { m.uso.tela.id == "chat/agentes" }
        tecla(Key.K, ctrl = true); anda(300); onRoot().performMouseInput { moveTo(meio + androidx.compose.ui.geometry.Offset(4f, 0f)) }; anda(200); assertTrue(m.paleta!!.em > 0, "mexer de verdade escolhe") } }
    @Test fun `fotos nas tres larguras`() { cena(); if (System.getenv("MV_FOTOS") == null) return
        for ((l, a) in listOf(1100 to 760, 1920 to 1080, 3440 to 1440)) for (e in listOf(false, true)) { val s = "$l${if (e) "-escuro" else ""}"
            janela(l, a, e) { m -> ate("lista") { cs.lista?.isNotEmpty() == true }; anda(1500); foto("vazio-$s"); abre(m, "c1"); foto("conversa-$s"); if (l > 1100) { abre(m, "c1", "c3", "c2"); foto("lado-$s") } else { runOnIdle { m.aoLado("chat/conversa", mapOf("id" to "c3")); m.aoLado("chat/conversa", mapOf("id" to "c2")) }; anda(); foto("lado-$s") }
                run { runOnIdle { m.abrePaleta() }; foto("busca-$s"); runOnIdle { m.voltar(); m.telaNoPainel("chat/agentes") }; foto("agentes-ao-lado-$s"); runOnIdle { m.trocar("chat/agentes") }; anda(); foto("agentes-$s"); runOnIdle { m.trocar("chat/planos") }; anda(); foto("planos-$s"); runOnIdle { m.trocar("chat/ajustes") }; anda(); foto("ajustes-$s") } }
        } }
}
