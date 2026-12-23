package app.minhavida

import android.content.*

/** Só na versão de teste: põe um texto na área de transferência para o emulador colar (acentos). Só o adb consegue chamar. */
class Digitar : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", i.getStringExtra("texto") ?: "")) }
}
