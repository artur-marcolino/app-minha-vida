package app.minhavida

import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.Uri
import coil3.decode.DataSource
import coil3.decode.Decoder
import coil3.decode.ImageSource
import coil3.decode.SkiaImageDecoder
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import okio.FileSystem
import okio.buffer
import okio.source
import org.jetbrains.skia.Graphics

/** As telas pedem a arte por file:///android_asset/...; no computador ela está dentro do programa. */
private object DosBens : Fetcher.Factory<Uri> {
    override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
        val n = data.toString().substringAfter("/android_asset/", ""); if (n.isEmpty()) return null
        return Fetcher { SourceFetchResult(ImageSource(android.content.Bens.open(n).source().buffer(), FileSystem.SYSTEM), null, DataSource.DISK) }
    }
}
/** Para fazer uma miniatura o Skia abre a imagem inteira (80 MB numa prancha de 2900x7200) e a guardava até abrir a próxima. Aqui ela sai assim que a pequena fica pronta. */
object SoltaAInteira : Decoder.Factory {
    private val doCoil = SkiaImageDecoder.Factory()
    override fun create(result: SourceFetchResult, options: Options, imageLoader: ImageLoader): Decoder { val d = doCoil.create(result, options, imageLoader); return Decoder { try { d.decode() } finally { Graphics.purgeResourceCache() } } }
}
fun ligarImagens() = SingletonImageLoader.setSafe { ImageLoader.Builder(it).components { add(DosBens); add(SoltaAInteira) }.build() }
