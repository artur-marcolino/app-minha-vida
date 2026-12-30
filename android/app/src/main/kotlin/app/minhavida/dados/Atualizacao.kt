package app.minhavida.dados

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import app.minhavida.BuildConfig
import app.minhavida.nucleo.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest

data class Versao(val codigo: Int, val nome: String, val tamanho: Long, val sha256: String)

/** O app não vem de loja: a versão nova fica no servidor do dono, e só com a sessão dele dá para baixar. */
object Atualizacao {
    private val QUEM = if (BuildConfig.APP.isEmpty()) "" else "?para=" + BuildConfig.APP
    /** null = já está na mais nova (ou o servidor não tem app publicado). */
    suspend fun procurar(mv: Mv): Versao? = try {
        // cada app pergunta por ele mesmo. O servidor que não conhece o app novo devolve a versão do atual, sem dizer para quem é: essa não serve
        mv.http.api("GET", "/api/app/versao$QUEM").takeIf { it.txt("para") == BuildConfig.APP }?.let { Versao(it.int("codigo"), it.txt("nome"), it.longo("tamanho"), it.txt("sha256")) }?.takeIf { it.codigo > BuildConfig.VERSION_CODE }
    } catch (e: ErroServidor) { if (e.status == 404) null else throw e }

    suspend fun baixarEInstalar(c: Context, mv: Mv, v: Versao, andamento: (Float) -> Unit) {
        val f = withContext(Dispatchers.IO) {
            val pasta = File(c.cacheDir, "compartilhar").apply { mkdirs() }; val f = File(pasta, "minha-vida-${v.codigo}.apk")
            val md = MessageDigest.getInstance("SHA-256")
            try {
                mv.http.cliente.newCall(Request.Builder().url(mv.http.url("/api/app/apk$QUEM")).build()).esperar().use { r ->
                    if (!r.isSuccessful) throw ErroServidor(r.code, "apk", "O servidor não entregou o app (${r.code}).")
                    f.outputStream().use { s -> val b = ByteArray(64 * 1024); val e = r.body.byteStream(); var t = 0L; while (true) { val n = e.read(b); if (n < 0) break; s.write(b, 0, n); md.update(b, 0, n); t += n; andamento(t.toFloat() / v.tamanho.coerceAtLeast(1)) } }
                }
            } catch (e: IOException) { f.delete(); throw SemRede(e) }
            if (md.digest().joinToString("") { "%02x".format(it) } != v.sha256) { f.delete(); throw ErroServidor(0, "apk", "O arquivo veio com defeito. Tente baixar de novo.") }
            f
        }
        c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(FileProvider.getUriForFile(c, c.packageName + ".arquivos", f), "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
