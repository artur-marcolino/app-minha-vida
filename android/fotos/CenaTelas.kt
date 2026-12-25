package app.minhavida

import android.content.Context
import androidx.compose.runtime.*
import app.minhavida.dados.Mv
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.Kobo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.JsonObject
import java.io.File

/**
 * Uma foto por área do app, com os dados de exemplo.json (os do servidor de teste em 23/12/2026, mais um título comprido e alguns cards). O mesmo arquivo serve ao Android e ao computador.
 * As telas olham o relógio: estes testes rodam com o relógio parado naquele dia (relogio.c).
 */
object CenaTelas {
    val TODAS = listOf(Rota(Area.HOJE), Rota(Area.AGENDA), Rota(Area.AGENDA, "dia:2026-12-24"), Rota(Area.TAREFAS), Rota(Area.MAIS), Rota(Area.FINANCAS), Rota(Area.HABITOS), Rota(Area.HABITOS, "novo"), Rota(Area.NOTAS), Rota(Area.ESTUDOS), Rota(Area.ZZZ), Rota(Area.PLANOS), Rota(Area.AJUSTES))
    fun nome(r: Rota) = r.area.name.lowercase() + r.arg.takeIf { it.isNotEmpty() }?.let { "-" + it.substringBefore(':') }.orEmpty()

    @Suppress("UNCHECKED_CAST") fun <T> por(mv: Mv, campo: String, v: T) { (mv.javaClass.getDeclaredField(campo).apply { isAccessible = true }.get(mv) as MutableStateFlow<T>).value = v }
    /** Os dados como se já tivessem vindo do servidor: nada por enviar. */
    fun guardar(c: Context, mv: Mv) {
        check(java.time.LocalDate.now().toString() == "2026-12-23") { "o relógio dos testes não está parado em 23/12/2026 (fotos/relogio.c)" }
        val pasta = File(c.filesDir, "docs").apply { mkdirs() }
        for ((mod, l) in lerJson(File("../fotos/exemplo.json").readText()).obj()!!) File(pasta, "$mod.json").writeText(objeto("rev" to 1, "base" to JsonObject(mapOf("items" to l, "at" to json(1)))).toString())
        por(mv, "_eu", lerJson("""{"name":"Artur Teste","email":"teste@local","calendar":true}""").obj())
        Cena.guardar(c); mv.sincronia.carregar()
        check(mv.sincronia.docs.value["tasks"] != null) { "os dados de exemplo não entraram" }
    }
    @Composable fun Celular(r: Rota) = Kobo { Casca(remember { Navegador(listOf(Rota(Area.HOJE), r).distinct()) }) }
    @Composable fun Computador(r: Rota) = Kobo { val nav = remember { Navegador(listOf(Rota(Area.HOJE), r).distinct()) }; CompositionLocalProvider(LocalNav provides nav) { Conteudo(nav) } }
}
