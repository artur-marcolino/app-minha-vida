package app.minhavida.ui.telas

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import app.minhavida.dados.*
import app.minhavida.dados.ConversaPorVoz.Fase
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import kotlinx.coroutines.delay

/*
 * A conversa por voz ocupa o lugar da conversa. Cada estado tem cor, desenho e movimento próprios, para ele saber de longe, sem ler:
 * ciano é a voz dele (as barras seguem o microfone), lilás é espera, rosa é a Rami falando, âmbar é problema.
 */
private val Fase.cor get() = when (this) { Fase.OUVINDO -> Cor.ciano; Fase.FALANDO -> Cor.rosa; Fase.SEM_REDE, Fase.ERRO -> Cor.ambar; else -> Cor.lilas }
private val Fase.nome get() = when (this) { Fase.OUVINDO -> "Ouvindo"; Fase.PENSANDO -> "Pensando"; Fase.FALANDO -> "Falando"; Fase.PAUSADA -> "Pausada"; Fase.SEM_REDE -> "Sem conexão"; Fase.ERRO -> "Parei aqui" }

@Composable internal fun TelaVoz(cs: Conversas, v: ConversaPorVoz, acoes: Acoes) {
    val c = v.c; val fase = v.fase
    BackHandler { v.sair() }
    if (fase != Fase.PAUSADA && fase != Fase.ERRO) TelaAcesa()
    val pedidos = c.viva?.blocos.orEmpty().filterIsInstance<BlocoConversa.Aprovar>().filter { it.estado == BlocoConversa.PENDENTE }; val agentesPedem = c.trabalhos.values.any { pedidoDoTrabalho(cs, it) != null }; val pede = pedidos.isNotEmpty() || agentesPedem
    // o que um toque na tela faz. Ouvindo, nada: seria fácil parar sem querer. Com um pedido de OK à vista, também não: o dedo que erra o botão mudaria tudo
    val toque: Pair<String, () -> Unit>? = when {
        pede && fase != Fase.FALANDO -> null
        fase == Fase.FALANDO -> "Calar a Rami" to v::calar
        fase == Fase.PENSANDO -> "Falar mais" to v::calar
        fase == Fase.PAUSADA -> "Continuar a conversa" to v::continuar
        else -> null
    }
    Column(Modifier.fillMaxSize()) {
        BarraTela("RAMI.SYS · voz", false, Faixa.RAMI) { BotaoIcone(Icone.x, "Sair da conversa por voz", v::sair, tamanho = 20.dp) }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().telaTerminal().then(if (toque != null) Modifier.clickable(remember { MutableInteractionSource() }, null, onClickLabel = toque.first, role = Role.Button, onClick = toque.second) else Modifier)) {
            // o pedido de OK toma o lugar do retrato: é o que ele precisa ver
            val retrato = minOf(maxWidth * .74f, (maxHeight - 400.dp) * 1.1f, 340.dp).takeIf { it >= 120.dp && !pede }; val esperaOk = pede && fase == Fase.PENSANDO; val cor = if (esperaOk) Cor.ambar else fase.cor
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                if (retrato != null) {
                    val luz by animateFloatAsState(when (fase) { Fase.FALANDO -> 1f; Fase.OUVINDO, Fase.PENSANDO -> .5f; else -> .2f }, tween(if (comMovimento()) 220 else 0), label = "luz")
                    RetratoRami(retrato, Modifier.graphicsLayer { alpha = luz }.clearAndSetSemantics {})
                }
                Sinal(v, fase, cor)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    T(if (esperaOk) "Preciso do seu OK" else fase.nome, Modifier.semantics { heading(); if (fase == Fase.ERRO || fase == Fase.PAUSADA || fase == Fase.SEM_REDE) liveRegion = LiveRegionMode.Polite }, Letra.titulo.copy(shadow = brilho(cor)), cor, 1)
                    val linha = when {
                        fase == Fase.ERRO -> v.motivo
                        fase == Fase.PAUSADA -> v.motivo.ifEmpty { "Toque para continuar" }
                        fase == Fase.SEM_REDE -> if (v.ouvindo) "Pode falar, eu guardo e escrevo quando voltar" else if (c.execucao != null) "Continuo quando voltar" else "Guardei o que você disse e mando quando voltar"
                        fase == Fase.FALANDO -> "Toque para calar"
                        esperaOk -> ""
                        fase == Fase.PENSANDO -> c.execucao?.let { fazendoAgora(c.viva?.blocos.orEmpty()) } ?: "Terminando de escutar"
                        v.disseAlgo -> ""
                        else -> "Pode falar"
                    }
                    if (linha.isNotEmpty()) T(linha, estilo = Vt, cor = if (fase == Fase.ERRO || fase == Fase.SEM_REDE) Cor.ambar else Cor.lilas, alinhar = androidx.compose.ui.text.style.TextAlign.Center)
                }
                // o que foi dito cresce para baixo e fica preso no fim, com a palavra nova sempre à vista
                val rola = rememberScrollState(); LaunchedEffect(rola.maxValue, fase) { rola.scrollTo(if (fase == Fase.FALANDO) 0 else rola.maxValue) }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rola), Arrangement.spacedBy(8.dp)) {
                    for (b in pedidos) key(b.id) { PecaDaResposta(b, acoes) }
                    if (agentesPedem) PedidosDosAgentes(cs, c)
                    if (fase == Fase.FALANDO) Fala("RAMI>", v.fala, Cor.rosa)
                    else {
                        val dele = c.texto.trim().ifEmpty { c.saindo?.texto?.trim().orEmpty() }.ifEmpty { if (fase == Fase.PENSANDO) c.turnos.lastOrNull { it.dono }?.texto?.let(::semMarcadores).orEmpty() else "" }
                        if (dele.isNotEmpty()) Fala("C:\\HUB>", dele, Cor.ciano)
                    }
                    for (x in c.fila) T("[FILA] " + semMarcadores(x.texto), estilo = Vt, cor = Cor.ambar, linhas = 1)
                }
                QuemEscuta(v)
            }
        }
        Column(Modifier.fillMaxWidth().background(Cor.janela)) {
            Box(Modifier.fillMaxWidth().height(2.dp).background(Cor.apagado))
            CompositionLocalProvider(LocalCor provides Cor.texto) {
                Row(Modifier.naPagina().padding(horizontal = 10.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Botao("Sair", v::sair, icone = Icone.x, altura = ALTO, descricao = "Sair da conversa por voz")
                    Spacer(Modifier.weight(1f))
                    val apagar = v.disseAlgo && fase != Fase.PENSANDO && fase != Fase.FALANDO && (v.ouvindo || fase == Fase.PAUSADA || fase == Fase.ERRO)
                    if (apagar) Botao("Apagar", v::cancelar, icone = Icone.trash, altura = ALTO, descricao = "Apagar o que você disse")
                    when {
                        fase == Fase.FALANDO -> Botao("Calar", v::calar, icone = Icone.voice, tipo = Tipo.RAMI, altura = ALTO, descricao = "Calar a Rami")
                        fase == Fase.PENSANDO -> { Botao("Parar", { cs.parar(c); v.calar() }, altura = ALTO, descricao = "Parar a resposta", ligado = c.execucao?.parando == false); Botao("Falar", v::calar, icone = Icone.voice, tipo = Tipo.RAMI, altura = ALTO, descricao = "Falar mais") }
                        v.ouvindo && v.disseAlgo -> Botao("Mandar", v::mandarJa, icone = Icone.left, giro = Giro.CIMA, tipo = Tipo.RAMI, altura = ALTO, descricao = "Mandar agora")
                        v.ouvindo || fase == Fase.SEM_REDE -> Botao("Pausar", { v.pausar() }, altura = ALTO, descricao = "Pausar a conversa")
                        fase == Fase.ERRO && v.falhouResposta -> Botao("Repetir", v::repetir, icone = Icone.sync, tipo = Tipo.RAMI, altura = ALTO, descricao = "Mandar a pergunta de novo")
                        else -> Botao("Continuar", v::continuar, icone = Icone.voice, tipo = Tipo.RAMI, altura = ALTO, descricao = "Continuar a conversa")
                    }
                }
            }
        }
    }
}
private val ALTO = 48.dp

