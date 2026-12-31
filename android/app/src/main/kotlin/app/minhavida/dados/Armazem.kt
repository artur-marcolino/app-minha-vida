package app.minhavida.dados

import android.util.AtomicFile
import android.util.Log
import app.minhavida.nucleo.Armazem
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Um arquivo por módulo, na área privada do app. A gravação sai na hora numa fila própria (a tela não espera o disco)
 * e a leitura enxerga o que ainda está na fila. descarregar() segura até tudo estar no disco (app indo para o fundo).
 */
class ArmazemArquivos(private val pasta: File) : Armazem {
    private val fila = Executors.newSingleThreadExecutor()
    private val aGravar = LinkedHashMap<String, String>()
    init { pasta.mkdirs() }

    override fun ler(mod: String): String? = if (mod == "notes" && forca("arquivo")) { android.util.Log.e("WM-MVD", "FORCADO: o arquivo nao abre"); throw java.io.IOException("forcado") } else synchronized(aGravar) { aGravar[mod] } ?: AtomicFile(File(pasta, "$mod.json")).let { if (it.baseFile.exists()) it.readFully().decodeToString() else null }
    override fun gravar(mod: String, texto: String) {
        synchronized(aGravar) { aGravar[mod] = texto }
        fila.execute {
            val t = synchronized(aGravar) { aGravar[mod] } ?: return@execute // já foi numa gravação mais nova
            val f = AtomicFile(File(pasta, "$mod.json"))
            val s = f.startWrite()
            try {
                s.write(t.encodeToByteArray()); f.finishWrite(s)
                synchronized(aGravar) { if (aGravar[mod] === t) aGravar.remove(mod) }
            } catch (e: Exception) { f.failWrite(s); Log.e("Armazem", "não gravou $mod", e) }
        }
    }
    fun descarregar() { runCatching { fila.submit {}.get(3, TimeUnit.SECONDS) } }
    override fun limpar() { synchronized(aGravar) { aGravar.clear() }; fila.submit { pasta.listFiles()?.forEach { it.delete() } }.get() }
}
