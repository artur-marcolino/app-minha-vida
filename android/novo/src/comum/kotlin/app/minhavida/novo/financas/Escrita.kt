package app.minhavida.novo.financas

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import app.minhavida.novo.base.valoresOcultos
import app.minhavida.nucleo.*
import java.time.LocalDate
import kotlin.math.abs

/* Como a área escreve números, dias e prazos. Análise sai sem centavos (precisão que a conta não tem); extrato, com centavos. */

/** 1234.5 com 2 casas vira "1.234,50". Sem formatador do Java: isto roda a cada quadro enquanto o dedo arrasta. */
internal fun br(v: Double, casas: Int = 0): String {
    var p = 1L; repeat(casas) { p *= 10 }; val n = Math.round(abs(v) * p); val i = (n / p).toString(); val b = StringBuilder(i.length + 8); if (v < 0 && n != 0L) b.append('-')
    for (k in i.indices) { if (k > 0 && (i.length - k) % 3 == 0) b.append('.'); b.append(i[k]) }
    if (casas > 0) b.append(',').append((n % p).toString().padStart(casas, '0'))
    return b.toString()
}
internal const val ESCONDIDO = "•••"
/** Os números da área. oculto = ele pediu para esconder valores: a forma dos gráficos fica, os números não. */
@Immutable internal class Escrita(val oculto: Boolean) {
    /** Sem centavos. */ fun r(v: Double) = if (oculto) ESCONDIDO else br(Math.round(v).toDouble())
    /** Com centavos. */ fun r2(v: Double) = if (oculto) ESCONDIDO else br(v, 2)
    /** Curto: "103 mil", "1,24 mi". */
    fun k(v: Double): String { if (oculto) return ESCONDIDO; val a = abs(v); return if (a >= 999_500) br(v / 1e6, if (a >= 1e7) 1 else 2) + " mi" else if (a >= 9_950) br(v / 1e3) + " mil" else br(Math.round(v / 10) * 10.0) }
}
@Composable internal fun escrita(): Escrita { val o = valoresOcultos(); return remember(o) { Escrita(o) } }

internal fun nomeDoMes(m: String) = MESES[m.substring(5, 7).toInt() - 1]
internal fun mesCurto(m: String) = nomeDoMes(m).take(3)
internal fun String.maiuscula() = replaceFirstChar { it.uppercase(PT) }
/** O mês, com o ano quando não é o de hoje: "março de 2026". */
internal fun mesComAno(m: String, hoje: String) = nomeDoMes(m) + if (m.take(4) != hoje.take(4)) " de ${m.take(4)}" else ""
private val SEM = SEMANA.map { it.take(3) }
/** "hoje", "ontem", "sex, 8", "26 dez". */
internal fun diaPerto(d: String, hoje: String): String { val x = LocalDate.parse(d); val n = diasEntre(hoje, d)
    return when { n == 0 -> "hoje"; n == -1 -> "ontem"; n == 1 -> "amanhã"; n in -6..7 -> "${SEM[x.dow]}, ${x.dayOfMonth}"; else -> "${x.dayOfMonth} ${mesCurto(d)}" + if (n < -330 || n > 330) " ${x.year}" else "" } }
/** "sáb, 9" e "no sábado", para "Acabou no sáb, 9" e "na seg, 11". */
internal fun diaDaSemana(d: String): String { val x = LocalDate.parse(d); return "${SEM[x.dow]}, ${x.dayOfMonth}" }
internal fun noDia(d: String): String = (if (LocalDate.parse(d).dow in listOf(0, 6)) "no " else "na ") + diaDaSemana(d)
internal fun diaCurto(d: String) = "${d.takeLast(2).toInt()} ${mesCurto(d)}"
/** Meses em anos: "9 anos e 8 meses". */
internal fun duracao(m: Double): String { val a = Math.floor(m / 12 + 1e-9).toInt(); val r = Math.round(m - a * 12).toInt(); val aa = if (r == 12) a + 1 else a; val rr = if (r == 12) 0 else r
    return listOf(if (aa > 0) "$aa ${plural(aa, "ano")}" else "", if (rr > 0) "$rr ${plural(rr, "mês", "meses")}" else "").filter { it.isNotEmpty() }.joinToString(" e ").ifEmpty { "agora" } }
/** Daqui a tantos meses: "jan de 2037". */
internal fun quandoChega(m: Double, hoje: String): String { val x = somaMes(hoje.take(7), Math.round(m).toInt()); return "${mesCurto(x)} de ${x.take(4)}" }
/** "8/1", "08/01" ou "08/01/26" digitado: o dia mais perto que já passou. null = não existe ou ainda não chegou. */
internal fun lerDia(t: String, hoje: String): String? {
    val m = Regex("^\\s*([0-9]{1,2})[/. -]([0-9]{1,2})(?:[/. -]([0-9]{2}|[0-9]{4}))?\\s*$").find(t) ?: return null; val (d, mm, a) = m.destructured
    val ano = if (a.isEmpty()) hoje.take(4).toInt() else a.toInt().let { if (it < 100) 2000 + it else it }
    fun em(y: Int) = data("%04d-%02d-%02d".format(y, mm.toInt(), d.toInt()))?.iso
    val x = em(ano) ?: if (a.isEmpty()) em(ano - 1) else null
    return if (x == null) null else if (x <= hoje) x else if (a.isEmpty()) em(ano - 1) else null
}
private val SIGLAS = setOf("PIX", "TED", "DOC", "CDB", "LCI", "LCA", "IOF", "IR", "IA", "TV", "SP", "RJ", "MG", "IPTU", "IPVA", "FGTS", "INSS"); private val LIGA = setOf("DE", "DA", "DO", "DAS", "DOS", "E", "EM", "NO", "NA", "A", "O", "COM", "PARA")
private val PALAVRA_GRITADA = Regex("[\\p{Lu}]+")
/** O banco escreve tudo em maiúsculas; na tela, "MERCADO BOA PRACA" vira "Mercado Boa Praca". Só o que se vê: o dado fica como veio. */
internal fun nomeBonito(s: String): String = if (s.any { it.isLowerCase() } || s.count { it.isLetter() } < 4) s else PALAVRA_GRITADA.replace(s) { m -> val p = m.value; if (p in SIGLAS) p else if (p in LIGA && m.range.first > 0) p.lowercase(PT) else p.take(1) + p.drop(1).lowercase(PT) }
/** A comida que o banco traz tem nome próprio: é o que passou do VR. */
internal fun nomeDaCat(c: String) = if (c == CAT_COMIDA) "Passou do VR" else c
