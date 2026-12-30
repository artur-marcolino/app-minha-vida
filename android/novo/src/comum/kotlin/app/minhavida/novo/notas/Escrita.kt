package app.minhavida.novo.notas

import androidx.compose.foundation.text.input.*
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import app.minhavida.nucleo.cursorDepois

/*
 * Quem liga o teclado ao texto da nota. O campo guarda as letras; o Corpo guarda o que cada linha é. Cada tecla passa por entra(), que decide como fica (Corpo.digitar)
 * e só mexe no campo quando a regra muda o texto: assim o corretor, a palavra em andamento e o ditado do teclado seguem como em qualquer campo.
 * Desfazer é daqui, e não do campo, porque uma tecla também muda o tipo da linha.
 */
@Stable internal class Escrita(inicio: Corpo, private val agora: () -> Long = System::currentTimeMillis) {
    var corpo by mutableStateOf(inicio); private set
    val campo = TextFieldState(inicio.texto, TextRange(0))
    val sel get() = campo.selection
    /** Desenho leve (linhas juntas num parágrafo só), porque o campo refaz o texto inteiro a cada letra. Decidido ao abrir; crescendo enquanto ele escreve, só muda bem depois: trocar no meio mexeria na altura de tudo. */
    private var abriuLonga = inicio.linhas.size > 120 || inicio.texto.length > 6000
    val longa get() = abriuLonga || corpo.linhas.size > 250 || corpo.texto.length > 14000
    /** Mudou alguma coisa, por tecla ou por botão: hora de guardar. */
    var aoMudar: () -> Unit = {}

    /* ---------- desfazer ---------- */
    private class Foto(val c: Corpo, val s: TextRange)
    private val tras = ArrayDeque<Foto>(); private val frente = ArrayDeque<Foto>(); var podeVoltar by mutableStateOf(false); private set; var podeIr by mutableStateOf(false); private set
    private var ultima = 0L; private var comeco = 0L; private var jeito = ""
    /** Guarda como estava. Letras seguidas são um passo só: parou, mudou de jeito ou passou de 3 segundos, começa outro. */
    private fun marca(como: String, s: TextRange) { val t = agora(); if (como.isEmpty() || como != jeito || t - ultima > 700 || t - comeco > 3000) { tras.addLast(Foto(corpo, s)); if (tras.size > 200) tras.removeFirst(); comeco = t }; ultima = t; jeito = como; frente.clear(); podeVoltar = true; podeIr = false }
    fun desfaz() = anda(tras, frente); fun refaz() = anda(frente, tras)
    private fun anda(de: ArrayDeque<Foto>, para: ArrayDeque<Foto>) { val f = de.removeLastOrNull() ?: return; para.addLast(Foto(corpo, sel)); poe(f.c, f.s); jeito = ""; forte = null; solto = null; podeVoltar = tras.isNotEmpty(); podeIr = frente.isNotEmpty(); aoMudar() }
    private fun poe(c: Corpo, s: TextRange) { corpo = c; campo.edit { if (asCharSequence().toString() != c.texto) { val (a, b, x) = diferenca(asCharSequence(), c.texto); replace(a, b, x) }; selection = TextRange(s.start.coerceIn(0, length), s.end.coerceIn(0, length)) } }

    /* ---------- cada tecla ---------- */
    /** Negrito ligado (ou desligado) para a próxima letra; nulo segue o texto em volta. */
    var forte by mutableStateOf<Boolean?>(null); private set
    private var solto: Estilo? = null
    /** O último texto lido da área de transferência, e o que ele copiou daqui (como se lê e em markdown): colar de volta devolve a formatação. */
    var lido: String? = null; var copiado: Pair<String, String>? = null; /** o último trecho apagado de uma vez: o recortar apaga antes de avisar a área de transferência */ var recorte: Pair<String, String>? = null
    /** O trecho marcado por último: copiar desmarca antes de a área de transferência avisar. */
    var marcado: Pair<Corpo, TextRange>? = null; private set
    /** Onde ele tocou por último, no campo; vezes seguidas. O campo às vezes erra a linha do toque: a que vale é a do dedo. */
    var toque: Offset? = null; var vezes = 0
    var layout: () -> TextLayoutResult? = { null }; var traco: Traco? = null

