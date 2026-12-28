package app.minhavida.novo.notas

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.content.ReceiveContentListener
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.core.content.FileProvider
import androidx.work.*
import app.minhavida.App
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/* O que muda de um sistema para o outro nas Notas. O par do computador: desktop/.../novo/notas/AparelhoNotasPc.kt. */
/**
 * A área de transferência vista pela nota. O campo do Android só aceita a dele (uma por cima da outra derruba o app ao marcar uma palavra), então a nota ouve o aviso de que algo foi copiado
 * e recebe o que é colado por contentReceiver, que também traz as imagens do teclado.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable internal fun pranchetaDaNota(e: Escrita, aoColarImagem: ((ByteArray) -> Unit)?): Pair<Clipboard, Modifier> {
    val de = LocalClipboard.current; val ctx = LocalContext.current; val f = rememberUpdatedState(aoColarImagem); val escopo = rememberCoroutineScope(); val janela = LocalWindowInfo.current
    DisposableEffect(e) { val m = ctx.getSystemService(ClipboardManager::class.java)
        // só olha o que saiu desta nota agora: ler o que veio de outro app faz o Android avisar que o app espiou
        val ouve = ClipboardManager.OnPrimaryClipChangedListener { if (janela.isWindowFocused && (!e.sel.collapsed || e.marcado != null || e.recorte != null) && m.primaryClipDescription?.hasMimeType("text/*") == true) { val t = m.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
            if (t != null && t != e.copiado?.first && e.mdDoCopiado(t) != null) { val limpo = e.copiou(t); if (limpo != t) m.setPrimaryClip(ClipData.newPlainText("nota", limpo)) } } }
        m.addPrimaryClipChangedListener(ouve); onDispose { m.removePrimaryClipChangedListener(ouve) } }
    val recebe = remember(e) { ReceiveContentListener { x -> val item = x.clipEntry.clipData.takeIf { it.itemCount > 0 }?.getItemAt(0); val u = item?.uri; val g = f.value
        if (u != null && g != null && x.clipEntry.clipData.description.hasMimeType("image/*")) { escopo.launch { val b = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(u)?.use { it.readBytes() } }.getOrNull() }; if (b != null) g(b) }; null } else { e.lido = item?.text?.toString(); x } } }
    return de to Modifier.contentReceiver(recebe)
}

private fun mandar(c: Context, i: Intent, nome: String) = runCatching { c.startActivity(Intent.createChooser(i, nome).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
internal fun compartilharTexto(c: Context, titulo: String, texto: String): Boolean = mandar(c, Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, titulo).putExtra(Intent.EXTRA_TEXT, texto), titulo)
/** O arquivo fica na pasta temporária; o outro app recebe licença para ler só ele. */
internal fun compartilharArquivo(c: Context, nome: String, texto: String): Boolean = runCatching { val p = File(c.cacheDir, "compartilhar").apply { mkdirs(); listFiles()?.forEach { it.delete() } }; val f = File(p, nome).apply { writeText(texto) }; val u = FileProvider.getUriForFile(c, c.packageName + ".arquivos", f)
    mandar(c, Intent(Intent.ACTION_SEND).setType("text/markdown").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = ClipData.newRawUri("", u) }, nome) }.getOrDefault(false)
/** Onde a câmera põe a foto, só para o app ler e apagar. */
internal fun lugarDaFoto(c: Context): Uri? = FileProvider.getUriForFile(c, c.packageName + ".arquivos", File(File(c.cacheDir, "compartilhar").apply { mkdirs() }, "foto-${System.currentTimeMillis()}.jpg"))
internal fun largaFoto(c: Context, u: Uri) { runCatching { c.contentResolver.delete(u, null, null) } }
/** A foto que não subiu sobe quando a rede voltar, mesmo com o app fechado. */
internal fun fotosSobemDepois(c: Context) { WorkManager.getInstance(c).enqueueUniqueWork("fotos-das-notas", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<EnviarFotos>().setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED)).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, java.time.Duration.ofSeconds(30)).build()) }
class EnviarFotos(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) { override suspend fun doWork(): Result = if (NotasViva.de((applicationContext as App).mv, applicationContext).mandarImagens()) Result.success() else Result.retry() }
/** Põe a imagem na galeria. */
internal fun guardarNasFotos(c: Context, b: ByteArray): Boolean = runCatching { val r = c.contentResolver; val u = r.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply { put(MediaStore.Images.Media.DISPLAY_NAME, "Nota ${System.currentTimeMillis()}.jpg"); put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg"); put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Minha Vida") })!!; r.openOutputStream(u)!!.use { it.write(b) } }.isSuccess
internal const val ONDE_GUARDA = "Guardar no celular"; internal const val GUARDOU = "Guardada nas fotos"
/** Só o computador tem casca que pega teclas antes da nota. */
@androidx.compose.runtime.Composable internal fun TeclasAntesDaCasca(ligado: Boolean, negrito: () -> Unit, link: () -> Boolean) {}
