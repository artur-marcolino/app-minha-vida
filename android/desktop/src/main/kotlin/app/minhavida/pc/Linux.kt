package app.minhavida.pc

import com.sun.jna.*
import com.sun.jna.ptr.*
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

/** Só o que o Java não faz sozinho no Linux. */
object Linux {
    @Suppress("FunctionName") private interface Xlib : Library {
        fun XOpenDisplay(nome: String?): Pointer?
        fun XCloseDisplay(d: Pointer): Int
        fun XDefaultRootWindow(d: Pointer): NativeLong
        fun XCreateSimpleWindow(d: Pointer, pai: NativeLong, x: Int, y: Int, l: Int, a: Int, borda: Int, c: NativeLong, f: NativeLong): NativeLong
        fun XSelectInput(d: Pointer, j: NativeLong, mascara: NativeLong): Int
        fun XInternAtom(d: Pointer, nome: String, soSeExiste: Int): NativeLong
        fun XConvertSelection(d: Pointer, sel: NativeLong, tipo: NativeLong, prop: NativeLong, j: NativeLong, hora: NativeLong): Int
        fun XPending(d: Pointer): Int
        fun XNextEvent(d: Pointer, e: Pointer): Int
        fun XDeleteProperty(d: Pointer, j: NativeLong, prop: NativeLong): Int
        fun XGetWindowProperty(d: Pointer, j: NativeLong, prop: NativeLong, de: NativeLong, quanto: NativeLong, apaga: Int, tipo: NativeLong, tipoLido: NativeLongByReference, formato: IntByReference, itens: NativeLongByReference, falta: NativeLongByReference, dado: PointerByReference): Int
        fun XFree(p: Pointer): Int
        fun XGetInputFocus(d: Pointer, j: NativeLongByReference, volta: IntByReference): Int
    }
    private const val LIMITE = 200_000_000; private const val AVISO_DE_COPIA = 31; private const val AVISO_DE_PROPRIEDADE = 28

    /** A janela que recebe o teclado agora: a página devolve para ela ao fechar (o Java não percebe que o perdeu, e a caixa ficaria muda). 0: não deu para saber. */
    fun focoAtual(): Long = runCatching { val x = Native.load("X11", Xlib::class.java); val d = x.XOpenDisplay(null) ?: return 0
        try { val j = NativeLongByReference(); x.XGetInputFocus(d, j, IntByReference()); j.value.toLong() } finally { x.XCloseDisplay(d) } }.getOrDefault(0)

    /**
     * A imagem copiada, lida direto do X. O Java lê no máximo 4 MB de cada pedaço (XSelection.MAX_LENGTH) e joga fora o resto sem dizer;
     * programa em GTK 4 manda até 16 MB de uma vez, e o print de um monitor grande chegava cortado.
     */
    fun imagemCopiada(espera: Long = 8000): BufferedImage? {
        val x = Native.load("X11", Xlib::class.java); val d = x.XOpenDisplay(null) ?: return null
        try {
            val zero = NativeLong(0); val j = x.XCreateSimpleWindow(d, x.XDefaultRootWindow(d), 0, 0, 1, 1, 0, zero, zero); x.XSelectInput(d, j, NativeLong(1L shl 22)) // só mudança de propriedade
            val sel = x.XInternAtom(d, "CLIPBOARD", 0); val prop = x.XInternAtom(d, "MINHA_VIDA_COLAR", 0); val aosPedacos = x.XInternAtom(d, "INCR", 0); val fim = System.currentTimeMillis() + espera; val e = Memory(192)
            fun ate(tipo: Int, vale: () -> Boolean): Boolean { while (System.currentTimeMillis() < fim) { if (x.XPending(d) == 0) { Thread.sleep(3); continue }; x.XNextEvent(d, e); if (e.getInt(0) == tipo && vale()) return true }; return false }
            /** A propriedade inteira, por mais pedaços que ela peça. Devolve o tipo dela. */
            fun le(para: ByteArrayOutputStream): NativeLong? {
                var de = 0L; val t = NativeLongByReference(); val f = IntByReference(); val n = NativeLongByReference(); val falta = NativeLongByReference(); val p = PointerByReference()
                do { if (x.XGetWindowProperty(d, j, prop, NativeLong(de), NativeLong(1L shl 20), 0, zero, t, f, n, falta, p) != 0) return null
                    val q = p.value; if (q != null) { if (f.value == 8) para.write(q.getByteArray(0, n.value.toInt())); x.XFree(q) }; de += 1L shl 20; if (para.size() > LIMITE) return null
                } while (falta.value.toLong() > 0 && t.value != aosPedacos)
                return t.value
            }
            for (tipo in listOf("image/png", "image/jpeg", "image/bmp")) {
                x.XConvertSelection(d, sel, x.XInternAtom(d, tipo, 0), prop, j, zero)
                if (!ate(AVISO_DE_COPIA) { e.getNativeLong(32) == j }) return null; if (e.getNativeLong(56).toLong() == 0L) continue // quem copiou não tem este tipo
                val b = ByteArrayOutputStream(); val veio = le(b) ?: return null
                if (veio == aosPedacos) { b.reset(); while (true) { x.XDeleteProperty(d, j, prop); val antes = b.size(); if (!ate(AVISO_DE_PROPRIEDADE) { e.getNativeLong(40) == prop && e.getInt(56) == 0 } || le(b) == null) return null; if (b.size() == antes) break }; }
                x.XDeleteProperty(d, j, prop); ImageIO.read(ByteArrayInputStream(b.toByteArray()))?.let { return it }
            }
            return null
        } finally { x.XCloseDisplay(d) }
    }
}
