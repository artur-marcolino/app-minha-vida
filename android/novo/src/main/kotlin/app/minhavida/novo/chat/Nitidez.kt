package app.minhavida.novo.chat

import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** Lê só o pedaço da imagem que está à vista, na nitidez que a tela pede: uma prancha de 2000 x 9500 nunca é aberta inteira. O par do computador: NitidezPc.kt. */
internal class Nitidez private constructor(private val d: BitmapRegionDecoder) {
    val larg get() = d.width; val alt get() = d.height; private val um = Mutex(); private var fechada = false
    /** Em pontos da imagem. amostra: 1, 2, 4... um ponto a cada tantos. Nulo: não deu, e fica a imagem de baixo. */
    suspend fun pedaco(x: Int, y: Int, x2: Int, y2: Int, amostra: Int): ImageBitmap? = withContext(Dispatchers.IO) { um.withLock { if (fechada) null else runCatching { d.decodeRegion(Rect(x, y, x2, y2), BitmapFactory.Options().apply { inSampleSize = amostra })?.asImageBitmap() }.getOrNull() } }
    suspend fun fecha() = withContext(Dispatchers.IO) { um.withLock { if (!fechada) { fechada = true; d.recycle() } } }
    companion object {
        /** Nulo: o Android não lê este formato por pedaços, ou a foto está deitada no arquivo e só a imagem de baixo sabe virá-la. */
        suspend fun abre(f: File): Nitidez? = withContext(Dispatchers.IO) { runCatching { val e = android.media.ExifInterface(f.path).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1); if (e > 1) null else @Suppress("DEPRECATION") Nitidez(BitmapRegionDecoder.newInstance(f.path, false)!!) }.getOrNull() }
    }
}
