package app.minhavida.nucleo

/*
 * Dia útil no Brasil, sem internet: segunda a sexta, fora feriado nacional. O servidor tem a mesma conta (src/shared/diasuteis.ts).
 * Carnaval (segunda e terça) e Corpus Christi entram, como no calendário dos bancos; a Quarta-feira de Cinzas é dia útil, e 31/12 também.
 */
/** Domingo de Páscoa no calendário gregoriano (Meeus). */
fun pascoa(ano: Int): String {
    val a = ano % 19; val b = ano / 100; val c = ano % 100; val h = (19 * a + b - b / 4 - (8 * b + 13) / 25 + 15) % 30
    val l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7; val n = h + l - 7 * ((a + 11 * h + 22 * l) / 451) + 114
    return "%04d-%02d-%02d".format(ano, n / 31, n % 31 + 1)
}
private val FIXOS = listOf("01-01", "04-21", "05-01", "09-07", "10-12", "11-02", "11-15", "12-25")
/** Em ordem. 20/11 só é nacional desde 2024 (Lei 14.759). */
fun feriadosNacionais(ano: Int): List<String> {
    val p = pascoa(ano)
    return ((FIXOS + if (ano >= 2024) listOf("11-20") else emptyList()).map { "%04d-%s".format(ano, it) } + listOf(-48, -47, -2, 60).map { somaDias(p, it) }).sorted()
}
fun ehDiaUtil(d: String): Boolean = dowDe(d) in 1..5 && d !in feriadosNacionais(d.take(4).toInt())
/** m = AAAA-MM */
fun ultimoDiaUtil(m: String): String { var d = diaNoMes(m, 31); while (!ehDiaUtil(d)) d = somaDias(d, -1); return d }
