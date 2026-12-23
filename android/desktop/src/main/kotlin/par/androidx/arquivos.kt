package androidx.activity.result.contract

import android.net.Uri
import app.minhavida.nucleo.nomeGravavel
import app.minhavida.pc.Sistema
import java.awt.EventQueue
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

abstract class ActivityResultContract<I, O> { abstract fun pedir(i: I, f: (O) -> Unit) }

/** As caixas de arquivo do sistema: as do GNOME (zenity), porque as do Java no Linux são antigas, sem favoritos nem pré-visualização; no Windows, o Java já abre as do próprio Windows. */
internal object Caixa {
    fun abrir(varios: Boolean, tipos: List<String>, f: (List<Uri>) -> Unit) = if (Sistema.WINDOWS) janela(false, varios, aceitos(tipos).joinToString(";"), f) else zenity(listOf("--file-selection", "--title=Escolher arquivo", "--separator=\n") + (if (varios) listOf("--multiple") else emptyList()) + filtro(tipos), f)
    fun salvar(nome: String, f: (Uri?) -> Unit) = if (Sistema.WINDOWS) janela(true, false, nomeGravavel(nome)) { l -> f(l.firstOrNull()) } else zenity(listOf("--file-selection", "--save", "--title=Salvar", "--filename=$nome")) { l -> f(l.firstOrNull()) }
    private fun janela(salvar: Boolean, varios: Boolean, nome: String, f: (List<Uri>) -> Unit) = Thread {
        // no Windows, o nome inicial "*.csv;*.txt" é o filtro da lista
        val d = FileDialog(Frame.getFrames().firstOrNull { it.isActive }, if (salvar) "Salvar" else "Escolher arquivo", if (salvar) FileDialog.SAVE else FileDialog.LOAD).apply { isMultipleMode = varios; if (nome.isNotEmpty()) file = nome }
        val l = runCatching { d.isVisible = true; d.files.map { Uri.fromFile(it) } }.getOrDefault(emptyList()); d.dispose()
        EventQueue.invokeLater { f(l) }
    }.start()
    private fun filtro(t: List<String>): List<String> {
        val e = aceitos(t)
        return if (e.isEmpty()) emptyList() else listOf("--file-filter=Arquivos aceitos | " + e.flatMap { listOf(it, it.uppercase()) }.joinToString(" "), "--file-filter=Todos | *")
    }
    private fun aceitos(t: List<String>): List<String> =
        t.flatMap { when { it == "*/*" -> return emptyList(); it.startsWith("image") -> listOf("*.jpg", "*.jpeg", "*.png", "*.webp", "*.gif"); it.startsWith("video") -> listOf("*.mp4", "*.webm", "*.mkv"); it == "application/json" -> listOf("*.json"); it.startsWith("text") -> listOf("*.txt", "*.csv", "*.tsv", "*.ofx", "*.json"); else -> emptyList() } }.distinct()
    private fun zenity(a: List<String>, f: (List<Uri>) -> Unit) = Thread {
        val l = runCatching { ProcessBuilder(listOf("zenity") + a).redirectError(ProcessBuilder.Redirect.DISCARD).start().inputStream.bufferedReader().readLines() }.getOrDefault(emptyList()).filter { it.startsWith("/") }.map { Uri.fromFile(File(it)) }
        EventQueue.invokeLater { f(l) }
    }.start()
}
object ActivityResultContracts {
    class OpenDocument : ActivityResultContract<Array<String>, Uri?>() { override fun pedir(i: Array<String>, f: (Uri?) -> Unit) = Caixa.abrir(false, i.toList()) { f(it.firstOrNull()) } }
    class OpenMultipleDocuments : ActivityResultContract<Array<String>, List<Uri>>() { override fun pedir(i: Array<String>, f: (List<Uri>) -> Unit) = Caixa.abrir(true, i.toList(), f) }
    class GetMultipleContents : ActivityResultContract<String, List<Uri>>() { override fun pedir(i: String, f: (List<Uri>) -> Unit) = Caixa.abrir(true, listOf(i), f) }
    class CreateDocument(private val tipo: String) : ActivityResultContract<String, Uri?>() { override fun pedir(i: String, f: (Uri?) -> Unit) = Caixa.salvar(i, f) }
    class PickMultipleVisualMedia(n: Int = 10) : ActivityResultContract<androidx.activity.result.PickVisualMediaRequest, List<Uri>>() { override fun pedir(i: androidx.activity.result.PickVisualMediaRequest, f: (List<Uri>) -> Unit) = Caixa.abrir(true, listOf("image/*", "video/*"), f) }
    object PickVisualMedia { object ImageOnly; object ImageAndVideo }
    class TakePicture : ActivityResultContract<Uri, Boolean>() { override fun pedir(i: Uri, f: (Boolean) -> Unit) = throw android.content.ActivityNotFoundException() }
    class RequestPermission : ActivityResultContract<String, Boolean>() { override fun pedir(i: String, f: (Boolean) -> Unit) = f(true) }
}
