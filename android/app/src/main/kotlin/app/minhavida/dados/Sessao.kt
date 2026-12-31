package app.minhavida.dados

import android.content.Context
import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import androidx.core.content.edit
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** A sessão da conta, cifrada com uma chave que não sai do aparelho (Android Keystore). */
class Sessao(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("sessao", Context.MODE_PRIVATE)
    private var tentei = 0L
    @Volatile private var cache: String? = ler()

    /** null = não há conta, ou ela está guardada e o cofre do Android não a abriu desta vez (ilegivel). O cofre falha e volta: enquanto falhar, cada uso tenta outra vez, no máximo uma por segundo. */
    var token: String?
        get() = cache ?: deNovo()
        @Synchronized set(v) { cache = v; prefs.edit { if (v == null) remove("t") else putString("t", cifrar(v)) } }
    /** Há uma conta guardada e não consegui lê-la. Não é o mesmo que estar fora da conta: o que ele mudou ainda tem dono. */
    val ilegivel get() = token == null && prefs.contains("t")
    @Synchronized private fun deNovo(): String? = cache ?: if (!prefs.contains("t") || SystemClock.elapsedRealtime() - tentei < 1000) null else ler()?.also { cache = it }

    private fun guardada(): SecretKey? = if (forca("chave")) { android.util.Log.e("WM-MVD", "FORCADO: a chave nao abre"); throw java.security.KeyStoreException("forcado") } else KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.getKey(NOME, null) as? SecretKey
    private fun chave(): SecretKey {
        guardada()?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(NOME, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    private fun cifrar(s: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, chave()) }
        return b64(c.iv) + "." + b64(c.doFinal(s.encodeToByteArray()))
    }
    /** Só lê: criar uma chave aqui, com o cofre dizendo que não a tem, poria outra no lugar da que cifrou a conta. */
    private fun ler(): String? = prefs.getString("t", null)?.let { g ->
        tentei = SystemClock.elapsedRealtime()
        runCatching {
            val (iv, ct) = g.split(".").map { Base64.decode(it, B64) }
            Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, checkNotNull(guardada()) { "sem a chave" }, GCMParameterSpec(128, iv)) }.doFinal(ct).decodeToString()
        }.onFailure { Log.w("Sessao", "a conta guardada não abriu", it) }.getOrNull() // chave perdida de vez (restauração do aparelho): ele entra de novo
    }

    /** Cria o par do login (PKCE). O verificador fica guardado porque o app pode ser fechado enquanto o navegador está aberto. */
    fun novoDesafio(): String {
        val v = b64(ByteArray(32).also(SecureRandom()::nextBytes))
        prefs.edit(commit = true) { putString("v", v) }
        return b64(MessageDigest.getInstance("SHA-256").digest(v.encodeToByteArray()))
    }
    fun usarVerificador(): String? = prefs.getString("v", null).also { prefs.edit { remove("v") } }

    private fun b64(b: ByteArray) = Base64.encodeToString(b, B64)
    private companion object { const val NOME = "sessao"; const val B64 = Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP }
}
