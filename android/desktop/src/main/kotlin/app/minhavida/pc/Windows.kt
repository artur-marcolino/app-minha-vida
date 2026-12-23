package app.minhavida.pc

import com.sun.jna.Native
import com.sun.jna.platform.win32.Crypt32Util
import com.sun.jna.platform.win32.KnownFolders
import com.sun.jna.platform.win32.Shell32Util
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import java.io.File
import java.security.KeyStore
import java.util.Base64

/** O que só existe no Windows. Nada daqui é tocado no Linux. */
object Windows {
    private interface User32 : StdCallLibrary {
        fun AllowSetForegroundWindow(processo: Int): Boolean
        fun SystemParametersInfo(acao: Int, p: Int, valor: IntByReference, fim: Int): Boolean
    }
    private val user32 by lazy { Native.load("user32", User32::class.java, W32APIOptions.DEFAULT_OPTIONS) }

    fun baixados(): String = Shell32Util.getKnownFolderPath(KnownFolders.FOLDERID_Downloads)
    /** Configurações > Acessibilidade > Efeitos visuais > Efeitos de animação (SPI_GETCLIENTAREAANIMATION). */
    fun animacao(): Boolean = IntByReference(1).let { !user32.SystemParametersInfo(0x1042, 0, it, 0) || it.value != 0 }
    /** O Windows só deixa ir para a frente quem o usuário acabou de abrir: a segunda cópia passa essa vez à primeira. */
    fun cederAFrente() { runCatching { user32.AllowSetForegroundWindow(-1) } }

    /* A sessão guardada é cifrada pelo Windows (DPAPI): só este usuário, neste computador, consegue ler. */
    private const val MARCA = "dpapi:"
    fun cifrar(t: String): String = MARCA + Base64.getEncoder().encodeToString(Crypt32Util.cryptProtectData(t.encodeToByteArray()))
    /** null = veio de outro computador ou usuário, ou está estragado: é só entrar de novo. */
    fun decifrar(t: String): String? = runCatching { Crypt32Util.cryptUnprotectData(Base64.getDecoder().decode(t.removePrefix(MARCA).also { require(it != t) })).decodeToString() }.getOrNull()

    private val sistema32 get() = File(System.getenv("SystemRoot") ?: "C:\\Windows", "System32")
    fun roteiro(nome: String): String = Windows::class.java.classLoader.getResourceAsStream("windows/$nome.ps1")!!.use { it.readBytes().decodeToString() }
    /** Roda um roteiro de resources/windows no PowerShell que vem com o Windows. Os valores vão pelo ambiente, nunca colados no texto; os roteiros não usam aspas duplas, que se perderiam na linha de comando. Sem "-InputFormat None" o PowerShell toma a entrada para si e só começa quando ela fecha. */
    fun powershell(nome: String, valores: Map<String, String> = emptyMap(), texto: String = roteiro(nome)): ProcessBuilder {
        require('"' !in texto) { nome }
        return ProcessBuilder(File(sistema32, "WindowsPowerShell\\v1.0\\powershell.exe").path, "-NoLogo", "-NoProfile", "-NonInteractive", "-InputFormat", "None", "-Command", texto).apply { environment().putAll(valores) }
    }

    /**
     * Soma os certificados aceitos pelo Windows aos do Java. Antivírus e redes de empresa que examinam o HTTPS instalam o certificado deles só no Windows:
     * sem isto o navegador funcionaria e o app não. Falhando, valem os do Java.
     */
    fun certificados(pasta: File) {
        if (System.getProperty("javax.net.ssl.trustStore") != null) return
        runCatching {
            val senha = "changeit".toCharArray() // a senha pública de todo cacerts: o arquivo só tem certificados públicos
            val soma = KeyStore.getInstance(File(System.getProperty("java.home"), "lib/security/cacerts"), senha)
            val win = KeyStore.getInstance("Windows-ROOT").apply { load(null, null) }
            for ((i, a) in win.aliases().toList().withIndex()) win.getCertificate(a)?.let { c -> if (soma.getCertificateAlias(c) == null) soma.setCertificateEntry("windows-$i", c) }
            val f = File(pasta, "certificados.p12"); f.outputStream().use { soma.store(it, senha) }
            System.setProperty("javax.net.ssl.trustStore", f.path); System.setProperty("javax.net.ssl.trustStorePassword", "changeit"); System.setProperty("javax.net.ssl.trustStoreType", soma.type)
        }.onFailure { System.err.println("W/Windows: sem os certificados do sistema ($it)") }
    }
}
