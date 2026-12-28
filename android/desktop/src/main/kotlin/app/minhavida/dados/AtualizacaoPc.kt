package app.minhavida.dados

import android.content.Context
import app.minhavida.BuildConfig
import app.minhavida.nucleo.*
import app.minhavida.pc.Sistema
import app.minhavida.pc.Windows
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest

data class Versao(val codigo: Int, val nome: String, val tamanho: Long, val sha256: String)

/** No Linux quem atualiza é ferramentas/instalar-pc.sh. No Windows, o instalador novo fica no servidor do dono, como o APK do celular, e só com a sessão dele dá para baixar. */
object Atualizacao {
    /** O app novo, ao lado do de sempre, não se atualiza sozinho: o instalador publicado é o do outro. null = já está na mais nova, ou o servidor não tem instalador publicado. Servidor antigo ignora o "para" e devolve a versão do celular: a resposta precisa dizer que é do Windows. */
    suspend fun procurar(mv: Mv): Versao? = if (!Sistema.WINDOWS || BuildConfig.AO_LADO || !mv.logado.value) null else try {
        mv.http.api("GET", "/api/app/versao?para=windows").takeIf { it.txt("para") == "windows" }?.let { Versao(it.int("codigo"), it.txt("nome"), it.longo("tamanho"), it.txt("sha256")) }?.takeIf { it.codigo > BuildConfig.VERSION_CODE }
    } catch (e: ErroServidor) { if (e.status == 404) null else throw e }

    suspend fun baixarEInstalar(c: Context, mv: Mv, v: Versao, andamento: (Float) -> Unit) {
        val programa = System.getProperty("jpackage.app-path") ?: throw ErroServidor(0, "instalador", "Esta cópia não foi instalada: baixe o instalador.")
        withContext(Dispatchers.IO) {
            val f = File(File(c.cacheDir, "atualizacao").apply { deleteRecursively(); mkdirs() }, "minha-vida-${v.codigo}.msi"); val md = MessageDigest.getInstance("SHA-256")
            try {
                mv.http.cliente.newCall(Request.Builder().url(mv.http.url("/api/app/instalador")).build()).esperar().use { r ->
                    if (!r.isSuccessful) throw ErroServidor(r.code, "instalador", "O servidor não entregou o programa (${r.code}).")
                    f.outputStream().use { s -> val b = ByteArray(64 * 1024); val e = r.body.byteStream(); var t = 0L; while (true) { val n = e.read(b); if (n < 0) break; s.write(b, 0, n); md.update(b, 0, n); t += n; andamento(t.toFloat() / v.tamanho.coerceAtLeast(1)) } }
                }
            } catch (e: IOException) { f.delete(); throw SemRede(e) }
            if (md.digest().joinToString("") { "%02x".format(it) } != v.sha256) { f.delete(); throw ErroServidor(0, "instalador", "O arquivo veio com defeito. Tente baixar de novo.") }
            // o lançador do Windows é outro processo, pai deste: os dois precisam sair antes de trocar os arquivos
            val eu = ProcessHandle.current(); val pai = eu.parent().orElse(null)?.takeIf { it.info().command().orElse("") == programa }
            Windows.powershell("atualizar", mapOf("MV_ESPERAR" to listOfNotNull(eu.pid(), pai?.pid()).joinToString(","), "MV_MSI" to f.absolutePath, "MV_ABRIR" to programa))
                .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        }
        fecharPrograma?.invoke()
    }
}
