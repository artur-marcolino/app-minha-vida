// Imita o pouco do Android que as telas usam. Não é o Android: só o necessário, com o comportamento equivalente no computador.
package android.content

import android.net.Uri
import app.minhavida.nucleo.nomeGravavel
import app.minhavida.nucleo.trocarArquivo
import app.minhavida.pc.Sistema
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.*
import java.nio.file.Files
import java.util.Properties
import java.util.concurrent.Executors

class ActivityNotFoundException(m: String = "") : RuntimeException(m)

open class Context(val filesDir: File, val cacheDir: File) {
    open val applicationContext: Context get() = this
    val packageName = "app.minhavida"
    val assets = Bens
    val contentResolver = ContentResolver()
    private val prefs = HashMap<String, SharedPreferences>()
    fun getSharedPreferences(n: String, modo: Int): SharedPreferences = synchronized(prefs) { prefs.getOrPut(n) { SharedPreferences(File(filesDir, "$n.properties")) } }
    @Suppress("UNCHECKED_CAST") fun <T> getSystemService(c: Class<T>): T = when (c) { ClipboardManager::class.java -> ClipboardManager() as T; else -> error("sem ${c.name} no computador") }
    fun startActivity(i: Intent) {
        val a = i.alvo ?: i
        when (a.action) {
            Intent.ACTION_VIEW -> abrirFora(a.data ?: return)
            Intent.ACTION_SEND -> { (a.extras[Intent.EXTRA_STREAM] as? Uri)?.let { abrirPasta(it) } ?: (a.extras[Intent.EXTRA_TEXT] as? String)?.let { ClipboardManager().setPrimaryClip(ClipData.newPlainText("", it)); avisoCopiado?.invoke() } }
            else -> a.destino?.let { aoIr?.invoke(it) }
        }
    }
    companion object {
        const val MODE_PRIVATE = 0
        /** A janela liga estes dois. */
        var aoIr: ((String) -> Unit)? = null
        var avisoCopiado: (() -> Unit)? = null
        /** Só nas provas: anota o que abriria fora do programa, em vez de abrir. */
        internal var aoAbrirFora: ((String) -> Unit)? = null
        fun abrirFora(u: Uri) {
            val s = u.toString()
            if (!Regex("^(https?|mailto|file):.*").matches(s)) throw ActivityNotFoundException(s)
            aoAbrirFora?.let { return it(s) }
            if (Sistema.WINDOWS) return abrirNoWindows(u, s)
            // xdg-open primeiro: o Desktop do Java não funciona em todo ambiente Linux
            if (runCatching { ProcessBuilder("xdg-open", s).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start() }.isSuccess) return
            runCatching { Desktop.getDesktop().browse(java.net.URI(s)) }.onFailure { throw ActivityNotFoundException(s) }
        }
        private fun abrirNoWindows(u: Uri, s: String) = runCatching {
            val d = Desktop.getDesktop(); val f = u.arquivo
            when { f != null -> d.open(if (Sistema.executa(f)) f.parentFile else f); s.startsWith("mailto:") -> d.mail(java.net.URI(s)); s.startsWith("file:") -> error(s); else -> d.browse(java.net.URI(s)) }
        }.getOrElse { throw ActivityNotFoundException(s) }
        private fun abrirPasta(u: Uri) { val f = u.arquivo ?: return; abrirFora(Uri.fromFile(f.parentFile)) }
    }
}
/** Os arquivos de assets do app vão dentro do programa. */
object Bens { fun open(n: String): InputStream = Bens::class.java.classLoader.getResourceAsStream(n) ?: throw FileNotFoundException(n) }

class Intent(val action: String? = null, var data: Uri? = null) {
    constructor(c: Context, k: Class<*>) : this("abrir:" + k.name)
    val extras = HashMap<String, Any?>(); var type: String? = null; var clipData: ClipData? = null; internal var alvo: Intent? = null
    val destino get() = extras["destino"] as? String
    fun setType(t: String) = apply { type = t }
    fun setDataAndType(u: Uri, t: String) = apply { data = u; type = t }
    fun putExtra(k: String, v: Any?) = apply { extras[k] = v }
    fun addFlags(f: Int) = apply { }
    companion object {
        const val ACTION_VIEW = "ver"; const val ACTION_SEND = "mandar"; const val EXTRA_TEXT = "texto"; const val EXTRA_SUBJECT = "assunto"; const val EXTRA_STREAM = "arquivo"
        const val FLAG_ACTIVITY_NEW_TASK = 1; const val FLAG_GRANT_READ_URI_PERMISSION = 2; const val FLAG_ACTIVITY_SINGLE_TOP = 4
        fun createChooser(i: Intent, t: CharSequence?) = Intent("escolher").apply { alvo = i }
    }
}
class ClipData(val texto: String) { companion object { fun newPlainText(l: CharSequence, t: CharSequence) = ClipData(t.toString()); fun newRawUri(l: CharSequence, u: Uri) = ClipData(u.toString()) } }
class ClipboardManager { fun setPrimaryClip(c: ClipData) { runCatching { Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(c.texto), null) } } }

