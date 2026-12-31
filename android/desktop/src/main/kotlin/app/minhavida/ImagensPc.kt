package app.minhavida

import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.Uri
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import okio.FileSystem
import okio.buffer
import okio.source

/** As telas pedem a arte por file:///android_asset/...; no computador ela está dentro do programa. */
private object DosBens : Fetcher.Factory<Uri> {
    override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
        val n = data.toString().substringAfter("/android_asset/", ""); if (n.isEmpty()) return null
        return Fetcher { SourceFetchResult(ImageSource(android.content.Bens.open(n).source().buffer(), FileSystem.SYSTEM), null, DataSource.DISK) }
    }
}
fun ligarImagens() = SingletonImageLoader.setSafe { ImageLoader.Builder(it).components { add(DosBens) }.build() }
