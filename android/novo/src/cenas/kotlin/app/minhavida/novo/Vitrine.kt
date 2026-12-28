package app.minhavida.novo

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.novo.chat.MenuDesenho
import app.minhavida.nucleo.Conversa

/** O menu da vitrine não muda quando uma área fica pronta: assim a foto das peças é a mesma em todos os ramos. */
val AREAS_DA_VITRINE get() = listOf(AreaVitrine, Area("agenda", "Agenda", Icone.calendarBlank, "agenda/inicio", 10, construida = false), Area("financas", "Finanças", Icone.wallet, "financas/inicio", 20, construida = false), Area("notas", "Notas", Icone.note, "notas/inicio", 30, construida = false), Area("controle", "Controle", Icone.sliders, "controle/inicio", 50, construida = false))
/** As peças comuns em cena, para as fotos (celular e computador) e para quem quer copiar o jeito de usar. Tudo inventado. */
val AreaVitrine = Area("vitrine", "Vitrine", Icone.star, "vitrine/pecas", 1, listOf(
    Tela("vitrine/pecas") { t -> Pecas(t) },
    Tela("vitrine/escolhas") { t -> Escolhas(t) },
    Tela("vitrine/graficos") { t -> Graficos(t) },
    Tela("vitrine/vazia", pc = { t -> VaziaPc(t) }) { t -> VaziaCel(t) },
    Tela("vitrine/dentro", alto = Alto.VOLTAR) { t -> Pagina("Dentro") { item { T("Conta ${t.txt("id")}", Modifier.padding(top = 20.dp)) }; items(30) { LinhaLista("Linha $it") { } } }; t.UsaAlto(BotaoAlto(Icone.plus, "Novo") { }) },
))
@Composable private fun Pecas(t: TelaViva) {
    t.UsaAlto(BotaoAlto(Icone.plus, "Nova conta") { }); t.UsaCaixa(Caixa("Lançar um gasto", { true }))
    Pagina("Finanças") {
        item { T("2.480", Modifier.padding(top = 14.dp), Letra.numero); S("livres para gastar em janeiro") }
        item { Grupo("A pagar") }
        item { LinhaLista("Internet", apoio = "amanhã", icone = Icone.wifiHigh, fim = { T("99,90", estilo = Letra.texto.coluna()) }) { } }
        item { LinhaLista("Energia", apoio = "sexta, 15", icone = Icone.lightning, modifier = Modifier.abre("vitrine/dentro", "id" to 3), fim = { T("142,30", estilo = Letra.texto.coluna()) }, aoTocar = null) }
        item { LinhaLista("Levar o exame antigo", comeco = { Marca(true) }, corDoTitulo = Cor.t2) { }; LinhaLista("Comprar pilha", comeco = { Marca(false) }) { } }
        item { Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp)) { Botao("Marcar", { t.casca.folha("Conta") { FolhaComprida() } }, tom = Tom.PRINCIPAL); Botao("Adiar", { t.casca.aviso("Lançamento apagado", desfazer = { t.casca.aviso("Voltou") }) }); Botao("Deixar", { t.casca.confirma("Apagar a conta?", "Os lançamentos ficam.", "Apagar", perigo = true) { t.casca.aviso("Apagada") } }, tom = Tom.TEXTO) } }
        item { Cartao(Modifier.padding(top = 18.dp)) { T("Posso mandar este e-mail?", estilo = Letra.t1); T("Olá! Há quarto para dois de 11 a 15 de fevereiro?", Modifier.padding(top = 8.dp, bottom = 16.dp), cor = Cor.t2); Row { Botao("Mandar", { }, tom = Tom.PRINCIPAL); Botao("Não mandar", { }, tom = Tom.TEXTO) } } }
    }
}
@Composable private fun FolhaComprida() { val c = rememberTextFieldState(); T("Energia", estilo = Letra.h); Campo(c, "Nome na folha", Modifier.padding(vertical = 10.dp)); for (i in 1..14) LinhaLista("Opção $i") { } }
@Composable private fun Escolhas(t: TelaViva) {
    var aba by remember { mutableIntStateOf(1) }; var a by remember { mutableStateOf(true) }; var b by remember { mutableStateOf(false) }
    Pagina("Ajustes") {
        item { Abas(listOf("Semana", "Mês", "Ano"), aba, Modifier.padding(top = 12.dp)) { aba = it } }
        item { LinhaChave("Avisar quando a Rami responder", a) { a = it }; LinhaChave("Esconder valores", b, apoio = "Troca os números por pontos") { b = it } }
        item { Row(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(8.dp)) { Ficha("Mercado", true) { }; Ficha("Casa", false, icone = Icone.house) { }; Ficha("Lazer", false) { } } }
        item { Campo(rememberTextFieldState("Dentista"), "Nome", Modifier.padding(bottom = 10.dp)); Campo(rememberTextFieldState(), "Onde") }
        item { Recado("Sem conexão com o computador.", "Tentar", Modifier.padding(top = 14.dp)) }
        item { Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) { Gira(); Anel(40, 24.dp); Anel(null, 24.dp); Ponto(true); Bichinho(); Bichinho(Humor.CONFUSA) } }
        item { Esqueleto(2, Modifier.padding(top = 8.dp)) }
        item { Vazio("Nada marcado", "Um dia inteiro livre.", botao = "Marcar algo") }
    }
}
@Composable private fun Graficos(t: TelaViva) {
    var c by remember { mutableStateOf<Int?>(4) }
    Pagina("Gráficos") {
        item { Barras(listOf(Coluna("ago", 2910.0, "2.910"), Coluna("set", 3120.0, "3.120"), Coluna("out", 2685.0, "2.685"), Coluna("nov", 3340.0, "3.340"), Coluna("dez", 4105.0, "4.105"), Coluna("jan", 1738.0, "1.738", true)), Modifier.padding(top = 16.dp), escolhida = c, teto = 3000.0, mostraValores = true) { c = it } }
        item { Linha(listOf(0.0, 186.0, 186.0, 1386.0, 1434.0, 1434.0, 1538.0, 1538.0, 1681.0, 1705.0, 1737.0), Modifier.padding(top = 26.dp), faixa = (1..19).map { (1737.0 + it * 45)..(1737.0 + it * 110) }, teto = 3000.0) { } }
        item { BarraDePartes(listOf(Parte(1200.0, Cor.pl), Parte(329.0, Cor.mistura(Cor.pl, Cor.bg, .7f)), Parte(88.0, Cor.mistura(Cor.pl, Cor.bg, .5f)), Parte(80.0, Cor.mistura(Cor.pl, Cor.bg, .3f))), Modifier.padding(top = 26.dp)) }
        item { Progresso(.4f, Modifier.padding(top = 22.dp)) }
        item { Regua("Mercado", 650f, 0f..1200f, 10f, "650", marcas = listOf(400f, 820f)) { _, _ -> } }
    }
}
@Composable private fun VaziaCel(t: TelaViva) { T("Boa tarde, Artur.", Modifier.padding(start = 24.dp, end = 24.dp, top = 306.dp + topoDaTela()), Letra.h); t.UsaCaixa(CAIXA) }
@Composable private fun VaziaPc(t: TelaViva) { Box(Modifier.fillMaxSize(), Alignment.Center) { T("Boa tarde, Artur.", estilo = Letra.h) }; t.UsaCaixa(CAIXA) }
/** A foto troca isto para mostrar cada jeito da caixa. */
var CAIXA by mutableStateOf<Caixa?>(null)
val CAIXA_DO_CHAT = Caixa("Fale com a Rami", { true }, mais = { }, mic = { }, voz = { }, plano = PlanoCaixa(40, "Opus 5.6, Inteligente") { })

@Composable fun MenuDaVitrine(c: Casca) = MenuDesenho(c, listOf(Conversa("viagem", "Viagem de fevereiro", 0), Conversa("internet", "Internet mais barata", 0, trabalhando = true), Conversa("extrato", "Extrato de janeiro", 0, precisa = true), Conversa("e", "Plano de estudos", 0)), "viagem", 1)