    val entra = InputTransformation { entrou() }
    private fun TextFieldBuffer.entrou() {
        val depois = asCharSequence().toString(); var c = corpo; val era = originalText.toString()
        if (c.texto != era) c = lerCorpo(c.md()).takeIf { it.texto == era } ?: Corpo(era, era.split('\n').mapIndexed { i, x -> c.linhas.getOrNull(i)?.takeIf { (it.tipo == Tipo.OBJ) == (x == OBJETO.toString()) } ?: Linha() })
        if (depois == era) { if (!originalSelection.collapsed) marcado = c to originalSelection; if (selection != originalSelection) { forte = null; solto = null; xis = null; jeito = ""; toqueCerto()?.let { selection = it } }; return }
        toque = null; xis = null
        val (a, b, novo) = if (changes.changeCount == 1) { val o = changes.getOriginalRange(0); val r = changes.getRange(0); diferenca(era.substring(o.min, o.max), depois.substring(r.min, r.max)).let { Triple(it.first + o.min, it.second + o.min, it.third) } } else diferenca(era, depois)
        val cur = if (originalSelection.collapsed) originalSelection.start else -1; val dele = copiado?.takeIf { it.first == novo && novo.length > 1 }; val colou = novo.length > 1 && novo == lido
        marca(if (novo == "\n" || novo.length > 24 || colou) "" else if (novo.isEmpty()) "apaga" else "escreve", originalSelection)
        if (b - a > 1 && novo.isEmpty()) recorte = c.texto.substring(a, b) to c.mdDe(a, b)
        val p = if (dele != null) c.colar(a, b, lerCorpo(dele.second)) else c.digitar(a, b, novo, cur, forte, colou, solto)
        corpo = p.corpo; solto = p.solto; if (novo.isNotEmpty()) forte = null
        if (p.corpo.texto != depois) { val (x, y, s) = diferenca(depois, p.corpo.texto); replace(x, y, s); selection = TextRange(p.cursor) }
        aoMudar()
    }
    /** A seleção que o toque quis, quando o campo escolheu a linha vizinha, ou a palavra veio com a quebra junto. */
    private fun TextFieldBuffer.toqueCerto(): TextRange? { val t = toque ?: return null; val r = layout() ?: return null; val m = traco ?: return null; if (m.corpo !== corpo) return null; val k = m.linhaEm(r, t.y); val c = corpo; val i = c.ini(k); val f = c.fim(k)
        if (vezes == 3) return TextRange(i, f); if (selection.collapsed) return if (selection.start in i..f) null else TextRange(if (selection.start < i) i else f)
        return if (vezes == 2 && selection.max > f && selection.min in i..f) TextRange(selection.min, f) else null }

    /* ---------- pelos botões ---------- */
    fun muda(c: Corpo, cursor: Int? = null) { if (c == corpo) return; marca("", sel); poe(c, cursor?.let { TextRange(it) } ?: sel); aoMudar() }
    val linha get() = corpo.linhaDe(sel.end.coerceIn(0, corpo.texto.length)); val tipo get() = corpo.linhas[linha].tipo; val nivel get() = corpo.linhas[linha].nivel
    fun formata(t: Tipo) = muda(corpo.formatar(sel.min, sel.max, t))
    fun recua(d: Int): Boolean { if (corpo.linhas[linha].tipo !in COM_RECUO) return false; corpo.recuar(sel.min, sel.max, d)?.let { muda(it) }; return true }
    val emNegrito get() = forte ?: corpo.tem(sel.min, sel.max, Estilo.NEGRITO)
    fun negrito() = estilo(Estilo.NEGRITO)
    fun estilo(e: Estilo) { val s = sel; if (s.collapsed) { if (e == Estilo.NEGRITO) forte = !emNegrito } else muda(corpo.estilo(s.min, s.max, e, !corpo.tem(s.min, s.max, e))) }
    fun marcaCaixa(i: Int) { if (corpo.linhas.getOrNull(i)?.tipo == Tipo.CX) muda(corpo.marcar(i)) }
    fun poeObjeto(cru: String): Int { val p = corpo.inserir(sel.end.coerceIn(0, corpo.texto.length), cru); muda(p.corpo, p.cursor); return p.corpo.linhaDe(p.cursor) - 1 }
    fun trocaObjeto(i: Int, md: String) { val c = corpo.trocarObjeto(i, md); muda(c, c.ini(i.coerceAtMost(c.linhas.size - 1))) }
    /** Troca [a, b) por um link com este texto. */
    fun poeLink(a: Int, b: Int, texto: String, url: String) { val c = corpo.trocar(a, b, texto); muda(c.estilo(a, a + texto.length, Estilo.LINK, true, url), a + texto.length) }
    fun tiraLink(m: Marca) = muda(corpo.com(marcas = corpo.marcas - m).let { c -> c.mudaLinha(c.linhaDe(m.ini)) { it } })
    /** O markdown de um texto que saiu desta nota (copiado ou recortado agora). Nulo: não saiu daqui. */
    fun mdDoCopiado(t: String): String? { val de = { c: Corpo, s: TextRange -> if (!s.collapsed && s.max <= c.texto.length && c.texto.substring(s.min, s.max) == t) c.mdDe(s.min, s.max) else null }; return de(corpo, sel) ?: marcado?.let { de(it.first, it.second) } ?: recorte?.takeIf { it.first == t }?.second }
    /** Guarda o que foi copiado e devolve como ele se lê, sem a marca invisível das imagens. */
    fun copiou(t: String): String { val md = mdDoCopiado(t); val limpo = t.replace("$OBJETO\n", "").replace(OBJETO.toString(), ""); copiado = md?.let { limpo to it }; return limpo }
    fun insere(texto: String) { val p = corpo.digitar(sel.min, sel.max, texto, if (sel.collapsed) sel.start else -1, forte, true); muda(p.corpo, p.cursor) }
    fun seleciona(s: TextRange) { campo.edit { selection = s }; forte = null; solto = null; jeito = "" }
    fun noFim() = seleciona(TextRange(corpo.texto.length))
    /** Apagar no começo da nota não muda letra nenhuma, mas tira a marca da primeira linha. */
    fun apagaNoComeco(): Boolean { val l = corpo.linhas[0]; if (sel != TextRange(0) || (l.tipo == Tipo.P || l.tipo == Tipo.OBJ)) return false; muda(corpo.mudaLinha(0) { if (it.nivel > 0) it.copy(nivel = it.nivel - 1) else Linha() }); return true }

