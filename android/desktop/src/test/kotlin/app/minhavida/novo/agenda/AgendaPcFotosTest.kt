package app.minhavida.novo.agenda

import app.minhavida.novo.AgendaExemplo
import kotlin.test.*

/** A Agenda no computador, com o dia do protótipo. */
class AgendaPcFotosTest {
    @AfterTest fun solta() { HORA_DE_FOTO = null }
    private fun ag(nome: String, vararg p: Pair<String, Any?>, larg: Int = 1920, alt: Int = 1080, escuro: Boolean = false, estado: String = "cheio", antes: MesaDeFoto.() -> Unit = {}) =
        mesaDeFoto("agenda/inicio", "d" to AgendaExemplo.HOJE, *p, dados = AgendaExemplo.dados, escuro = escuro, larg = larg, alt = alt, antes = { java.io.File(it.filesDir, "agenda").deleteRecursively(); AgendaExemplo.antes(it, estado) }, depois = { AgendaExemplo.depois(it, it.mv, estado) }) { antes(); foto("agenda-$nome") }

    @Test fun semana() = ag("pc-semana")
    @Test fun semanaEscuro() = ag("pc-semana-escuro", escuro = true)
    @Test fun estreita() = ag("pc-1100", larg = 1100, alt = 760)
    @Test fun larga() = ag("pc-3440", larg = 3440, alt = 1440)
    @Test fun dia() = ag("pc-dia", "vista" to "dia")
    @Test fun mes() = ag("pc-mes", "vista" to "mes")
    @Test fun mesEscuro() = ag("pc-mes-escuro", "vista" to "mes", escuro = true)
    @Test fun aberto() = ag("pc-aberto", "abre" to "dentista")
    @Test fun caixa() = ag("pc-caixa", "texto" to "dentista quinta às 15h")
}
