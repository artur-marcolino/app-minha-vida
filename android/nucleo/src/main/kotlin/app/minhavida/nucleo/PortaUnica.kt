package app.minhavida.nucleo

import kotlinx.serialization.json.JsonObject

/* A caixa única: o que o servidor responde (src/porta.js) e o que a linha em cima da caixa diz. Contrato: docs/nativo/PORTA.md. */

const val ASSUNTO_NOVO = "novo"
data class Assunto(val id: String, val titulo: String)
/** Uma fala que entrou pela caixa. conversa nula = o servidor ainda não sabe de qual assunto é (duvida). */
data class FalaDaPorta(val fala: String, val estado: String, val texto: String, val conversa: Assunto?, val nova: Boolean, val run: String, val opcoes: List<Assunto>, val por: String, val vaiPara: Assunto?, val em: Long) {
    val duvida get() = estado == "duvida"; val espera get() = estado == "espera"
}
private fun assunto(o: JsonObject?) = o?.txt("id")?.takeIf { it.isNotEmpty() }?.let { Assunto(it, o.txt("titulo").ifEmpty { "Conversa" }) }
fun falaDaPorta(o: JsonObject): FalaDaPorta? {
    val fala = o.txt("fala"); val c = o["conversa"].obj(); val estado = o.txt("estado"); if (fala.isEmpty() || estado != "duvida" && assunto(c) == null) return null
    return FalaDaPorta(fala, estado, o.txt("texto"), if (estado == "duvida") null else assunto(c), c?.sim("nova") == true, o.txt("run_id"), o["opcoes"].lista().orEmpty().mapNotNull { assunto(it.obj()) }, o.txt("por"), assunto(o["vai_para"].obj()), o.longo("em"))
}

private fun corta(t: String, n: Int): String { val x = t.replace(Regex("\\s+"), " ").trim(); return if (x.length <= n) x else x.take(n - 1).trimEnd() + "…" }
/** O texto da linha. Nulo = nada a dizer: sem carteiro, a mensagem foi para onde sempre iria. */
fun linhaDaPorta(f: FalaDaPorta?): String? = when {
    f == null -> null
    f.duvida -> "De qual assunto é “${corta(f.texto, 24)}”?"
    f.espera -> "Vai para ${corta(f.vaiPara?.titulo ?: "outro assunto", 28)} quando ela terminar"
    f.por == "reserva" -> null
    f.nova -> "Comecei um assunto novo"
    else -> "Levei para ${corta(f.conversa!!.titulo, 32)}"
}
/** Os lugares que a folha oferece: primeiro os que o carteiro achou parecidos, depois o assunto novo, depois as outras conversas dele. Nunca o lugar onde ela já está, nunca duas vezes o mesmo. */
fun lugaresDaFala(f: FalaDaPorta, conversas: List<Assunto>, max: Int = 10): List<Assunto> {
    val novo = Assunto(ASSUNTO_NOVO, "Assunto novo"); val jaNova = !f.duvida && f.nova
    return (f.opcoes.filter { it.id != ASSUNTO_NOVO } + listOf(novo).filter { !jaNova } + conversas).distinctBy { it.id }.filter { it.id != f.conversa?.id }.take(max)
}

/** Quando pedir ao carteiro que olhe antes do envio: o texto parou de mudar, já diz alguma coisa e não passou do limite de olhadas desta fala. Cada olhada gasta um pouco do plano. */
class Olhadas(private val max: Int = 4) {
    private var n = 0; private var ultimo = ""
    fun deve(texto: String): Boolean { val t = texto.trim(); if (t.isEmpty()) { n = 0; ultimo = ""; return false }; if (t.length < 6 || t == ultimo || n >= max) return false; n++; ultimo = t; return true }
}
