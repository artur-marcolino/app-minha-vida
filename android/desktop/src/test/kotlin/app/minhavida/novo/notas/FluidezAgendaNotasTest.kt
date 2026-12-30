package app.minhavida.novo.notas

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import app.minhavida.novo.AgendaExemplo
import app.minhavida.novo.NotasExemplo
import app.minhavida.novo.agenda.*
import app.minhavida.nucleo.*
import kotlinx.serialization.json.JsonPrimitive
import org.junit.jupiter.api.Assumptions.assumeTrue
import kotlin.test.*

/**
 * Quanto custa cada quadro da Agenda e das Notas no computador, em 1920x1080, com o desenho feito pelo processador (pior que na placa de vídeo). Digitar é medido depois de 60 letras: antes disso o Java ainda está compilando o que usa, e o número sai três vezes maior. Só roda pedido, porque o tempo depende de quem mais usa a máquina:
 *   MV_MEDIR=1 ferramentas/bancada.sh compilar :desktop:test --tests '*FluidezAgendaNotasTest*'     o resultado fica em android/desktop/build/fluidez-an.txt
 */
@OptIn(ExperimentalTestApi::class)
class FluidezAgendaNotasTest {
    private val sai = StringBuilder()
    @AfterTest fun solta() { HORA_DE_FOTO = null }
    private fun MesaDeFoto.mede(nome: String, vezes: Int, quadros: Int, frio: Int = 3, f: MesaDeFoto.(Int) -> Unit) { repeat(frio) { f(it); repeat(quadros) { u.mainClock.advanceTimeByFrame() }; u.waitForIdle() } // aquece
        val t = ArrayList<Double>(); repeat(vezes) { v -> val a = System.nanoTime(); f(v + 3); u.mainClock.advanceTimeByFrame(); t += (System.nanoTime() - a) / 1e6; repeat(quadros - 1) { val b = System.nanoTime(); u.mainClock.advanceTimeByFrame(); t += (System.nanoTime() - b) / 1e6 }; u.waitForIdle() }
        t.sort(); val p = { q: Double -> t[(t.size * q).toInt().coerceAtMost(t.size - 1)] }; sai.append("%-26s quadros %4d  p50 %5.1f  p90 %5.1f  p99 %5.1f  pior %5.1f  acima de 16: %d\n".format(nome, t.size, p(.5), p(.9), p(.99), t.last(), t.count { it > 16.7 })) }
    private fun MesaDeFoto.meio(nome: String) = u.onAllNodesWithContentDescription(nome, substring = true)[0].fetchSemanticsNode().boundsInRoot.center
    private fun MesaDeFoto.clica(p: Offset) = u.onRoot().performMouseInput { moveTo(p); press(); release() }
    @Test fun mede() { assumeTrue(System.getenv("MV_MEDIR") == "1", "só quando pedido")
        mesaDeFoto("agenda/inicio", "d" to AgendaExemplo.HOJE, dados = AgendaExemplo.dados, pintar = true, antes = { java.io.File(it.filesDir, "agenda").deleteRecursively(); AgendaExemplo.antes(it, "cheio") }, depois = { AgendaExemplo.depois(it, it.mv) }) {
            mede("parado (agenda)", 4, 30) { }
            val ante = meio("Anterior"); val prox = meio("Próximo"); mede("agenda: trocar de semana", 11, 24) { clica(if (it % 2 == 0) prox else ante) }
            val b = meio("Dentista, "); mede("agenda: arrastar", 60, 1) { i -> u.onRoot().performMouseInput { if (i == 0) { moveTo(b); press(); moveTo(b + Offset(8f, 8f)) }; moveTo(b + Offset((i % 9) * 30f, (i % 13) * 22f)) } }; u.onRoot().performKeyInput { pressKey(Key.Escape) }; u.onRoot().performMouseInput { release() }; anda()
        }
        val longa = { n: Int -> (1..n).joinToString("\n") { if (it % 12 == 0) "## Parte $it" else if (it % 3 == 0) "- [ ] item $it" else "Linha $it com um texto um pouco comprido para quebrar em duas quando a coluna da nota é estreita como aqui." } }
        mesaDeFoto("notas/inicio", pintar = true, antes = { NotasExemplo.semear(it, it.mv, "trezentas"); it.mv.mudarItens("notes") { l -> l + listOf(60, 200, 600).map { n -> objeto("id" to "l$n", "title" to "Longa $n", "body" to longa(n), "pinned" to JsonPrimitive(true), "grp" to null, "updated" to 1L) } } }, depois = { AgendaExemplo.depois(it, it.mv) }) {
            mede("parado (notas)", 4, 30) { }
            val lista = Offset(450f, 700f); mede("notas: rolar 300", 40, 3) { i -> u.onRoot().performMouseInput { moveTo(lista); scroll(if (i % 40 < 20) 3f else -3f) } }; u.onRoot().performMouseInput { moveTo(lista); scroll(-400f) }; anda()
            for (n in listOf(60, 200, 600)) { clica(meio("Longa $n")); anda(); u.onAllNodesWithContentDescription("Texto da nota")[0].performClick(); anda(10); mede("notas: digitar em $n", 30, 1, 60) { u.onAllNodesWithContentDescription("Texto da nota")[0].performTextInput("a") }; u.onRoot().performKeyInput { pressKey(Key.Escape) }; anda() }
        }
        // régua: um campo comum do Compose, sem nada nosso, com o mesmo texto. A diferença para "notas: digitar" é o que a nota custa
        for (n in listOf(60, 200, 600)) androidx.compose.ui.test.v2.runDesktopComposeUiTest(1920, 1080) { mainClock.autoAdvance = false; val st = androidx.compose.foundation.text.input.TextFieldState(longa(n))
            setContent { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) { androidx.compose.foundation.text.BasicTextField(st, androidx.compose.ui.Modifier.width(620.dp).testTag("comum")) } }; repeat(10) { mainClock.advanceTimeByFrame() }; onNodeWithTag("comum").performClick()
            val t = ArrayList<Double>(); repeat(90) { val a = System.nanoTime(); onNodeWithTag("comum").performTextInput("a"); mainClock.advanceTimeByFrame(); if (it > 59) t += (System.nanoTime() - a) / 1e6 }; t.sort(); sai.append("régua: campo comum em %-3d  p50 %5.1f  p90 %5.1f\n".format(n, t[15], t[26])) }
        java.io.File("build/fluidez-an.txt").writeText(sai.toString()); println(sai)
    }
}
