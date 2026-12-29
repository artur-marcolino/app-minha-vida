package app.minhavida.novo.financas

import app.minhavida.App
import app.minhavida.dados.Mv
import app.minhavida.novo.FotoDoNovoPc
import app.minhavida.novo.base.Casca
import app.minhavida.nucleo.*
import kotlinx.coroutines.Dispatchers
import org.junit.jupiter.api.Test
import java.io.File

internal fun limpaDeFinancas() { val a = App(); File(a.filesDir, "docs/bank.json").delete(); a.getSharedPreferences("prefs", 0).edit().remove("taxas").remove("fin.real").commit() }
/** Finanças no computador, nas três larguras. Dados inventados (CenaDeFinancas). */
class FinancasNoPcTest : FotoDoNovoPc() {
    private val cena = CenaDeFinancas()
    private fun fin(nome: String, larg: Int, alt: Int = 1080, escuro: Boolean = false, vararg p: Pair<String, Any?>, antes: (Financas, Casca) -> Unit = { _, _ -> }) {
        CONTAS_FIN = Dispatchers.Unconfined; val a = App(); a.getSharedPreferences("prefs", 0).edit().putString("taxas", CenaDeFinancas.TAXAS).putBoolean("ocultar", false).commit()
        File(a.filesDir, "docs").apply { mkdirs() }.resolve("bank.json").writeText(objeto("rev" to 1, "base" to cena.bank()).toString())
        foto("fin-$nome", "financas/inicio", *p, dados = cena.json(), escuro = escuro, larg = larg, alt = alt) { c -> antes(Financas.de(Mv.vivo!!), c) }
    }
    /** Os testes do computador dividem a mesma pasta de dados: o banco inventado não pode sobrar para os outros. */
    @org.junit.jupiter.api.AfterEach fun limpa() = limpaDeFinancas()
    @Test fun coluna() = fin("coluna", 700, 1000)
    @Test fun colunaVr() = fin("coluna-vr", 700, 1000, p = arrayOf("aba" to "vr"))
    @Test fun largo() = fin("1920", 1920)
    @Test fun largoEscuro() = fin("1920-escuro", 1920, escuro = true)
    @Test fun largoVr() = fin("1920-vr", 1920, p = arrayOf("aba" to "vr"))
    @Test fun largoSimular() = fin("1920-simular", 1920) { f, _ -> f.simular() }
    @Test fun ultra() = fin("3440", 3440, 1440)
    @Test fun ultraEscuro() = fin("3440-escuro", 3440, 1440, true)
    @Test fun estreito() = fin("1100", 1100, 820)
    @Test fun estreitoEscuro() = fin("1100-escuro", 1100, 820, true)
    @Test fun estreitoFuturo() = fin("1100-futuro", 1100, 820, p = arrayOf("aba" to "futuro"))
    @Test fun estreitoVr() = fin("1100-vr", 1100, 820, p = arrayOf("aba" to "vr"))
}
