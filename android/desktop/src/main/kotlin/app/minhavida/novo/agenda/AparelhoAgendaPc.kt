package app.minhavida.novo.agenda

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.input.pointer.PointerIcon
import java.awt.Cursor
import java.net.URLEncoder

/* O par de novo/src/main/kotlin/.../AparelhoAgenda.kt. */

/** No computador, o que falta sai ao fechar o programa (aoFecharOPrograma); sem rede, fica no disco e sai quando a Agenda abrir de novo. */
internal fun mandarTudoDepois(c: Context, naFila: Int) {}
/** Fechou a janela dentro dos segundos do Desfazer: o compromisso ainda precisa chegar ao Google. */
internal fun aoFecharOPrograma(f: () -> Unit) { Runtime.getRuntime().addShutdownHook(Thread { runCatching(f) }) }
internal fun abrirFora(c: Context, url: String): Boolean = runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }.isSuccess
internal fun abrirMapa(c: Context, lugar: String): Boolean = abrirFora(c, "https://www.google.com/maps/search/?api=1&query=" + URLEncoder.encode(lugar, "UTF-8"))
internal enum class Seta { NORMAL, MAO, PEGOU, ALTURA, LADO, TEXTO }
internal fun seta(s: Seta): PointerIcon = when (s) { Seta.NORMAL -> PointerIcon.Default; Seta.MAO -> PointerIcon.Hand; Seta.TEXTO -> PointerIcon.Text; Seta.PEGOU -> PointerIcon(Cursor(Cursor.MOVE_CURSOR)); Seta.ALTURA -> PointerIcon(Cursor(Cursor.N_RESIZE_CURSOR)); Seta.LADO -> PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR)) }
