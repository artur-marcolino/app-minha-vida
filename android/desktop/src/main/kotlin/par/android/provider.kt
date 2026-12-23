package android.provider

import android.content.ContentResolver
import android.net.Uri

object Settings {
    const val ACTION_APP_NOTIFICATION_SETTINGS = "avisos"; const val EXTRA_APP_PACKAGE = "app"
    object Global {
        const val ANIMATOR_DURATION_SCALE = "animacao"
        fun getFloat(r: ContentResolver, k: String, d: Float) = if (k == ANIMATOR_DURATION_SCALE && !app.minhavida.pc.Sistema.animacao) 0f else d
    }
}
object OpenableColumns { const val DISPLAY_NAME = "nome"; const val SIZE = "tamanho" }
object MediaStore {
    object Downloads { val EXTERNAL_CONTENT_URI = Uri("downloads:"); const val DISPLAY_NAME = "nome"; const val MIME_TYPE = "tipo"; const val RELATIVE_PATH = "pasta"; const val IS_PENDING = "pendente" }
    object Images { object Media { val EXTERNAL_CONTENT_URI = Uri("imagens:"); const val DISPLAY_NAME = "nome"; const val MIME_TYPE = "tipo" } }
}
