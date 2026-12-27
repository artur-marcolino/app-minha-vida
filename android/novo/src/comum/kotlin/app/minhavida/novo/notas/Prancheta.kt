package app.minhavida.novo.notas

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import androidx.compose.ui.unit.IntSize
import java.io.ByteArrayOutputStream
import java.io.File

/** Foto pronta para guardar: no máximo 2048 pontos no lado maior, em JPEG. Nulo: não é imagem que se leia. */
internal fun prepararImagem(b: ByteArray, pasta: File): Pair<ByteArray, IntSize>? = runCatching { pasta.mkdirs(); val f = File.createTempFile("foto", ".img", pasta); try { f.writeBytes(b)
    val x = ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)) { d, info, _ -> d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; val g = maxOf(info.size.width, info.size.height); if (g > 2048) d.setTargetSize(maxOf(1, info.size.width * 2048 / g), maxOf(1, info.size.height * 2048 / g)) }
    val m = IntSize(x.width, x.height); val o = ByteArrayOutputStream(); x.compress(Bitmap.CompressFormat.JPEG, 85, o); x.recycle(); o.toByteArray() to m } finally { f.delete() } }.getOrNull()
