package app.minhavida.novo.chat

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.novo.pc.*
import app.minhavida.nucleo.PlanoIa

/** O que aparece ao lado dos planos: quem responde. É o Controle que preenche. */
var quemResponde: (@Composable (TelaViva) -> Unit)? = null

/** Planos no computador: o número grande e a lista à esquerda, quem responde à direita. A leitura é de TelaPlanos. */
@Composable internal fun PlanosNoPc(t: TelaViva, x: LinhaDePlano?, linhas: List<LinhaDePlano>, outros: List<PlanoIa>, frase: String, renova: (LinhaDePlano) -> String, lido: String, lendo: Boolean, falhou: Boolean, primeira: Boolean, escolher: (LinhaDePlano) -> Unit, ler: () -> Unit) {
    val lado = t.casca.noPc.not(); val dois = t.largura >= 932.dp && !lado; val meio = if (lado) 28.dp else 56.dp
    @Composable fun Numeros() = Column {
        if (x == null) { if (lendo && primeira) Demorando { Esqueleto(4, Modifier.padding(top = 14.dp)) } else Vazio("Ainda sem leitura de uso.", if (falhou) "Sem conexão com o computador." else "O computador lê os planos de tempos em tempos.", Modifier.padding(top = 14.dp), "Ler agora", ler) }
        else {
            TextoQueTroca(x.nome, Modifier.padding(top = if (lado) 0.dp else 14.dp), estilo = Letra.texto); val num = if (lado) 76 else 120
            NumeroQueConta(x.j.pct.toDouble(), Modifier.padding(top = 6.dp, bottom = 16.dp).offset(x = if (lado) (-2).dp else (-5).dp), Letra.numero.copy(fontSize = num.sp, lineHeight = (num * 1.1f).sp, letterSpacing = (-.03).em)) { "${it.toInt()}%" }
            val a = remember { Animatable(0f) }; LaunchedEffect(x.k, x.j.pct) { a.animateTo(x.j.pct / 100f, tween(560, easing = Curva.sai)) }; val pl = Cor.pl; val tr = Cor.tr
            Spacer(Modifier.fillMaxWidth().height(12.dp).drawBehind { val r = CornerRadius(size.height / 2); drawRoundRect(tr, cornerRadius = r); if (a.value > 0f) drawRoundRect(pl, size = Size(maxOf(size.height, size.width * a.value), size.height), cornerRadius = r) })
            T(frase, Modifier.padding(top = 14.dp, bottom = 26.dp).heightIn(min = 26.dp), cor = Cor.t2)
            for (l in linhas) if (l !== x) key(l.k) { Row(Modifier.fillMaxWidth().toquePc(canto = 20.dp, fora = 14.dp) { escolher(l) }.heightIn(min = 66.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Anel(l.j.pct, 26.dp); Column(Modifier.weight(1f)) { T(l.nome); S(renova(l)) }; T("${l.j.pct}%", Modifier.width(52.dp), Letra.forte.coluna(), alinhar = TextAlign.End, linhas = 1) } }
        }
        for (o in outros) Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Spacer(Modifier.width(26.dp)); T(o.nome, Modifier.weight(1f)); S(o.erro ?: "sem uso na semana") }
        if (lido.isNotEmpty()) Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { S(lido); if (lendo) Box(Modifier.size(44.dp), Alignment.Center) { Gira(16.dp) } else CompositionLocalProvider(LocalTinta provides Cor.t2) { BotaoPc(Icone.arrowsClockwise, "Ler de novo", tamanho = 18.dp, aoTocar = ler) } }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = meio, end = meio, top = if (lado) 4.dp else 22.dp, bottom = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) { Column(Modifier.widthIn(max = 1248.dp).fillMaxWidth()) {
        if (!lado) TituloPc("Planos e uso"); val quem = quemResponde
        if (dois) Row(Modifier.padding(top = 20.dp), Arrangement.spacedBy(110.dp)) { Box(Modifier.weight(1.3f)) { Numeros() }; Column(Modifier.weight(1f).padding(top = 14.dp)) { quem?.invoke(t) } }
        else { Numeros(); if (!lado) Column(Modifier.padding(top = 34.dp)) { quem?.invoke(t) } else Box(Modifier.padding(top = 12.dp).fillMaxWidth().toquePc(canto = 20.dp, fora = 14.dp) { t.casca.mesa?.trocar("chat/planos") }.heightIn(min = 48.dp), Alignment.CenterStart) { T("Abrir a tela inteira", cor = Cor.t2) } }
    } }
}
