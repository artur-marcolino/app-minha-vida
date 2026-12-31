package app.minhavida.pc

import app.minhavida.novo.chat.DaPagina
import app.minhavida.nucleo.*
import com.sun.jna.Native
import java.awt.Canvas
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.io.File
import java.util.Base64
import java.util.concurrent.TimeUnit

/**
 * O programa que mostra uma página HTML dentro de uma área da janela. Ele e a página não veem o app: a conversa entre os dois são linhas de texto curtas, daqui para lá o tamanho e "recarregar", de lá para cá "pronta", "link", "voltar" e "caiu".
 * Fechou a área (ou o app), ele morre, e o que guardou some junto.
 */
internal class AjudanteDaPagina(private val area: Canvas, arquivo: File, rede: Boolean, private val fala: (DaPagina, String) -> Unit) {
    private val pasta = java.nio.file.Files.createTempDirectory("minha-vida-pagina-").toFile(); @Volatile private var fechou = false; private var abriu = false
    private val p: Process? = try { if (Sistema.WINDOWS) windows(arquivo, rede) else linux(arquivo, rede) } catch (e: Exception) { System.err.println("W/Pagina: $e"); null }
    // o tamanho em pontos da tela, e não nos do Java, que os divide pela escala do monitor
    private val escala get() = area.graphicsConfiguration?.defaultTransform?.scaleX ?: 1.0
    private fun l() = (area.width * escala).toInt().coerceAtLeast(1); private fun a() = (area.height * escala).toInt().coerceAtLeast(1)
    private val mede = object : ComponentAdapter() { override fun componentResized(e: ComponentEvent) = diz("tamanho ${l()} ${a()}") }
    init {
        if (p == null) { fala(DaPagina.CAIU, falta); pasta.deleteRecursively() } else {
            area.addComponentListener(mede)
            Thread({ p.inputReader().useLines { for (s in it) when (s.substringBefore(' ')) { "pronta" -> { abriu = true; fala(DaPagina.PRONTA, "") }; "link" -> fala(DaPagina.LINK, s.substringAfter(' ')); "voltar" -> fala(DaPagina.VOLTAR, ""); "caiu" -> cai() } }; p.waitFor(); if (!fechou) cai(); limpa(); limpaVelhas() }, "pagina").apply { isDaemon = true }.start()
        }
    }
    private fun cai() { if (!fechou) fala(DaPagina.CAIU, if (abriu) "Ela parou de funcionar. O app continua inteiro." else falta) }
    private val falta get() = if (Sistema.WINDOWS) "Não consegui ligar o WebView2 do Windows. Abra no navegador ou veja o código." else "Não consegui ligar o WebKit do Ubuntu. Abra no navegador ou veja o código."
    private fun diz(s: String) { runCatching { p?.outputStream?.run { write((s + "\n").toByteArray()); flush() } } }
    fun fechar() { fechou = true; area.removeComponentListener(mede); runCatching { p?.outputStream?.close() }; val q = p ?: return; Thread { if (!q.waitFor(2, TimeUnit.SECONDS)) { q.descendants().forEach { it.destroyForcibly() }; q.destroyForcibly() } }.start() }
    private fun limpa() { repeat(20) { if (pasta.deleteRecursively()) return; Thread.sleep(250) } } // no Windows o motor ainda segura os arquivos por um instante
    /** O computador desligou com uma página aberta: a pasta dela ficou. */
    private fun limpaVelhas() { runCatching { pasta.parentFile.listFiles { f -> f.isDirectory && f.name.startsWith("minha-vida-pagina-") && f.lastModified() < System.currentTimeMillis() - 86_400_000L }?.forEach { it.deleteRecursively() } } }
    private fun recurso(n: String) = AjudanteDaPagina::class.java.classLoader.getResource(n)!!.readText()
    private fun codificacao(f: File) = codificacaoDaPagina(f.readBytes())

