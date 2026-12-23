package app.minhavida.dados

import android.content.Context

data class Versao(val codigo: Int, val nome: String, val tamanho: Long, val sha256: String)
/** No computador quem atualiza é o instalador (.deb) do próprio notebook. */
object Atualizacao { suspend fun procurar(mv: Mv): Versao? = null; suspend fun baixarEInstalar(c: Context, mv: Mv, v: Versao, andamento: (Float) -> Unit) {} }