@Composable private fun Fala(quem: String, texto: String, cor: Color) = Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
    T(quem, Modifier.padding(end = 8.dp), Vt.copy(shadow = brilho(cor)), cor, 1); T(texto, Modifier.weight(1f), Vt.copy(shadow = brilho(cor)), cor)
}

/** O desenho do estado, no mesmo lugar para todos. A linha embaixo enche enquanto ele está calado: cheia, a fala vai. */
@Composable private fun Sinal(v: ConversaPorVoz, fase: Fase, cor: Color) {
    var passo by remember { mutableIntStateOf(0) }; val anda = comMovimento() && (fase == Fase.PENSANDO || fase == Fase.FALANDO)
    // de passo em passo: uma animação contínua redesenharia a tela inteira a cada quadro
    LaunchedEffect(anda, fase) { while (anda) { delay(if (fase == Fase.FALANDO) 110 else 260); passo++ } }
    val fala = fase == Fase.OUVINDO || v.ouvindo
    Box(Modifier.fillMaxWidth().widthIn(max = 420.dp).height(68.dp).clearAndSetSemantics {}.drawBehind {
        val q = 4.dp.toPx(); val alto = size.height - 12.dp.toPx(); val meio = alto / 2
        fun bloco(x: Float, y: Float, l: Float, a: Float, c: Color = cor) = drawRect(c, Offset(x, y), Size(l, a))
        when {
            fala -> barras(v.volume.size, alto, cor) { v.volume[it] }
            fase == Fase.FALANDO -> { val n = Gravador.BARRAS; barras(n, alto, cor) { i -> val d = 1 - kotlin.math.abs(i - n / 2f) / (n / 2f); if (anda) d * (.35f + .65f * ONDA[(i * 5 + passo * 3) % ONDA.size]) else d * .8f } }
            fase == Fase.PENSANDO -> { val l = q * 5; for (i in 0..2) bloco(size.width / 2 + (i - 1) * l * 1.8f - l / 2, meio - l / 2, l, l, if (!anda || passo % 4 == i) cor else cor.copy(alpha = .25f)) }
            fase == Fase.PAUSADA -> { val l = q * 4; bloco(size.width / 2 - l * 1.5f, meio - l * 1.5f, l, l * 3); bloco(size.width / 2 + l * .5f, meio - l * 1.5f, l, l * 3) }
            fase == Fase.SEM_REDE -> { val n = 9; val l = size.width * .6f / (n * 2); for (i in 0 until n) if (i !in 3..5) bloco(size.width * .2f + i * l * 2.1f, meio - q / 2, l, q); for (i in -2..2) { bloco(size.width / 2 + i * q - q / 2, meio + i * q - q / 2, q, q); if (i != 0) bloco(size.width / 2 + i * q - q / 2, meio - i * q - q / 2, q, q) } }
            else -> { val l = q * 2; bloco(size.width / 2 - l / 2, meio - q * 5, l, q * 6); bloco(size.width / 2 - l / 2, meio + q * 3, l, l) }
        }
        if (fala) { val y = size.height - 4.dp.toPx(); val g = 4.dp.toPx(); drawRect(cor.copy(alpha = .18f), Offset(0f, y), Size(size.width, g)); drawRect(cor, Offset(0f, y), Size(size.width * v.espera, g)) }
    })
}
private val ONDA = floatArrayOf(.2f, .7f, .45f, 1f, .3f, .85f, .55f, .15f, .9f, .4f, .65f)
private fun DrawScope.barras(n: Int, alto: Float, cor: Color, v: (Int) -> Float) { val p = size.width / n; for (i in 0 until n) { val h = maxOf(3.dp.toPx(), v(i).coerceIn(0f, 1f) * alto); drawRect(cor, Offset(i * p, (alto - h) / 2), Size(p * .55f, h)) } }

