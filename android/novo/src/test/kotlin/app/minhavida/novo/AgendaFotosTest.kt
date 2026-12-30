package app.minhavida.novo

import app.minhavida.App
import app.minhavida.novo.agenda.*
import app.minhavida.novo.base.Vibra
import org.junit.*
import org.robolectric.RuntimeEnvironment

/** A Agenda no celular, com o dia do protótipo. */
class AgendaFotosTest(escuro: Boolean) : FotoDoNovo(escuro) {
    private val app get() = RuntimeEnvironment.getApplication() as App
    @After fun solta() { HORA_DE_FOTO = null }
    private fun ag(nome: String, vararg p: Pair<String, Any?>, estado: String = "cheio", dados: String = AgendaExemplo.dados, letra: Float = 1f, quadros: Int = 70, antes: () -> Unit = {}) { val d = if (estado == "vazio") """{"events":[],"lembretes":[],"bills":[],"fixos":[],"ajustes":[]}""" else dados
        AgendaExemplo.antes(app, estado); hoje(); foto("agenda-$nome", "agenda/inicio", *p, dados = d, letra = letra, quadros = quadros) { hoje(); AgendaExemplo.depois(app, app.mv, estado); anda(40); antes() } }
    private fun hoje() = AgendaExemplo.depois(app, app.mv)
    private val mesa get() = AgendaViva.de(app.mv, app)

    @Test fun dia() = ag("dia")
    @Test fun mes() = ag("mes", "mes" to 1)
    @Test fun cheio() = ag("dia-cheio", "d" to "2027-01-19")
    @Test fun varios() = ag("dia-varios", "d" to "2027-01-23")
    @Test fun compromisso() = ag("compromisso") { c.abrirEvento(mesa, "dentista", AgendaExemplo.HOJE, null) }
    @Test fun novo() = ag("novo", "novo" to 1)
    @Test fun regua() = ag("regua", "horas" to 1)
    @Test fun caixa() = ag("caixa", "texto" to "dentista quinta às 15h")
    @Test fun agendas() = ag("agendas") { c.abrirAgendas() }
    @Test fun duas() = ag("duas-semanas") { c.abrirDuasSemanas { } }
    @Test fun data() = ag("ir-data") { c.irParaData(AgendaExemplo.HOJE) { } }
    @Test fun vazio() = ag("vazio", estado = "vazio")
    @Test fun carregando() = ag("carregando", estado = "carregando")
    @Test fun falhou() = ag("falhou", estado = "falhou")
    @Test fun expirou() = ag("expirou", estado = "expirou")
    @Test fun nunca() = ag("nunca", estado = "nunca")
    @Test @org.robolectric.annotation.Config(qualifiers = "w360dp-h740dp-320dpi") fun estreito() = ag("dia-360", letra = 1.3f)
    @Test @org.robolectric.annotation.Config(qualifiers = "w411dp-h891dp-320dpi") fun largo() = ag("dia-411")
}
