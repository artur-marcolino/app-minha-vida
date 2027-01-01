package app.minhavida.novo

import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.minhavida.novo.base.*
import org.junit.Test

/** Uma foto de cada peça comum. */
class VitrineTest(escuro: Boolean) : FotoDoNovo(escuro) {
    /** A Mesa ligada por outra prova do mesmo processo apareceria no menu daqui. */
    @org.junit.Before fun outraVez() { app.minhavida.dados.Conversas::class.java.getDeclaredField("unica").apply { isAccessible = true }.set(null, null) }
    private fun peca(nome: String, inicio: String = "vitrine/pecas", letra: Float = 1f, quadros: Int = 60, antes: () -> Unit = {}) { CAIXA = CAIXA_DO_CHAT; foto(nome, inicio, areas = AREAS_DA_VITRINE, letra = letra, quadros = quadros, antes = antes) }

    @Test fun pecas() = peca("pecas")
    @Test fun escolhas() = peca("escolhas", "vitrine/escolhas")
    @Test fun graficos() = peca("graficos", "vitrine/graficos", quadros = 120)
    @Test fun chatVazio() = peca("caixa-fechada", "vitrine/vazia")
    @Test fun caixaAberta() = peca("caixa-aberta", "vitrine/vazia") { c.topo.escreve("Quanto custa ir a Paraty em fevereiro, de ônibus, saindo na sexta à noite?") }
    @Test fun caixaLinha() = peca("caixa-linha", "vitrine/vazia") { CAIXA = Caixa("Fale com a Rami", { true }, mais = { }, mic = { }, voz = { }, plano = PlanoCaixa(40, "") { }, linha = LinhaCaixa("Mandar e-mail à pousada?", "Ver")) }
    @Test fun caixaPrevia() = peca("caixa-previa", "vitrine/vazia") { CAIXA = Caixa("Lançar um gasto", { true }, rotulo = "Lançar", previa = { Column(Modifier.padding(start = 18.dp, top = 16.dp, end = 18.dp)) { T("27,40", estilo = Letra.al); S("Mercado, hoje") } }); c.topo.escreve("27,40 mercado") }
    @Test fun caixaParar() = peca("caixa-parar", "vitrine/vazia") { CAIXA = Caixa("Responder", { true }, mais = { }, mic = { }, voz = { }, parar = { }, plano = PlanoCaixa(92, "") { }) }
    @Test fun menu() = peca("menu") { c.menu(true) }
    @Test fun folha() = peca("folha") { c.folha("Conta") { T("Energia", estilo = Letra.h); LinhaLista("Valor", fim = { T("142,30") }) { }; LinhaLista("Vence", fim = { T("sexta, 15") }) { }; Botao("Paguei", { }, Modifier.fillMaxWidth().padding(top = 14.dp), Tom.PRINCIPAL) } }
    @Test fun confirma() = peca("confirma") { c.confirma("Apagar a conta?", "Os lançamentos ficam.", "Apagar", perigo = true) { } }
    @Test fun aviso() = peca("aviso") { c.aviso("Lançamento apagado", desfazer = { }) }
    @Test fun bichinho() = peca("bichinho", "vitrine/vazia", quadros = 70) { c.espia(Humor.NEUTRA, "dentista às 14h30, hein?") }
    @Test fun dentro() = peca("dentro") { c.ir("vitrine/dentro", "id" to 3) }
    @Test fun abrindo() = peca("abrindo", quadros = 7) { c.ir("vitrine/dentro", "id" to 3) }
    @Test fun letraGrande() = peca("letra-grande", letra = 1.3f)

    @Test @org.robolectric.annotation.Config(qualifiers = "w360dp-h740dp-320dpi") fun estreito() = peca("menu-360") { c.menu(true) }
}