/** Preferências num arquivo só do usuário, gravado por inteiro e trocado de uma vez. */
class SharedPreferences(private val arq: File) {
    private val m = LinkedHashMap<String, String>()
    init { if (arq.exists()) Properties().apply { arq.reader().use(::load) }.forEach { (k, v) -> m[k as String] = v as String } }
    fun getString(k: String, d: String?): String? = synchronized(m) { m[k] } ?: d
    fun getBoolean(k: String, d: Boolean) = getString(k, null)?.toBooleanStrictOrNull() ?: d
    fun getInt(k: String, d: Int) = getString(k, null)?.toIntOrNull() ?: d
    fun getLong(k: String, d: Long) = getString(k, null)?.toLongOrNull() ?: d
    fun getFloat(k: String, d: Float) = getString(k, null)?.toFloatOrNull() ?: d
    /** Um conjunto de textos mora numa linha só, com um separador que nenhum texto usa. */
    fun getStringSet(k: String, d: Set<String>?): Set<String>? = getString(k, null)?.let { t -> if (t.isEmpty()) emptySet() else t.split('\u001F').toSet() } ?: d
    fun contains(k: String) = synchronized(m) { k in m }
    val all: Map<String, String> get() = synchronized(m) { m.toMap() }
    fun edit() = Editor()
    inner class Editor {
        private val f = ArrayList<(MutableMap<String, String>) -> Unit>()
        private fun p(k: String, v: String?) = apply { f += { if (v == null) it.remove(k) else it[k] = v } }
        fun putStringSet(k: String, v: Set<String>?) = p(k, v?.joinToString("\u001F"))
        fun putString(k: String, v: String?) = p(k, v); fun putBoolean(k: String, v: Boolean) = p(k, "$v"); fun putInt(k: String, v: Int) = p(k, "$v"); fun putLong(k: String, v: Long) = p(k, "$v"); fun putFloat(k: String, v: Float) = p(k, "$v")
        fun remove(k: String) = p(k, null); fun clear() = apply { f += { it.clear() } }
        fun apply() { synchronized(m) { f.forEach { it(m) } }; fila.execute(::gravar) }
        fun commit(): Boolean { synchronized(m) { f.forEach { it(m) } }; fila.submit(::gravar).get(); return true }
    }
    private fun gravar() {
        val p = Properties(); synchronized(m) { m.forEach { (k, v) -> p.setProperty(k, v) } }
        val t = File(arq.path + ".novo"); t.outputStream().use { o -> p.store(o.writer(), null); o.fd.sync() }; Privado.arquivo(t)
        trocarArquivo(t, arq)
    }
    companion object { private val fila = Executors.newSingleThreadExecutor { Thread(it, "preferencias") }; fun descarregar() { runCatching { fila.submit {}.get(3, java.util.concurrent.TimeUnit.SECONDS) } } }
}
object Privado {
    fun arquivo(f: File) { runCatching { Files.setPosixFilePermissions(f.toPath(), java.nio.file.attribute.PosixFilePermissions.fromString("rw-------")) } }
    fun pasta(f: File) = f.apply { mkdirs(); runCatching { Files.setPosixFilePermissions(toPath(), java.nio.file.attribute.PosixFilePermissions.fromString("rwx------")) } }
}

class ContentValues { internal val m = HashMap<String, Any?>(); fun put(k: String, v: String?) { m[k] = v }; fun put(k: String, v: Int) { m[k] = v } }

/** Aqui todo endereço é um arquivo. */
class ContentResolver {
    private fun f(u: Uri) = u.arquivo ?: throw FileNotFoundException(u.toString())
    fun openInputStream(u: Uri): InputStream? = f(u).inputStream()
    fun openOutputStream(u: Uri, modo: String = "w"): OutputStream? = f(u).outputStream()
    fun openFileDescriptor(u: Uri, modo: String): Closeable? = f(u).inputStream()
    fun getType(u: Uri): String? = u.arquivo?.let(Sistema::tipoDe)
    fun delete(u: Uri, a: String?, b: Array<String>?): Int = if (u.arquivo?.delete() == true) 1 else 0
    fun update(u: Uri, v: ContentValues, a: String?, b: Array<String>?): Int = 1
    /** Novo arquivo em Downloads/Minha Vida, sem escrever por cima de outro. */
    fun insert(base: Uri, v: ContentValues): Uri? {
        val p = File(Sistema.baixados(), "Minha Vida").apply { mkdirs() }; val n = nomeGravavel(v.m["nome"] as? String ?: "arquivo")
        var a = File(p, n); var i = 2
        while (a.exists()) a = File(p, n.substringBeforeLast('.') + " (${i++})" + (if ('.' in n) "." + n.substringAfterLast('.') else ""))
        return Uri.fromFile(a)
    }
    fun query(u: Uri, c: Array<String>?, a: String?, b: Array<String>?, d: String?): Linha? = u.arquivo?.let { Linha(it, c.orEmpty()) }
    class Linha(private val f: File, private val c: Array<out String>) : Closeable {
        fun moveToFirst() = f.exists(); fun isNull(i: Int) = false
        fun getString(i: Int): String? = if (c[i] == "nome") f.name else f.length().toString()
        fun getLong(i: Int) = f.length()
        override fun close() {}
    }
}
