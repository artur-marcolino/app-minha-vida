package app.minhavida.novo

import android.content.Context
import app.minhavida.dados.Mv
import app.minhavida.nucleo.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.JsonObject
import java.io.File

/**
 * Dados inventados para as fotos, como se já tivessem vindo do servidor. json: {"events":[...],"notes":[...]}, um campo por módulo. Só para teste: nunca dado de verdade dele.
 * Nos testes o relógio fica parado em 23/12/2026, 10h (android/fotos/relogio.c): ponha as datas em volta desse dia.
 */
@Suppress("UNCHECKED_CAST") fun semear(c: Context, mv: Mv, json: String) {
    val pasta = File(c.filesDir, "docs").apply { mkdirs() }
    for ((mod, l) in lerJson(json).obj()!!) File(pasta, "$mod.json").writeText(objeto("rev" to 1, "base" to JsonObject(mapOf("items" to l, "at" to json(1)))).toString())
    fun <T> por(campo: String, v: T) { (mv.javaClass.getDeclaredField(campo).apply { isAccessible = true }.get(mv) as MutableStateFlow<T>).value = v }
    por("_eu", lerJson("""{"name":"Artur Teste","email":"teste@local","calendar":true}""").obj()); mv.sincronia.carregar()
}
