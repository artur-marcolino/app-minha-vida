package app.minhavida.dados

import android.content.Context
import androidx.core.content.edit
import app.minhavida.pc.Sistema
import app.minhavida.pc.Windows
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** A sessão da conta, num arquivo que só o usuário do computador lê (600), como fazem os navegadores sem chaveiro. No Windows ela ainda é cifrada por ele (DPAPI). */
class Sessao(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("sessao", Context.MODE_PRIVATE)
    private fun ler(): String? = prefs.getString("t", null)?.let { if (Sistema.WINDOWS) Windows.decifrar(it) else it }
    @Volatile private var cache: String? = ler()
    var token: String?
        get() = cache
        set(v) { cache = v; prefs.edit(commit = true) { if (v == null) remove("t") else putString("t", if (Sistema.WINDOWS) Windows.cifrar(v) else v) } }
    /** Há uma conta guardada que não abre (só no Windows). */
    val ilegivel get() = cache == null && ler().also { cache = it } == null && prefs.contains("t")
    fun novoDesafio(): String {
        val v = b64(ByteArray(32).also(SecureRandom()::nextBytes)); prefs.edit(commit = true) { putString("v", v) }
        return b64(MessageDigest.getInstance("SHA-256").digest(v.encodeToByteArray()))
    }
    fun usarVerificador(): String? = prefs.getString("v", null).also { prefs.edit { remove("v") } }
    private fun b64(b: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(b)
}
