package app.minhavida.nucleo

import java.time.Instant
import java.time.ZoneId

/** Silêncio das mensagens da Rami neste aparelho, de um instante até outro (ms, no relógio daqui). Pedido de aprovação não passa por aqui: ele sempre avisa. */
data class Silencio(val de: Long = 0, val ate: Long = 0) {
    /** Está valendo agora. Se alguém atrasar o relógio, falta mais de uma hora para acabar: aí já não vale, em vez de calar por horas. */
    fun vale(agora: Long): Boolean = ate - agora in 1..HORA + FOLGA
    /** A mensagem fica sem aviso: ou o silêncio vale agora, ou ela terminou durante ele e só chegou aqui depois. */
    fun cala(agora: Long, mensagem: Long = agora): Boolean = vale(agora) || mensagem in de until ate
    /** "Voltar a avisar". Guarda até onde valeu, para a mensagem que chegou no meio não avisar depois. */
    fun encerrar(agora: Long): Silencio = if (vale(agora)) copy(ate = agora) else this
    /** A hora em que acaba, como o relógio do aparelho mostra: "15:40". */
    fun fim(fuso: ZoneId = ZoneId.systemDefault()): String = Instant.ofEpochMilli(ate).atZone(fuso).let { "%02d:%02d".format(it.hour, it.minute) }
    fun texto(fuso: ZoneId = ZoneId.systemDefault()): String = "Mensagens silenciadas até ${fim(fuso)}"
    companion object {
        const val HORA = 3_600_000L
        private const val FOLGA = 60_000L // o acerto automático do relógio, de poucos segundos, não derruba o silêncio
        fun porUmaHora(agora: Long) = Silencio(agora, agora + HORA)
    }
}

/** Quando a mensagem terminou, no relógio deste aparelho. O servidor diz a hora dela (em) e a hora dele (agoraLa): a diferença vale mesmo com os relógios desacertados. Sem uma das duas, é agora. */
fun horaDaqui(agora: Long, em: Long, agoraLa: Long): Long = if (em <= 0 || agoraLa <= 0) agora else agora - maxOf(0, agoraLa - em)
