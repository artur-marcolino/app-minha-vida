package android.util

import app.minhavida.nucleo.trocarArquivo
import java.io.*

object Log {
    fun w(t: String, m: String, e: Throwable? = null): Int { System.err.println("W/$t: $m" + (e?.let { " ($it)" } ?: "")); return 0 }
    fun e(t: String, m: String, e: Throwable? = null): Int { System.err.println("E/$t: $m" + (e?.let { " ($it)" } ?: "")); return 0 }
}
/** Grava ao lado e troca de uma vez: queda de luz não deixa arquivo pela metade. */
class AtomicFile(val baseFile: File) {
    private val novo = File(baseFile.path + ".novo")
    fun readFully(): ByteArray = baseFile.readBytes()
    fun startWrite() = FileOutputStream(novo)
    fun finishWrite(s: FileOutputStream) { s.flush(); s.fd.sync(); s.close(); trocarArquivo(novo, baseFile) }
    fun failWrite(s: FileOutputStream) { runCatching { s.close() }; novo.delete() }
}
