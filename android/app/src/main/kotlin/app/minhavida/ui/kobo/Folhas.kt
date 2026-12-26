package app.minhavida.ui.kobo

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.minhavida.dados.FecharComEsc
import app.minhavida.dados.NO_COMPUTADOR
import app.minhavida.dados.caixa
import app.minhavida.dados.telaToda
import app.minhavida.nucleo.curta
import app.minhavida.ui.LocalMeioDaFolha
import app.minhavida.nucleo.relativa
import java.time.LocalDate

/**
 * Folha que sobe do pé da tela: título, conteúdo que rola e botões sempre à vista acima do teclado.
 * Fecha pelo X, por Voltar, tocando fora ou arrastando a barra para baixo. Com mudou = true, pergunta antes de descartar.
 */
@Composable fun Folha(titulo: String, aoFechar: () -> Unit, mudou: Boolean = false, faixa: Faixa = Faixa.AZUL, botoes: (@Composable RowScope.() -> Unit)? = null, conteudo: @Composable ColumnScope.() -> Unit) {
    var perguntar by remember { mutableStateOf(false) }
    val fechar = { if (mudou) perguntar = true else aoFechar() }
    var y by remember { mutableFloatStateOf(0f) }; val meio = LocalMeioDaFolha.current
    Dialog(fechar, telaToda()) {
        FecharComEsc(fechar)
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(Color(0x990B0B0F)).pointerInput(mudou) { detectTapGestures { fechar() } }.semantics { contentDescription = "Fechar"; onClick { fechar(); true } })
            Column(Modifier.align(if (NO_COMPUTADOR) noMeioDe(meio) else Alignment.BottomCenter).statusBarsPadding().padding(top = 24.dp).offset { IntOffset(0, y.toInt()) }.widthIn(max = 640.dp).fillMaxWidth().background(Cor.janela).relevo().navigationBarsPadding().imePadding().padding(2.dp)) {
                CompositionLocalProvider(LocalCor provides faixa.letra) {
                    Row(Modifier.fillMaxWidth().background(faixa.fundo).draggable(rememberDraggableState { y = (y + it).coerceAtLeast(0f) }, Orientation.Vertical, onDragStopped = { v -> if (y > 220 || v > 1800) fechar(); y = 0f }).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        T(titulo, Modifier.weight(1f).semantics { heading() }, Letra.barra, linhas = 1)
                        BotaoIcone(Icone.x, "Fechar", fechar)
                    }
                }
                val primeiro = remember { if (NO_COMPUTADOR) PrimeiroCampo() else null }
                CompositionLocalProvider(LocalCor provides Cor.texto, LocalPrimeiroCampo provides primeiro) {
                    Column(Modifier.weight(1f, false).fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp), Arrangement.spacedBy(12.dp), content = conteudo)
                    if (botoes != null) Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically, botoes)
                }
            }
        }
    }
    if (perguntar) Confirmar("Descartar o que você mudou?", "Esta folha tem mudanças que não foram salvas.", "Descartar", { perguntar = false; aoFechar() }, { perguntar = false })
}

/** No meio da altura; na largura, em cima de quem abriu a folha, sem sair da janela. */
private fun noMeioDe(meio: (() -> Float?)?) = Alignment { t, espaco, _ -> IntOffset(((meio?.invoke() ?: (espaco.width / 2f)) - t.width / 2f).toInt().coerceIn(0, maxOf(0, espaco.width - t.width)), (espaco.height - t.height) / 2) }

/** Pergunta com duas saídas. Use para apagar e para o que não tem volta. */
@Composable fun Confirmar(titulo: String, texto: String, sim: String, aoSim: () -> Unit, aoNao: () -> Unit, nao: String = "Cancelar") {
    val meio = LocalMeioDaFolha.current
    val dentro: @Composable () -> Unit = {
        FecharComEsc(aoNao)
        Janela("AVISO.SYS", faixa = Faixa.AVISO) {
            T(titulo, estilo = Letra.barra); T(texto)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp, Alignment.End)) { Botao(nao, aoNao); Botao(sim, aoSim, tipo = Tipo.PRINCIPAL) }
        }
    }
    if (meio == null) Dialog(aoNao, caixa()) { dentro() }
    else Dialog(aoNao, telaToda()) { Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { aoNao() } }) { Box(Modifier.align(noMeioDe(meio)).padding(16.dp).widthIn(max = 460.dp).pointerInput(Unit) { detectTapGestures {} }) { dentro() } } }
}

/** Item de menu dentro de uma folha. */
@Composable fun ItemMenu(texto: String, icone: Icone, onClick: () -> Unit, detalhe: String? = null, giro: Giro = Giro.NENHUM) =
    Linha(onClick = onClick) { Box(Modifier.size(32.dp), Alignment.Center) { Pixel(icone, 16.dp, giro = giro) }; Column(Modifier.weight(1f).padding(vertical = 8.dp)) { T(texto); if (detalhe != null) T(detalhe, estilo = Letra.miudo, cor = Cor.apagado) } }

/** Campo de data: atalhos e o calendário do Android. valor null = sem data. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun CampoData(rotulo: String, valor: LocalDate?, aoMudar: (LocalDate?) -> Unit, modifier: Modifier = Modifier, podeSemData: Boolean = true, atalhos: Boolean = true) {
    val c = LocalContext.current; val hoje = LocalMv.current.hoje.value
    Column(modifier, Arrangement.spacedBy(2.dp)) {
        T(rotulo, estilo = Letra.miudo, cor = Cor.apagado)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (atalhos) { Opcao("Hoje", valor == hoje, { aoMudar(hoje) }); Opcao("Amanhã", valor == hoje.plusDays(1), { aoMudar(hoje.plusDays(1)) }) }
            val outra = valor != null && (!atalhos || (valor != hoje && valor != hoje.plusDays(1)))
            Opcao(if (outra) (if (atalhos) curta(valor!!) else relativa(valor!!, hoje)) + (if (valor!!.year != hoje.year) " ${valor.year}" else "") else "Escolher", outra, {
                val d = valor ?: hoje
                DatePickerDialog(c, { _, a, m, dia -> aoMudar(LocalDate.of(a, m + 1, dia)) }, d.year, d.monthValue - 1, d.dayOfMonth).show()
            }, icone = Icone.cal)
            if (podeSemData) Opcao("Sem data", valor == null, { aoMudar(null) })
        }
    }
}

/** Campo de hora "HH:MM"; vazio = dia todo. */
@Composable fun CampoHora(rotulo: String, valor: String, aoMudar: (String) -> Unit, modifier: Modifier = Modifier, vazio: String = "Dia todo") {
    val c = LocalContext.current
    Column(modifier, Arrangement.spacedBy(2.dp)) {
        T(rotulo, estilo = Letra.miudo, cor = Cor.apagado)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Opcao(vazio, valor.isEmpty(), { aoMudar("") })
            Opcao(valor.ifEmpty { "Escolher" }, valor.isNotEmpty(), {
                val h = valor.substringBefore(':').toIntOrNull() ?: 9; val m = valor.substringAfter(':', "").toIntOrNull() ?: 0
                TimePickerDialog(c, { _, a, b -> aoMudar("%02d:%02d".format(a, b)) }, h, m, true).show()
            })
        }
    }
}
