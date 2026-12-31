package app.minhavida

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import app.minhavida.pc.Sistema
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.awt.EventQueue
import java.time.LocalDate

/** Cada quadro que o relógio do teste avança pinta a janela inteira pelo processador, e era aí que ficavam dois terços do tempo das provas do computador. Só a foto precisa da pintura.
 *  Com o recorte fechado, a tela é montada, medida e o código de desenho do app roda igual; só os pontos não são pintados. [pintando] abre o recorte, e a captura redesenha tudo antes de fotografar.
 *  Esqueceu o [pintando]? A foto sai vazia e a comparação falha: não passa calada. */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.naoPintar() { folha().apply { save(); clipRect(Rect.makeWH(0f, 0f)) } }
@OptIn(ExperimentalTestApi::class)
fun <T> ComposeUiTest.pintando(f: () -> T): T { val c = folha(); if (c.saveCount < 2) return f(); c.restore(); try { return f() } finally { naoPintar() } }
@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.folha(): Canvas = (generateSequence<Class<*>>(javaClass) { it.superclass }.firstNotNullOf { k -> k.declaredMethods.find { it.name == "getSurface" } }.apply { isAccessible = true }.invoke(this) as Surface).canvas

/** Espera o trabalho de fundo do app (ler, guardar, fazer conta) acabar, no máximo 3 s, depois de [minimo] ms de relógio de verdade.
 *  Tempo fixo ou contado em quadros falhava com o notebook cheio, e passou a sobrar pouco com os quadros sem pintura: a prova olhava antes de o app terminar. Um alarme falso custa uma volta inteira.
 *  Quem só espera a rede tem 100 ms: a resposta do servidor de mentira chega antes disso, e a conexão ao vivo de uma conversa fica aberta sem nada para chegar. */
fun sossega(minimo: Long = 0) {
    if (minimo > 0) Thread.sleep(minimo); val t0 = System.nanoTime(); var quieto = 0; var quem: Thread? = null
    while (System.nanoTime() - t0 < 3_000_000_000) { if (!EventQueue.isDispatchThread()) EventQueue.invokeAndWait { }; quem = trabalhando(System.nanoTime() - t0 < 100_000_000); if (quem != null) quieto = 0 else if (++quieto == 2) return; Thread.sleep(2) }
    println("sossega: 3 s e «${quem?.name}» segue em ${quem?.stackTrace?.take(3)?.joinToString(" < ")}") // se voltar a demorar, o registro diz quem segurou
}
private fun trabalhando(rede: Boolean): Thread? {
    var g = Thread.currentThread().threadGroup; while (g.parent != null) g = g.parent
    val l = arrayOfNulls<Thread>(g.activeCount() * 2 + 16); val n = g.enumerate(l, true)
    return (0 until n).map { l[it]!! }.firstOrNull { t -> t !== Thread.currentThread() && (t.name.startsWith("DefaultDispatcher-worker") || t.name.startsWith("pool-")) && (t.state == Thread.State.RUNNABLE || t.state == Thread.State.BLOCKED) && (rede || !naRede(t)) }
}
/** Parada à espera de dados numa conexão: para o Java é RUNNABLE, mas não há trabalho nenhum. */
private fun naRede(t: Thread) = t.stackTrace.firstOrNull()?.let { it.isNativeMethod && it.className.startsWith("sun.nio.ch.") } == true

/** Foto do computador só se compara ponto a ponto no notebook: cada sistema desenha a letra do seu jeito. MV_FOTOS_AQUI=1 compara mesmo assim, para medir a diferença.
 *  Quem pula por aqui, ou escreve [FALTOU_FOTO], é o que o notebook ainda roda quando a bateria foi feita no PC do Artur (ferramentas/pc/pc.py). */
val FOTOS_AQUI = System.getenv("MV_FOTOS_AQUI") == "1" || !Sistema.WINDOWS && System.getenv("CI") == null
const val FALTOU_FOTO = "#falta-foto: esta prova rodou sem comparar a foto"
fun soComFotos() = assumeTrue(FOTOS_AQUI, "só no notebook")
/** Os exemplos vivem em 23/12/2026: no notebook e no PC do Artur o relógio dos testes está parado nesse dia; no GitHub, não. */
fun soComRelogioParado() = assumeTrue(LocalDate.now().toString() == "2026-12-23", "só com o relógio parado")
