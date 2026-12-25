package app.minhavida

import android.content.*
import java.io.File

/** Só na versão de teste compilada com -Pmv.medir: grava as linhas executadas desde a última vez, e zera a conta. Só o adb consegue chamar. */
class Medir : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val rt = runCatching { Class.forName("org.jacoco.agent.rt.RT") }.getOrNull() ?: return
        val agente = rt.getMethod("getAgent").invoke(null)!!
        val dados = Class.forName("org.jacoco.agent.rt.IAgent").getMethod("getExecutionData", Boolean::class.javaPrimitiveType).invoke(agente, true) as ByteArray
        File(c.filesDir, "medida.tmp").apply { writeBytes(dados); renameTo(File(c.filesDir, "medida.exec")) }
    }
}
