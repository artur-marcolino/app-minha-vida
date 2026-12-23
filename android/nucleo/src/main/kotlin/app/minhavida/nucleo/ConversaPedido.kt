package app.minhavida.nucleo

private val PORTAO = Regex("^<[^>]+> \\(plugin approval rule\\)$")
/** O pedido do plugin de permissão chega com um nome técnico no lugar do comando; o comando vem depois da primeira linha do motivo. Igual a pedidoLegivel em src/una.js. */
fun pedidoLegivel(comando: String, motivo: String): Pair<String, String> {
    if (!PORTAO.matches(comando.trim())) return comando to motivo
    return motivo.substringAfter('\n', "").trim() to motivo.substringBefore('\n').trim()
}
