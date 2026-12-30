package app.minhavida.nucleo

import kotlinx.serialization.json.*
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** O robô do app é o do elenco aprovado: cada combinação, escrita como o original a escreve, tem de sair igual. Respostas: tools/paridade-robos.mjs. */
class RoboTest {
    private val o = lerJson(javaClass.getResource("/paridade/robos.json")!!.readText()).obj()!!
    private fun hex(c: Long) = "#%06X".format(c and 0xFFFFFF)

    private fun svg(l: List<Peca>, corpo: String, quadro: Int?): String = l.joinToString("") { p -> when (p) {
        is Blocos -> "<path d=\"" + (0 until p.r.size / 4).joinToString("") { i -> val (x, y, w, h) = p.r.slice(i * 4 until i * 4 + 4); "M${n(x)} ${n(y)}h${n(w)}v${n(h)}h${n(-w)}z" } + "\" fill=\"${cor(p.cor, corpo)}\"/>"
        is Traco -> "<path d=\"${p.d}\" fill=\"none\" stroke=\"${cor(p.cor, corpo)}\" stroke-width=\"${n(p.largura)}\" stroke-linecap=\"square\"/>"
        is Quadros -> if (quadro != null) svg(p.q[quadro % p.q.size], corpo, quadro) else "<g class=\"q q${p.q.size} ${if (p.fim) "fim" else ""}\" style=\"--ms:${p.ms}ms\">" + p.q.withIndex().joinToString("") { (i, f) -> "<g class=\"i$i\">${svg(f, corpo, null)}</g>" } + "</g>"
        is Pisca -> if (quadro != null) svg(p.aberto, corpo, quadro) else "<g class=\"q qb\"><g class=\"i0\">${svg(p.aberto, corpo, null)}</g><g class=\"i1\">${svg(p.fechado, corpo, null)}</g></g>"
        is Grupo -> (if (p.fraco) "<g class=\"fraco\">" else if (p.flutua) "<g class=\"${if (p.sobe && quadro == null) "sobe" else ""}\" transform=\"translate(0 -1)\">" else "<g transform=\"translate(${p.dx} ${p.dy})\">") + svg(p.pecas, corpo, quadro) + "</g>"
    } }
    private fun cor(k: Char, corpo: String) = when (k) { '#' -> corpo; 'o' -> hex(Robo.TINTA); '+' -> "var(--rt)"; 'r' -> "var(--ac)"; 'w' -> "var(--on)"; 'b' -> "var(--bg)"; else -> error(k.toString()) }
    private fun soma(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }.take(20)
    private fun desenha(k: String): String { val (tipo, of, cor, pe, est, ac, qd) = k.split('|'); val c = Robo.CORES[cor]?.let(::hex) ?: "F"
        return svg(when (tipo) { "a" -> Robo.agente(of, pe, est, ac); "m" -> Robo.mini(of, pe, est); "o" -> Robo.agente(of, pe, "quieto", fraco = true); else -> Robo.silhueta(of) }.pecas, c, qd.toIntOrNull()) }
    private operator fun <T> List<T>.component6() = this[5]; private operator fun <T> List<T>.component7() = this[6]

    @Test fun algunsPorExtenso() { val l = o["inteiro"].obj()!!; assertEquals(4, l.size); for ((k, v) in l) assertEquals(v.jsonPrimitive.content, desenha(k), k) }
    @Test fun todasAsCombinacoesIguaisAsDoElencoAprovado() {
        val l = o["casos"].obj()!!; assertTrue(l.size >= 2056, "${l.size}"); val erradas = l.filter { (k, v) -> soma(desenha(k)) != v.jsonPrimitive.content }.keys
        assertEquals(emptyList(), erradas.take(12), "${erradas.size} de ${l.size}")
    }
    @Test fun coresOficiosENascimento() {
        assertEquals(o["hex"].obj()!!.map { (k, v) -> k to v.jsonPrimitive.content }, Robo.CORES.map { (k, v) -> k to hex(v) }); assertEquals(o.txt("tinta"), hex(Robo.TINTA))
        for (x in o["oficios"].lista()!!) { val (t, p, of) = x.jsonArray.map { it.jsonPrimitive.content }; assertEquals(of, Robo.oficioDe(t, p), "$t | $p") }
        for (x in o["cores"].lista()!!) { val (id, c) = x.jsonArray.map { it.jsonPrimitive.content }; assertEquals(c, Robo.corDoId(id), id) }
    }
}
