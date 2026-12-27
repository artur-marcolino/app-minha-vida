package app.minhavida.novo.chat

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextLayoutResult
import kotlinx.coroutines.flow.first

/**
 * A resposta que chega palavra por palavra (ESPEC.md, Movimento): cada uma leva 220 ms para aparecer, uma a cada 34 ms, com respiro no fim da frase e do
 * parágrafo. A rede entrega aos trancos; aqui o ritmo é outro: se o texto se acumula, as palavras vêm mais depressa, até alcançar.
 * Custo: nada se mede nem se compõe de novo a cada palavra. O parágrafo já está pronto e só o que falta fica coberto pela cor do fundo.
 */
@Stable internal class Chegada {
    private class Palavra(val item: Int, val de: Int, val ate: Int, val t0: Long)
    private var turno = -1; private var alvo: List<Item> = emptyList(); private var viva = false
    private var letra = 0; private var proxima = 0L; private val novas = ArrayDeque<Palavra>()
    /** Quantas linhas da resposta mais nova já podem aparecer. */
    var ate by mutableIntStateOf(TUDO); private set
    private var quadro by mutableLongStateOf(0L); private var andando by mutableStateOf(false)
    /** Sobe quando uma resposta acabou de chegar inteira na tela. */
    var terminou by mutableIntStateOf(0); private set
    /** Com movimento reduzido, ou no computador do teste: tudo de uma vez. */
    var direto = false

    private fun tamanho(x: Item) = if (x is Fala) Escritos.de(x.texto).corrido.length else 0
    /** Chame a cada mudança da resposta mais nova, antes de mostrar. */
    fun mudou(m: Montado) {
        if (direto) { if (viva && !m.viva && m.turno == turno) terminou++; turno = m.turno; viva = m.viva; ate = TUDO; return }
        if (m.viva && m.turno != turno) { // resposta nova: do zero. Reaberta no meio: o que já existia aparece inteiro
            turno = m.turno; novas.clear(); proxima = 0; val texto = m.ultimos.sumOf { tamanho(it) }
            if (texto < 60) { ate = 1; letra = 0 } else { ate = m.ultimos.size; letra = tamanho(m.ultimos.last()) }
        } else if (!m.viva && m.turno != turno) { turno = -1; ate = TUDO; alvo = emptyList(); viva = false; return }
        alvo = m.ultimos; viva = m.viva
        if (ate == TUDO) return
        ate = ate.coerceIn(1, maxOf(1, alvo.size)); letra = letra.coerceAtMost(alvo.getOrNull(ate - 1)?.let(::tamanho) ?: 0)
        if (falta()) andando = true else if (!viva) acabou()
    }
    private fun falta() = novas.isNotEmpty() || ate < alvo.size || letra < (alvo.lastOrNull()?.let(::tamanho) ?: 0)
    private fun acabou() { andando = false; ate = TUDO; turno = -1; novas.clear(); terminou++ }

    /** Uma corrotina da tela, enquanto ela vive. Sem nada para chegar, dorme. */
    suspend fun andar() { while (true) { if (!andando) snapshotFlow { andando }.first { it }; withFrameNanos { passo(it) } } }
    private fun passo(t: Long) {
        while (novas.isNotEmpty() && t - novas.first().t0 > SURGE) novas.removeFirst()
        if (proxima == 0L || t - proxima > 400_000_000L) proxima = t
        while (proxima <= t) {
            val x = alvo.getOrNull(ate - 1) ?: break; val tam = tamanho(x)
            if (letra >= tam) { if (ate >= alvo.size) break; ate++; letra = 0; if (tam > 0) proxima += 60_000_000L; continue }
            val s = Escritos.de((x as Fala).texto).corrido; var i = letra; while (i < tam && !s[i].isWhitespace()) i++; val fim = s.getOrElse(i - 1) { ' ' }; var quebra = false; while (i < tam && s[i].isWhitespace()) { if (s[i] == '\n') quebra = true; i++ }
            novas += Palavra(ate - 1, letra, i, proxima); letra = i
            val sobra = (tam - letra) / 6 + (if (ate < alvo.size) alvo.subList(ate, alvo.size).sumOf { tamanho(it) } / 6 else 0)
            val calma = sobra < 14; val base = if (quebra && calma) 130f else if ((fim == '.' || fim == '!' || fim == '?' || fim == ':') && calma) 90f else 34f
            proxima += (minOf(base, 1100f / maxOf(1, sobra)).coerceAtLeast(3f) * 1_000_000).toLong()
        }
        quadro = t
        if (!falta()) { andando = false; if (!viva) acabou() }
    }

    fun de(item: Item): De? = if (ate == TUDO) null else De(item.k.substringAfter(':').toInt())
    /** A mesma chegada, vista de uma linha. */
    @Stable inner class De(val n: Int) {
        override fun equals(other: Any?) = other is De && other.n == n
        override fun hashCode() = n
        private val ateOnde get() = if (n < ate - 1) TUDO else if (n > ate - 1) 0 else letra
        private fun quanto(p: Palavra) = ((quadro - p.t0).toFloat() / SURGE).coerceIn(0f, 1f).let { 1 - (1 - it) * (1 - it) }
        /** Cobre, neste texto, o que ainda não chegou e o que está chegando. */
        fun DrawScope.cobre(l: TextLayoutResult, de: Int, tam: Int, fundo: Color) {
            quadro; val m = 4.dp(this); val fim = ateOnde
            for (p in novas) if (p.item == n && p.ate > de && p.de < de + tam) {
                val a = (p.de - de).coerceIn(0, tam); val b = (p.ate - de).coerceIn(0, tam); if (b <= a) continue
                val falta = 1 - quanto(p); if (falta <= 0f) continue
                val la = l.getLineForOffset(a); val lb = l.getLineForOffset(b - 1)
                for (x in la..lb) { val e = if (x == la) l.getHorizontalPosition(a, true) else 0f; val d = if (x == lb) l.getBoundingBox(b - 1).right else size.width; drawRect(fundo, Offset(e, l.getLineTop(x)), Size(maxOf(0f, d - e), l.getLineBottom(x) - l.getLineTop(x)), falta) }
            }
            if (fim >= de + tam) return
            val a = (fim - de).coerceIn(0, tam); val li = l.getLineForOffset(a); val e = if (a == 0) -m else l.getHorizontalPosition(a, true); val base = l.getLineBottom(li)
            drawRect(fundo, Offset(e, l.getLineTop(li)), Size(size.width - e + m, base - l.getLineTop(li)))
            if (base < size.height) drawRect(fundo, Offset(-m, base), Size(size.width + 2 * m, size.height - base))
        }
        /** Quanto aparece do que entra inteiro (tabela, código, ponto da lista). */
        fun inteiro(de: Int): Float { quadro; val p = novas.find { it.item == n && de >= it.de && de < it.ate }; return if (p != null) quanto(p) else if (ateOnde > de) 1f else 0f }
    }
    private fun Int.dp(s: DrawScope) = this * s.density
    companion object { const val TUDO = Int.MAX_VALUE; private const val SURGE = 220_000_000L }
}
/** Para o que não se desenha palavra por palavra. */
internal fun Modifier.chegaInteiro(c: Chegada.De?, de: Int): Modifier = if (c == null) this else drawWithContent { val a = c.inteiro(de); if (a >= 1f) drawContent() else if (a > 0f) { drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(Offset.Zero, size), androidx.compose.ui.graphics.Paint().apply { alpha = a }); drawContent(); drawContext.canvas.restore() } }
