package android.net

import java.io.File

data class Uri(private val s: String) {
    val arquivo: File? get() = if (s.startsWith("file:")) runCatching { File(java.net.URI(s)) }.getOrNull() else null
    val scheme get() = s.substringBefore(':', "")
    val lastPathSegment get() = arquivo?.name ?: s.substringBefore('?').substringAfterLast('/')
    override fun toString() = s
    companion object { fun parse(s: String) = Uri(s); fun fromFile(f: File) = Uri(f.toURI().toString()) }
}
