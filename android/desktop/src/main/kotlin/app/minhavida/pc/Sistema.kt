package app.minhavida.pc

import java.io.File
import java.util.concurrent.TimeUnit

/** Em que computador o programa está. O que muda entre Linux e Windows passa por aqui; o que é só do Windows mora em Windows.kt. */
object Sistema {
    val WINDOWS = System.getProperty("os.name").orEmpty().startsWith("Windows")

    /**
     * Pasta dos dados ou do cache deste usuário. No Windows, %LOCALAPPDATA%\Minha Vida Dados (o programa em si fica ao lado, em ...\Minha Vida,
     * e desinstalar não apaga os dados). No Linux, as pastas XDG de sempre. MV_PASTA põe tudo noutro lugar, para os testes.
     */
    fun pasta(cache: Boolean, teste: Boolean, windows: Boolean = WINDOWS, casa: String = System.getProperty("user.home"), env: (String) -> String? = System::getenv, novo: Boolean = false): File {
        val padrao = if (cache) ".cache" else ".local/share"; val fim = (if (novo) "-novo" else "") + if (teste) "-teste" else ""
        env("MV_PASTA")?.takeIf { it.isNotEmpty() }?.let { return File(it, padrao) }
        if (windows) return File(File(env("LOCALAPPDATA")?.takeIf { it.isNotEmpty() } ?: "$casa/AppData/Local", "Minha Vida Dados$fim"), if (cache) "cache" else "dados")
        return File(env(if (cache) "XDG_CACHE_HOME" else "XDG_DATA_HOME")?.takeIf { it.startsWith("/") } ?: "$casa/$padrao", "minha-vida$fim")
    }

    fun baixados(): File {
        val s = if (WINDOWS) runCatching { Windows.baixados() }.getOrNull() else runCatching { ProcessBuilder("xdg-user-dir", "DOWNLOAD").start().inputStream.bufferedReader().readText().trim() }.getOrNull()
        val casa = File(System.getProperty("user.home"))
        return s?.takeIf { it.isNotEmpty() }?.let(::File)?.takeIf { it.isDirectory } ?: File(casa, "Downloads").takeIf { it.isDirectory } ?: casa
    }

    /** Respeita "reduzir animações" do GNOME e "efeitos de animação" do Windows. */
    val animacao by lazy {
        if (WINDOWS) runCatching { Windows.animacao() }.getOrDefault(true)
        else runCatching { ProcessBuilder("gsettings", "get", "org.gnome.desktop.interface", "enable-animations").start().inputStream.bufferedReader().readText().trim() != "false" }.getOrDefault(true)
    }

    /** Converte m4a (celular), webm e ogg (navegador) em WAV, que o Java toca: com o GStreamer do Ubuntu ou com os decodificadores do Windows. */
    fun paraWav(de: File, para: File) {
        val p = if (WINDOWS) Windows.powershell("som", mapOf("MV_DE" to de.absolutePath, "MV_PARA" to para.absolutePath)).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start().also { it.outputStream.close() }
        else ProcessBuilder("gst-launch-1.0", "-q", "filesrc", "location=${de.path}", "!", "decodebin", "!", "audioconvert", "!", "audioresample", "!", "audio/x-raw,format=S16LE,channels=1,rate=44100", "!", "wavenc", "!", "filesink", "location=${para.path}").redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        if (!p.waitFor(40, TimeUnit.SECONDS)) { p.destroyForcibly(); error("demorou") }
        check(p.exitValue() == 0 && para.length() > 44) { "não converteu" }
    }

    /** O Windows decide o tipo pelo registro, que cada programa instalado muda (csv vira planilha do Excel): os comuns são fixos. */
    private val TIPOS = mapOf("txt" to "text/plain", "md" to "text/markdown", "csv" to "text/csv", "tsv" to "text/tab-separated-values", "json" to "application/json", "ofx" to "application/x-ofx", "pdf" to "application/pdf",
        "jpg" to "image/jpeg", "jpeg" to "image/jpeg", "png" to "image/png", "webp" to "image/webp", "gif" to "image/gif", "mp4" to "video/mp4", "webm" to "video/webm", "mkv" to "video/x-matroska", "wav" to "audio/wav", "m4a" to "audio/mp4", "mp3" to "audio/mpeg", "ogg" to "audio/ogg", "zip" to "application/zip",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation")
    fun tipoDe(f: File): String? = (if (WINDOWS) TIPOS[f.extension.lowercase()] else null) ?: runCatching { java.nio.file.Files.probeContentType(f.toPath()) }.getOrNull()

    /** No Windows, "abrir" um destes é executar. Um arquivo que chegou pela conversa não roda por engano: abre-se a pasta dele. */
    private val EXECUTAVEIS = setOf("exe", "msi", "msix", "appx", "msp", "bat", "cmd", "com", "scr", "pif", "cpl", "ps1", "psm1", "vbs", "vbe", "js", "jse", "wsf", "wsh", "hta", "jar", "jnlp", "reg", "lnk", "url", "scf", "chm", "inf", "msc", "gadget", "application", "appref-ms", "settingcontent-ms", "library-ms", "search-ms", "iso", "img", "vhd", "vhdx", "py", "pyw", "sh")
    fun executa(f: File) = f.name.trimEnd('.', ' ').substringAfterLast('.', "").lowercase() in EXECUTAVEIS
}