/** Quem transforma a fala em texto. Ele escolhe e compara; quando a escolha não pode valer, a linha diz por quê. */
@Composable private fun QuemEscuta(v: ConversaPorVoz) {
    val p = v.portugues; val celular = v.quem == QuemOuve.CELULAR
    val aviso = when {
        !celular -> ""
        v.celularFalhou.isNotEmpty() -> v.celularFalhou + " O notebook está ouvindo."
        p == PortuguesLocal.NAO_TEM -> "Este celular não entende português sozinho. O notebook está ouvindo."
        p == PortuguesLocal.BAIXAR -> "Falta baixar o português no celular. Por enquanto, o notebook ouve."
        p == PortuguesLocal.BAIXANDO -> "O celular está baixando o português. Por enquanto, o notebook ouve."
        else -> ""
    }
    Column(Modifier.fillMaxWidth()) {
        if (aviso.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            T(aviso, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, Vt, Cor.ambar)
            if (v.celularFalhou.isNotEmpty()) Etiquetinha("tentar", "Tentar o celular de novo") { v.escolher(QuemOuve.CELULAR) } else if (p == PortuguesLocal.BAIXAR) Etiquetinha("baixar", "Baixar o português no celular", v::baixarPortugues)
        }
        Row(Modifier.fillMaxWidth().semantics { selectableGroup() }, verticalAlignment = Alignment.CenterVertically) {
            T("Quem ouve", Modifier.weight(1f), Vt, Cor.lilas, 1)
            for (q in QuemOuve.entries) { val on = v.quem == q
                Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.RadioButton) { v.escolher(q) }.semantics { selected = on }.padding(start = 6.dp), Alignment.Center) { T(q.nome.uppercase(PT), Modifier.background(if (on) Cor.ciano else Color.Transparent).border(1.dp, Cor.ciano).padding(horizontal = 10.dp, vertical = 6.dp), Letra.rotulo, if (on) Cor.fundo else Cor.ciano, 1) }
            }
        }
    }
}
