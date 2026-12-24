package app.minhavida.nucleo

import java.time.Instant
import java.time.ZoneId

/**
 * Silêncio das mensagens da Rami neste aparelho, por uma hora. Guarda também o começo: uma mensagem que terminou durante ele
 * pode ser entregue depois (celular sem rede, nova tentativa do servidor), e nem assim é notificada. Pedido de aprovação não passa por aqui.
 */
data class Silencio(val de: Long = 0, val ate: Long = 0) {
    /** Vale do toque até a hora do fim, sem contar ela. Relógio atrasado para antes do começo também o encerra, com folga para o acerto automático da hora. */
    fun vale(agora: Long) = agora < ate && agora >= de - FOLGA
    /** em: quando a mensagem ficou pronta, se quem avisa souber. */
    fun cala(agora: Long, em: Long? = null) = vale(agora) || (em != null && em >= de && em < ate)
    /** "Voltar a avisar": acaba agora, e o que já chegou continua calado. */
    fun encerrar(agora: Long) = if (vale(agora)) copy(ate = agora) else this
    /** "Em silêncio até 15:42" ou "Em silêncio até 00:20 de amanhã". null = não há silêncio. */
    fun texto(agora: Long, fuso: ZoneId = ZoneId.systemDefault()): String? {
        if (!vale(agora)) return null
        val fim = Instant.ofEpochMilli(ate).atZone(fuso); val hoje = Instant.ofEpochMilli(agora).atZone(fuso).toLocalDate()
        return "Em silêncio até %02d:%02d".format(fim.hour, fim.minute) + if (fim.toLocalDate() > hoje) " de amanhã" else ""
    }
    companion object {
        const val DURA = 3_600_000L; private const val FOLGA = 60_000L
        fun umaHora(agora: Long) = Silencio(agora, agora + DURA)
    }
}