    private fun linux(arquivo: File, rede: Boolean): Process {
        val js = File(pasta, "pagina.js").apply { writeText(recurso("linux/pagina.js")) }
        return ProcessBuilder(caixaDoLinux(rede, arquivo.path, js.path, System::getenv) + listOf("gjs", "-m", "/pagina.js", Native.getComponentID(area).toString(), "${l()}", "${a()}", "#ffffff", Linux.focoAtual().toString(), leiDaPagina(rede), codificacao(arquivo) ?: "-", recurso("pagina/calco.js"))).redirectError(erros()).start()
    }
    private fun windows(arquivo: File, rede: Boolean): Process {
        val exe = File(System.getProperty("compose.application.resources.dir") ?: error("sem a pasta de recursos"), "pagina.exe"); check(exe.exists()) { "sem o pagina.exe" }
        val b = Base64.getEncoder(); val x = ProcessBuilder(exe.path, java.lang.Long.toString(com.sun.jna.Pointer.nativeValue(Native.getComponentPointer(area))), "${l()}", "${a()}", if (rede) "1" else "0", codificacao(arquivo) ?: "-", File(pasta, "motor").path, arquivo.path).directory(exe.parentFile).redirectError(erros()).start()
        x.outputStream.run { write((b.encodeToString(leiDaPagina(rede).toByteArray()) + "\n" + b.encodeToString(recurso("pagina/calco.js").toByteArray()) + "\n").toByteArray()); flush() }; return x
    }
    private fun erros() = if (System.getenv("MV_PASTA").isNullOrEmpty()) ProcessBuilder.Redirect.DISCARD else ProcessBuilder.Redirect.INHERIT

    companion object {
        /**
         * A caixa do Linux (bubblewrap): sem internet (a não ser permitida), sem a pasta dele, sem os outros programas, sem o barramento do sistema. Lá dentro só existem o motor, o arquivo da página e a janela.
         * Sem a caixa a página não abre: não há jeito "sem proteção".
         */
        fun caixaDoLinux(rede: Boolean, pagina: String, js: String, env: (String) -> String?): List<String> = buildList {
            val tela = env("DISPLAY").orEmpty().substringAfterLast(':').substringBefore('.'); check(tela.isNotEmpty() && tela.all(Char::isDigit)) { "sem tela" }
            fun ve(vararg f: String) { for (x in f) addAll(listOf("--ro-bind-try", x, x)) }; fun poe(k: String, v: String) { addAll(listOf("--setenv", k, v)) }
            addAll(listOf("bwrap", "--unshare-all")); if (rede) add("--share-net")
            addAll(listOf("--die-with-parent", "--new-session", "--cap-drop", "ALL", "--ro-bind", "/usr", "/usr", "--symlink", "usr/lib", "/lib", "--symlink", "usr/lib64", "/lib64", "--symlink", "usr/bin", "/bin", "--dir", "/etc"))
            ve("/etc/fonts", "/etc/alternatives", "/etc/ld.so.cache", "/etc/ssl", "/etc/ca-certificates", "/etc/nsswitch.conf", "/etc/localtime", "/etc/gtk-3.0", "/var/cache/fontconfig"); if (rede) ve("/etc/resolv.conf", "/run/systemd/resolve")
            addAll(listOf("--proc", "/proc", "--dev", "/dev", "--dev-bind-try", "/dev/dri", "/dev/dri")); ve("/sys/dev/char", "/sys/devices") // a placa de vídeo, para a animação correr solta
            addAll(listOf("--tmpfs", "/tmp", "--dir", "/tmp/casa", "--ro-bind", "/tmp/.X11-unix/X$tela", "/tmp/.X11-unix/X$tela", "--ro-bind", pagina, "/pagina.html", "--ro-bind", js, "/pagina.js", "--clearenv"))
            env("XAUTHORITY")?.takeIf { it.isNotEmpty() }?.let { addAll(listOf("--ro-bind", it, "/tmp/xauth")); poe("XAUTHORITY", "/tmp/xauth") }
            poe("HOME", "/tmp/casa"); poe("XDG_RUNTIME_DIR", "/tmp/casa"); poe("PATH", "/usr/bin"); poe("LANG", "pt_BR.UTF-8"); poe("DISPLAY", ":$tela"); poe("GDK_BACKEND", "x11"); poe("NO_AT_BRIDGE", "1"); poe("GSETTINGS_BACKEND", "memory")
        }
    }
}
