package app.minhavida.novo

import app.minhavida.novo.base.*
import kotlin.test.Test

/** As mesmas peças no computador (a vitrine de novo/src/cenas). */
class VitrinePcTest : FotoDoNovoPc() {
    private fun peca(nome: String, tela: String, escuro: Boolean = false, antes: (Casca) -> Unit = {}) { CAIXA = CAIXA_DO_CHAT; foto(nome, tela, areas = AREAS_DA_VITRINE, escuro = escuro, antes = antes) }
    @Test fun pecas() = peca("pecas", "vitrine/pecas")
    @Test fun vazia() = peca("vazia", "vitrine/vazia", true)
    @Test fun janela() = peca("janela", "vitrine/escolhas") { c -> c.confirma("Apagar a conta?", "Os lançamentos ficam.", "Apagar", perigo = true) { } }
    @Test fun painel() = peca("painel", "vitrine/graficos") { c -> c.painel("Energia") { LinhaLista("Valor", fim = { T("142,30") }) { } }; c.aviso("Lançamento apagado", desfazer = { }) }
}
