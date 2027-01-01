package app.minhavida.dados

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * De quanto em quanto tempo as telas perguntam ao servidor. No celular a tela apagada já para tudo. No computador a janela fica aberta de noite, atrás de um
 * jogo ou com a tampa fechada, e perguntava mais de 70 vezes por minuto para ninguém: em 31/12/2026 isso gastou os 100 mil pedidos do dia (docs/nativo/LIMITE.md).
 * Sem mouse nem teclado na janela por PRAZO, cada tela passa a perguntar a cada DEVAGAR. O primeiro toque acorda todas na hora. Os avisos não passam por aqui.
 */
object Ritmo {
    const val PRAZO = 10 * 60_000L; const val DEVAGAR = 30_000L
    /** Só o programa de computador muda (Principal.kt). */
    val semUso = MutableStateFlow(false)
    @Volatile private var ultimo = 0L
    fun mexeu(agora: Long = System.nanoTime() / 1_000_000) { ultimo = agora; semUso.value = false }
    fun conferir(agora: Long = System.nanoTime() / 1_000_000) { if (agora - ultimo >= PRAZO) semUso.value = true }
    /** No lugar do delay entre duas perguntas. */
    suspend fun pausa(ms: Long) { delay(ms); if (semUso.value && ms < DEVAGAR) withTimeoutOrNull(DEVAGAR - ms) { semUso.first { !it } } }
}
