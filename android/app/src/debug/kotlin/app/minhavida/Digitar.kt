package app.minhavida

import android.content.*

/** Só na versão de teste: põe um texto na área de transferência para o emulador colar (acentos), ou escolhe o reconhecedor de voz local (dados/VozAndroid.kt). Só o adb consegue chamar. */
class Digitar : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { i.getStringExtra("reconhecedor")?.let { return c.getSharedPreferences("teste", 0).edit().putString("reconhecedor", it).apply() }; c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", i.getStringExtra("texto") ?: "")) }
}
