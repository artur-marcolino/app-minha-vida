package app.minhavida

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runDesktopComposeUiTest // tudo numa linha só, como no programa de verdade
import androidx.compose.ui.unit.Density
import app.minhavida.dados.*
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.Kobo
import kotlin.test.fail

/** A casca do computador inteira, com barra e painel, contra o servidor de mentira. Cada classe de teste roda no seu processo. */
@OptIn(ExperimentalTestApi::class)
abstract class ProvaPc {
    init { System.setProperty("kotlinx.coroutines.test.default_timeout", "4m") } // o padrão é 1 min, curto para uma volta por todas as telas
    protected val sv = ServidorDeConversas.also { it.servidor }
    protected val app = App().also { it.getSharedPreferences("prefs", 0).edit().clear().commit(); it.getSharedPreferences("sessao", 0).edit().putString("t", "teste").commit(); Cena.guardar(it) }
    protected val cs get() = Conversas.de(app)

    /** larg e alt em dp. Meia escala: as medidas são as mesmas, com um quarto dos pontos para desenhar. */
    protected fun janela(inicio: List<Rota>, larg: Int = 1366, alt: Int = 820, escala: Float = .5f, f: DesktopComposeUiTest.(Navegador) -> Unit) = runDesktopComposeUiTest((larg * escala).toInt(), (alt * escala).toInt()) { naoPintar()
        lateinit var nav: Navegador
        setContent { CompositionLocalProvider(LocalContext provides app, LocalDensity provides Density(escala)) { Kobo { nav = remember { Navegador(inicio) }; CascaPc(nav) } } }
        f(nav)
    }
    protected fun ComposeUiTest.ha(t: String) = onAllNodes(hasText(t, true, true) or hasContentDescription(t, true, true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    protected fun ComposeUiTest.textos() = onAllNodes(hasText("", true), useUnmergedTree = true).fetchSemanticsNodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.map { it.text.take(60) }
    /** O relógio do teste anda junto com o de verdade: as leituras do servidor têm espera. */
    protected fun ComposeUiTest.ate(oque: String, s: Int = 12, f: () -> Boolean) {
        val fim = System.nanoTime() + s * 1_000_000_000L
        while (!f()) { if (System.nanoTime() > fim) fail("não aconteceu: $oque. Na tela: ${textos()}. Lista: ${cs.lista} ${cs.erroLista}. Pedidos: ${sv.pedidos.takeLast(25)}"); mainClock.advanceTimeBy(100); waitForIdle(); Thread.sleep(60) }
    }
}

/** Dados de mentira com listas cheias e textos compridos, para olhar e medir todas as telas do computador. */
object CenaPc {
    val longo = "## O que ficou decidido\n\n" + (1..5).joinToString("\n\n") { "Parágrafo $it, comprido de propósito: a reunião começou com o levantamento do que falta para a entrega, passou pelos prazos de cada parte e terminou com a divisão do trabalho entre as três pessoas do grupo, cada uma com uma data e uma forma de conferir se o que entregou serve para a próxima etapa." } + "\n\n- [x] juntar os dados\n- [ ] escrever a introdução\n- [ ] revisar as tabelas\n\n| Etapa | Quem | Prazo |\n|---|---|---|\n| Dados | Ana | 28/12 |\n| Texto | Beto | 04/01 |"

    val telas = listOf(Rota(Area.HOJE), Rota(Area.AGENDA), Rota(Area.AGENDA, "novo"), Rota(Area.TAREFAS), Rota(Area.TAREFAS, "nova"), Rota(Area.FINANCAS), Rota(Area.FINANCAS, "novo"), Rota(Area.FINANCAS, "inv"), Rota(Area.HABITOS), Rota(Area.HABITOS, "novo"), Rota(Area.HABITOS, "habito:1"),
        Rota(Area.NOTAS), Rota(Area.NOTAS, "nota:longa"), Rota(Area.NOTAS, "nova:x:"), Rota(Area.ESTUDOS), Rota(Area.ESTUDOS, "estatisticas"), Rota(Area.ESTUDOS, "sessao:dk1"), Rota(Area.ESTUDOS, "cards"), Rota(Area.ZZZ), Rota(Area.ZZZ, "aba:agentes"), Rota(Area.ZZZ, "aba:motores"), Rota(Area.ZZZ, "aba:equipes"), Rota(Area.ZZZ, "agente:1011"), Rota(Area.PLANOS), Rota(Area.AJUSTES), Rota(Area.BUSCA), Rota(Area.BUSCA, "a"),
        Rota(Area.RAMI), Rota(Area.RAMI, "lista"), Rota(Area.RAMI, "agentes"), Rota(Area.RAMI, "agente:ag1"), Rota(Area.RAMI, "conversa:c1"))

    fun dados(app: App) {
        CenaTelas.guardar(app, app.mv)
        app.mv.prefs.edit().putBoolean("pc.painel", true).commit()
        app.mv.mudarItens("notes") { l -> l + objeto("id" to "longa", "title" to "Reunião do grupo de estatística", "body" to longo, "updated" to 1798030800000) + (1..14).map { objeto("id" to "n$it", "title" to "Nota número $it", "body" to "Uma linha qualquer desta nota, com o começo do que ela diz.", "updated" to 1798030800000 - it * 86_400_000L) } }
        app.mv.mudarItens("tx") { l -> l + (1..26).map { objeto("id" to "t$it", "type" to "out", "desc" to listOf("Mercado Extra", "Uber", "iFood", "Farmácia", "Livraria")[it % 5], "amount" to 20 + it * 7, "cat" to listOf("Mercado", "Transporte", "Restaurantes", "Saúde", "Compras")[it % 5], "date" to "2026-12-%02d".format(1 + it % 23)) } }
        app.mv.mudarItens("tasks") { l -> l + (1..9).map { objeto("id" to "k$it", "title" to "Tarefa de exemplo número $it", "due" to if (it > 6) "" else "2026-12-%02d".format(23 + it), "prio" to 1 + it % 3, "done" to false) } }
    }
    /** A arrumação guardada da última vez, com tantas conversas. */
    fun lado(app: App, n: Int) = app.mv.prefs.edit().apply { if (n < 2) remove("pc.conversas") else putString("pc.conversas", objeto("uso" to 1, "vagas" to listOf("conversa:c1", "conversa:c2", "conversa:c3", "", "agente:ag1").take(n).mapIndexed { i, x -> objeto("n" to i, "peso" to 1, "arg" to x) }).toString()) }.commit()
    fun conversas() {
        val resposta = "Você tem cerca de **três horas livres** até o dentista. Cabem bem:\n\n- **13:30 · Renovar a CNH** (está atrasada, leva uns 40 min)\n- **14:30 · Enviar relatório mensal**\n\nSe sobrar tempo, dá para adiantar a leitura do capítulo de amostragem, que é curto e cai na prova de quinta; deixei a parte de estimadores para o fim de semana porque ela pede papel e uma hora inteira sem interrupção."
        ServidorDeConversas.conversa("c1", "Antes das 16h", 3, "O que cabe antes do dentista?", resposta, "E amanhã?", resposta); ServidorDeConversas.conversa("c2", "Correção da Agenda", 9, "arruma a Agenda e publica", "Pus um agente nisso."); ServidorDeConversas.conversa("c3", "Lista do mercado", 70, "Monte a lista do mercado", "Anotei arroz, feijão e café. Falta algo?")
        for (i in 1..9) ServidorDeConversas.conversa("v$i", "Conversa antiga $i", 1500L * i, "oi", "oi")
        ServidorDeConversas.agentes += ServidorDeConversas.Ag("ag1", "c2", "Publicar a correção da Agenda", "rodando", true); ServidorDeConversas.agentes += ServidorDeConversas.Ag("ag2", "c1", "Gráfico de gastos por categoria", "rodando"); ServidorDeConversas.agentes += ServidorDeConversas.Ag("ag3", "c3", "Planilha do aluguel", "pronto")
    }

}
