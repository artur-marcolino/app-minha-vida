package app.minhavida

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.minhavida.dados.caixa
import app.minhavida.nucleo.*
import app.minhavida.ui.kobo.*
import java.time.LocalDate
import java.time.YearMonth

/** Calendário e relógio de escolher, no estilo do app. As telas chamam pelos nomes do Android. */
@Composable fun CaixasPc() {
    DatePickerDialog.aberto.value?.let { Calendario(it) { DatePickerDialog.aberto.value = null } }
    TimePickerDialog.aberto.value?.let { Relogio(it) { TimePickerDialog.aberto.value = null } }
}
@Composable private fun Calendario(d: DatePickerDialog, fechar: () -> Unit) {
    val sel = LocalDate.of(d.ano, d.mes + 1, d.dia); var m by remember(d) { mutableStateOf(YearMonth.from(sel)) }; val hoje = LocalDate.now()
    Dialog(fechar, caixa()) {
        app.minhavida.dados.FecharComEsc(fechar)
        Janela("CALENDARIO.EXE", Modifier.width(400.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BotaoIcone(Icone.left, "Mês anterior", { m = m.minusMonths(1) }); T("${MESES[m.monthValue - 1]} ${m.year}".replaceFirstChar { it.uppercase() }, Modifier.weight(1f), Letra.barra, alinhar = TextAlign.Center); BotaoIcone(Icone.left, "Próximo mês", { m = m.plusMonths(1) }, giro = Giro.DIREITA)
            }
            Row { for (x in listOf("D", "S", "T", "Q", "Q", "S", "S")) T(x, Modifier.weight(1f), Letra.miudo, Cor.apagado, alinhar = TextAlign.Center) }
            val ini = m.atDay(1).let { it.minusDays((it.dayOfWeek.value % 7).toLong()) }
            for (s in 0 until 6) Row { for (k in 0 until 7) {
                val x = ini.plusDays((s * 7 + k).toLong()); val on = x == sel
                Box(Modifier.weight(1f).height(40.dp).background(if (on) Cor.azul else Color.Transparent).then(if (x == hoje) Modifier.border(2.dp, Cor.azul) else Modifier).clickable { d.aoEscolher(null, x.year, x.monthValue - 1, x.dayOfMonth); fechar() }.semantics { contentDescription = longa(x) }, Alignment.Center) { T("${x.dayOfMonth}", cor = if (on) Color.White else if (YearMonth.from(x) == m) Cor.texto else Cor.apagado) }
            } }
        }
    }
}
@Composable private fun Relogio(t: TimePickerDialog, fechar: () -> Unit) {
    var s by remember(t) { mutableStateOf("%02d:%02d".format(t.hora, t.minuto)) }
    val lida = Regex("^\\s*(\\d{1,2})\\s*[:h]?\\s*(\\d{2})?\\s*$").find(s)?.let { r -> (r.groupValues[1].toInt() to (r.groupValues[2].toIntOrNull() ?: 0)).takeIf { it.first < 24 && it.second < 60 } }
    fun ok() { lida?.let { t.aoEscolher(null, it.first, it.second); fechar() } }
    Dialog(fechar, caixa()) {
        app.minhavida.dados.FecharComEsc(fechar)
        Janela("RELOGIO.EXE", Modifier.width(340.dp)) {
            Campo(s, { s = it }, rotulo = "Hora", estilo = Letra.titulo, erro = if (lida == null) "Escreva como 14:30" else null, acoes = androidx.compose.foundation.text.KeyboardActions { ok() })
            for (l in listOf(8..13, 14..19)) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) { for (h in l) Box(Modifier.weight(1f)) { Opcao("$h", lida?.first == h, { s = "%02d:%02d".format(h, lida?.second ?: 0) }) } }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp, Alignment.End)) { Botao("Cancelar", fechar); Botao("Usar", ::ok, tipo = Tipo.PRINCIPAL, ligado = lida != null) }
        }
    }
}
