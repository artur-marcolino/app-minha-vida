package app.minhavida.nucleo

import java.text.Normalizer
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale

val PT: Locale = Locale.forLanguageTag("pt-BR")
val MESES = listOf("janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho", "agosto", "setembro", "outubro", "novembro", "dezembro")
/** Domingo primeiro, como no app web (0 a 6). */
val SEMANA = listOf("domingo", "segunda", "terça", "quarta", "quinta", "sexta", "sábado")

/** Datas dos itens são texto AAAA-MM-DD. Texto inválido vira null. */
fun data(s: String?): LocalDate? = s?.takeIf { it.length == 10 }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
fun hoje(): LocalDate = LocalDate.now()
fun horaAgora(): String = LocalTime.now().let { "%02d:%02d".format(it.hour, it.minute) }
val LocalDate.iso: String get() = toString()
val LocalDate.mes: String get() = toString().take(7)
/** 0 = domingo. */
val LocalDate.dow: Int get() = dayOfWeek.value % 7
fun diasAte(d: LocalDate, hoje: LocalDate = hoje()): Int = ChronoUnit.DAYS.between(hoje, d).toInt()
fun diaDe(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()

/** "22 dez" */
fun curta(d: LocalDate): String = "${d.dayOfMonth} ${MESES[d.monthValue - 1].take(3)}"
/** "hoje", "amanhã", "ontem" ou "22 dez" */
fun relativa(d: LocalDate, hoje: LocalDate = hoje()): String = when (diasAte(d, hoje)) { 0 -> "hoje"; 1 -> "amanhã"; -1 -> "ontem"; else -> curta(d) }
/** "terça, 22 de dezembro" */
fun longa(d: LocalDate): String = "${SEMANA[d.dow]}, ${d.dayOfMonth} de ${MESES[d.monthValue - 1]}"
fun nomeMes(m: YearMonth): String = "${MESES[m.monthValue - 1]} ${m.year}"
fun ultimoDia(m: YearMonth): Int = m.lengthOfMonth()

fun reais(v: Double): String = NumberFormat.getCurrencyInstance(PT).format(v)

private val ACENTOS = Regex("[\\u0300-\\u036f]")
/** Minúsculas e sem acento, para buscar e comparar. */
fun norm(s: String): String = Normalizer.normalize(s.lowercase(PT), Normalizer.Form.NFD).replace(ACENTOS, "")
fun plural(n: Int, um: String, varios: String = um + "s"): String = if (n == 1) um else varios
