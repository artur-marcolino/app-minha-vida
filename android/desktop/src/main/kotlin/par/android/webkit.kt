package android.webkit

class MimeTypeMap { fun getExtensionFromMimeType(t: String?): String? = when (t) { "image/jpeg" -> "jpg"; "image/png" -> "png"; "image/webp" -> "webp"; "application/pdf" -> "pdf"; "text/plain" -> "txt"; "text/markdown" -> "md"; "audio/mp4" -> "m4a"; else -> null }
    companion object { fun getSingleton() = MimeTypeMap() } }
