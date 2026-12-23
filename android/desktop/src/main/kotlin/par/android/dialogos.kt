package android.app

import android.content.Context
import androidx.compose.runtime.mutableStateOf

/** Calendário e relógio do Android; aqui a janela os desenha no estilo do app (CaixasPc.kt). */
class DatePickerDialog(c: Context, val aoEscolher: (Any?, Int, Int, Int) -> Unit, val ano: Int, val mes: Int, val dia: Int) { fun show() { aberto.value = this }; companion object { val aberto = mutableStateOf<DatePickerDialog?>(null) } }
class TimePickerDialog(c: Context, val aoEscolher: (Any?, Int, Int) -> Unit, val hora: Int, val minuto: Int, h24: Boolean) { fun show() { aberto.value = this }; companion object { val aberto = mutableStateOf<TimePickerDialog?>(null) } }
