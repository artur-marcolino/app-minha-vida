package app.minhavida.novo.financas

import app.minhavida.App
import app.minhavida.dados.Mv
import app.minhavida.novo.FotoDoNovo
import app.minhavida.nucleo.*
import kotlinx.coroutines.Dispatchers
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** Finanças no celular, claro e escuro. Dados inventados (CenaDeFinancas). */
class FinancasFotosTest(escuro: Boolean) : FotoDoNovo(escuro) {
    private val cena = CenaDeFinancas(); private val mv: Mv get() = (RuntimeEnvironment.getApplication() as App).mv; private val f get() = Financas.de(mv)
    private fun fin(nome: String, dados: String = cena.json(), tela: String = "financas/inicio", vararg p: Pair<String, Any?>, banco: kotlinx.serialization.json.JsonObject? = cena.bank(), taxas: Boolean = true, oculto: Boolean = false, letra: Float = 1f, quadros: Int = 80, antes: () -> Unit = {}) {
        CONTAS_FIN = Dispatchers.Unconfined; val ap = RuntimeEnvironment.getApplication() as App; mv.prefs.edit().apply { if (taxas) putString("taxas", CenaDeFinancas.TAXAS) else remove("taxas") }.commit(); mv.ocultar(oculto)
        if (banco != null) File(ap.filesDir, "docs").apply { mkdirs() }.resolve("bank.json").writeText(objeto("rev" to 1, "base" to banco).toString())
        foto("fin-$nome", tela, *p, dados = dados, letra = letra, quadros = quadros, rede = { null }) { antes() }
    }
    @Test fun custo() = fin("custo")
    @Test fun mes() = fin("mes") { f.mes = "2026-12" }
    @Test fun simular() = fin("simular") { f.simular() }
    @Test fun futuro() = fin("futuro", p = arrayOf("aba" to "futuro"))
    @Test fun vr() = fin("vr", p = arrayOf("aba" to "vr"))
    @Test fun categoria() = fin("categoria", tela = "financas/categoria", p = arrayOf("cat" to "Transporte"))
    @Test fun assinaturas() = fin("assinaturas", tela = "financas/categoria", p = arrayOf("cat" to "Assinaturas"))
    @Test fun lancamentos() = fin("lancamentos", tela = "financas/lancamentos")
    @Test fun banco() = fin("banco", tela = "financas/banco")
    @Test fun repete() = fin("repete", cena.json(bills = cena.bills().filter { it.id !in setOf("video", "musica", "academia") }), "financas/repete")
    @Test fun investimento() = fin("investimento", tela = "financas/investimento", p = arrayOf("id" to "i1"))

    /* estados */
    @Test fun vazio() = fin("vazio", """{"tx":[],"bills":[],"vr":[]}""", banco = null)
    @Test fun curta() = fin("curta", CenaDeFinancas(inicio = java.time.LocalDate.of(2026, 12, 3)).json())
    @Test fun grande() = fin("grande", cena.json(tx = cena.tx(6.8), bills = cena.bills().map { if (it.id == "aluguel") it.com("name" to "Aluguel do apartamento com garagem e depósito", "amount" to 12480) else it }, ajustes = listOf(objeto("id" to "financas", "teto" to 22000))))
    @Test fun oculto() = fin("oculto", oculto = true)
    @Test fun futuroOculto() = fin("futuro-oculto", p = arrayOf("aba" to "futuro"), oculto = true)
    @Test fun semTaxas() = fin("sem-taxas", p = arrayOf("aba" to "futuro"), taxas = false)
    @Test fun bancoCaiu() = fin("banco-caiu", banco = cena.bank("con" to listOf(mapOf("banco" to "Banco Teste", "status" to "LOGIN_ERROR", "atualizadoEm" to "2026-12-20T12:20:00Z"))))
    @Test fun cabe() = fin("cabe", cena.json(ajustes = listOf(objeto("id" to "financas", "teto" to 3900))))
    @Test fun letraGrande() = fin("letra", letra = 1.3f)
    @Test fun vrLetraGrande() = fin("vr-letra", p = arrayOf("aba" to "vr"), letra = 1.3f)
    @Test fun vrSemRegra() = fin("vr-sem-regra", cena.json(vr = cena.vr("2026-12-04").drop(1)), p = arrayOf("aba" to "vr"))
    @Test fun vrPrimeiro() = fin("vr-primeiro", cena.json(vr = listOf(cena.ajustesDoVr(arrayOf("saldoEm" to null, "inicio" to "2026-12-23")))), p = arrayOf("aba" to "vr"))
    @Test fun vrAcabou() = fin("vr-acabou", cena.json(vr = cena.vr("2026-12-18", 1.62)), p = arrayOf("aba" to "vr"))
    @Test fun vrParado() = fin("vr-parado", cena.json(vr = cena.vr("2026-12-17")), p = arrayOf("aba" to "vr"))
    @Test fun vrVazio() = fin("vr-vazio", cena.json(vr = listOf(cena.ajustesDoVr())), p = arrayOf("aba" to "vr"))

    /* folhas */
    @Test fun folhaDoLancamento() = fin("f-lancamento") { c.folhaLancamento(f, f.quadro!!.mesa.gastos.first { it.cat == "Transporte" && it.nat == Natureza.VARIA }.id) }
    @Test fun folhaSemLugar() = fin("f-sem-lugar") { c.folhaSemLugar(f) }
    @Test fun folhaDoTeto() = fin("f-teto") { c.folhaTeto(f) }
    @Test fun folhaDaConta() = fin("f-conta") { c.folhaConta(f, "video") }
    @Test fun folhaParaAnotar() = fin("f-novo") { c.folhaNovo(f) }
    @Test fun folhaRegistrarVr() = fin("f-registrar", p = arrayOf("aba" to "vr")) { c.folhaRegistrar(f, null) }
    @Test fun folhaDosAjustesDoVr() = fin("f-ajustes-vr", p = arrayOf("aba" to "vr")) { c.folhaAjustesDoVr(f) }
    @Test fun folhaDaData() = fin("f-recarga", p = arrayOf("aba" to "vr")) { c.folhaDaRecarga(f) }
    @Test fun folhaMais() = fin("f-mais") { c.folhaMais(f, Destinos({ _, _ -> }, {}, {}, {}, {}, {}, { _, _ -> })) }
    @Test fun resposta() = fin("f-resposta") { c.enviarDaCaixa(f, "quanto foi de transporte desde setembro?", false, Escrita(false), Destinos({ _, _ -> }, {}, {}, {}, {}, {}, { _, _ -> })) }

    /* outras larguras */
    @Config(qualifiers = "w360dp-h740dp-320dpi") @Test fun custo360() = fin("custo-360")
    @Config(qualifiers = "w360dp-h740dp-320dpi") @Test fun futuro360() = fin("futuro-360", p = arrayOf("aba" to "futuro"))
    @Config(qualifiers = "w360dp-h740dp-320dpi") @Test fun vr360() = fin("vr-360", p = arrayOf("aba" to "vr"))
    @Config(qualifiers = "w411dp-h891dp-420dpi") @Test fun custo411() = fin("custo-411")
    @Config(qualifiers = "w411dp-h891dp-420dpi") @Test fun futuro411() = fin("futuro-411", p = arrayOf("aba" to "futuro"))
    @Config(qualifiers = "w411dp-h891dp-420dpi") @Test fun vr411() = fin("vr-411", p = arrayOf("aba" to "vr"))
}