    /** Outro texto entrou por baixo (mudou em outro aparelho, a proposta foi aceita). O cursor fica onde estava no texto. guarda: dá para desfazer. */
    fun adota(c: Corpo, guarda: Boolean = false) { if (c == corpo) return; val p = { x: Int -> cursorDepois(corpo.texto, c.texto, x) }; val s = TextRange(p(sel.start), p(sel.end)); if (guarda) marca("", sel) else { tras.clear(); frente.clear(); podeVoltar = false; podeIr = false }; poe(c, s); jeito = "" }

    /* ---------- setas, Home e End: o campo não sabe pular os vãos que o desenho põe entre as linhas ---------- */
    private var xis: Float? = null
    /** v: linhas para baixo (ou para cima). ponta: -1 começo da linha da tela, 1 fim. */
    fun tecla(v: Int, ponta: Int, estica: Boolean): Boolean { val r = layout() ?: return false; val m = traco ?: return false; if (m.corpo !== corpo) return false; val p = sel.end; val o = m.saidaDe(p); var l = r.getLineForOffset(o)
        val para = if (ponta != 0) { val k = m.linhaDaTela(r, l); (if (ponta < 0) m.texto(r.getLineStart(l), k) else m.texto(r.getLineEnd(l, true), k)) } else { val x = xis ?: r.getHorizontalPosition(o, true).also { xis = it }; var falta = kotlin.math.abs(v); val d = if (v > 0) 1 else -1; var alvo = -1; while (falta > 0) { l += d; if (l !in 0 until r.lineCount) break; if (m.vao(r.getLineStart(l))) continue; alvo = l; falta-- }
            if (alvo < 0) (if (d > 0) corpo.texto.length else 0) else m.texto(r.getOffsetForPosition(Offset(x, (r.getLineTop(alvo) + r.getLineBottom(alvo)) / 2)), m.linhaDaTela(r, alvo)) }
        val guarda = xis; seleciona(if (estica) TextRange(sel.start, para) else TextRange(para)); xis = if (ponta == 0) guarda else null; return true }
}

/** Onde cada linha da nota caiu no texto que o campo desenha, que tem marcas invisíveis a mais. */
internal class Traco(val corpo: Corpo, private val saida: IntArray, private val vaos: Set<Int>) {
    fun inicio(k: Int) = saida[k]; fun fim(k: Int) = saida[k] + corpo.fim(k) - corpo.ini(k)
    fun saidaDe(p: Int): Int { val k = corpo.linhaDe(p); return saida[k] + p - corpo.ini(k) }
    fun vao(o: Int) = o in vaos
    fun linhaDe(o: Int): Int { val k = saida.binarySearch(o); return if (k >= 0) k else (-k - 2).coerceAtLeast(0).let { q -> if (q + 1 < saida.size && o > fim(q) && o == saida[q + 1] - 1) q + 1 else q } }
    fun linhaDaTela(r: TextLayoutResult, l: Int) = linhaDe(r.getLineStart(l))
    fun texto(o: Int, k: Int) = corpo.ini(k) + (o - saida[k]).coerceIn(0, corpo.fim(k) - corpo.ini(k))
    fun topo(r: TextLayoutResult, k: Int) = r.getLineTop(r.getLineForOffset(saida[k])); fun fundo(r: TextLayoutResult, k: Int) = r.getLineBottom(r.getLineForOffset(fim(k)))
    /** A linha da nota que está nesta altura; num vão, a de cima. */
    fun linhaEm(r: TextLayoutResult, y: Float): Int { var a = 0; var b = saida.size - 1; while (a < b) { val m = (a + b + 1) / 2; if (topo(r, m) <= y) a = m else b = m - 1 }; return a }
}
