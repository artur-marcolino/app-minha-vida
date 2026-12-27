package app.minhavida.pc

import java.awt.GraphicsEnvironment
import java.awt.Toolkit
import kotlin.math.max
import kotlin.math.min

/** Um retângulo na área de trabalho, já na escala do sistema. */
data class Lugar(val x: Int, val y: Int, val l: Int, val a: Int) {
    fun emComum(o: Lugar) = max(0, min(x + l, o.x + o.l) - max(x, o.x)).toLong() * max(0, min(y + a, o.y + o.a) - max(y, o.y))
    fun noMeio(l: Int, a: Int) = min(l, this.l).let { w -> min(a, this.a).let { h -> Lugar(x + (this.l - w) / 2, y + (this.a - h) / 2, w, h) } }
}
/** Onde a janela abre: no lugar de antes, ou inteira dentro do monitor que existe agora. telas[0] é o principal. null = o sistema escolhe. */
fun ondeAbrir(salvo: Lugar?, telas: List<Lugar>): Lugar? {
    if (salvo == null || telas.isEmpty()) return null
    val t = telas.maxBy { it.emComum(salvo) }; if (t.emComum(salvo) == 0L) return telas[0].noMeio(salvo.l, salvo.a)
    val l = min(salvo.l, t.l); val a = min(salvo.a, t.a); return Lugar(salvo.x.coerceIn(t.x, t.x + t.l - l), salvo.y.coerceIn(t.y, t.y + t.a - a), l, a)
}
/** Maximizada, o que vale guardar é o monitor em que ela está: o tamanho de antes, trazido para ele. */
fun lugarParaGuardar(agora: Lugar, antes: Lugar?, maximizada: Boolean, telas: List<Lugar>): Lugar {
    if (!maximizada || telas.isEmpty()) return if (maximizada) antes ?: agora else agora
    val t = telas.maxBy { it.emComum(agora) }; return if (antes != null && telas.maxBy { it.emComum(antes) } == t && t.emComum(antes) > 0) antes else t.noMeio(antes?.l ?: 1366, antes?.a ?: 820)
}
/** Os monitores ligados, sem a barra do sistema, com o principal na frente. */
fun telasLigadas(): List<Lugar> = runCatching {
    val g = GraphicsEnvironment.getLocalGraphicsEnvironment(); val p = g.defaultScreenDevice
    (listOf(p) + g.screenDevices.filter { it != p }).map { d -> val c = d.defaultConfiguration; val b = c.bounds; val i = Toolkit.getDefaultToolkit().getScreenInsets(c); Lugar(b.x + i.left, b.y + i.top, b.width - i.left - i.right, b.height - i.top - i.bottom) }
}.getOrDefault(emptyList())
