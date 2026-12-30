package app.minhavida.pc

import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import app.minhavida.dados.Sessao
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Timeout
import java.io.File
import java.util.Base64
import javax.sound.sampled.AudioSystem
import kotlin.io.path.createTempDirectory
import kotlin.test.*

@Timeout(value = 120, threadMode = Timeout.ThreadMode.SEPARATE_THREAD) // um programa do sistema que não responde não pode prender a máquina
class SistemaTest {
    private val p = createTempDirectory("mv ação ").toFile()
    @AfterTest fun limpar() { SharedPreferences.descarregar(); p.deleteRecursively() }
    private fun bem(n: String) = File(p, n).apply { writeBytes(SistemaTest::class.java.classLoader.getResourceAsStream(n)!!.use { it.readBytes() }) }

    @Test fun `pastas de cada sistema`() {
        fun f(cache: Boolean, teste: Boolean, win: Boolean, casa: String, vararg e: Pair<String, String>) = Sistema.pasta(cache, teste, win, casa, e.toMap()::get).path.replace('\\', '/')
        assertEquals("/home/a/.local/share/minha-vida", f(false, false, false, "/home/a")); assertEquals("/home/a/.cache/minha-vida-teste", f(true, true, false, "/home/a"))
        assertEquals("/home/a/.local/share/minha-vida-novo", Sistema.pasta(false, false, false, "/home/a", { null }, novo = true).path.replace('\\', '/')) // o app novo não toca nos dados do de sempre
        assertEquals("/x/minha-vida", f(false, false, false, "/home/a", "XDG_DATA_HOME" to "/x")); assertEquals("/home/a/.cache/minha-vida", f(true, false, false, "/home/a", "XDG_CACHE_HOME" to "relativo"))
        assertEquals("C:/Users/João/AppData/Local/Minha Vida Dados/dados", f(false, false, true, "C:/Users/João", "LOCALAPPDATA" to "C:/Users/João/AppData/Local", "XDG_DATA_HOME" to "/x"))
        assertEquals("C:/Users/a/AppData/Local/Minha Vida Dados-teste/cache", f(true, true, true, "C:/Users/a")); assertEquals("/t/.cache", f(true, true, true, "C:/", "MV_PASTA" to "/t"))
    }
    @Test fun `preferencias voltam depois de reabrir`() {
        val a = File(p, "prefs.properties")
        for (i in 1..30) SharedPreferences(a).edit().putInt("n", i).putString("t", "ação = $i").commit()
        SharedPreferences(a).let { assertEquals(30, it.getInt("n", 0)); assertEquals("ação = 30", it.getString("t", null)) }
    }
    @Test fun `endereco de arquivo com espaco e acento vai e volta`() { val f = File(p, "relatório de dezembro.txt").apply { writeText("x") }; assertEquals(f, Uri.parse(Uri.fromFile(f).toString()).arquivo) }
    @Test fun `arquivo de programa nao abre sozinho`() {
        for (n in listOf("a.exe", "conta.pdf.EXE", "a.bat", "a.ps1", "a.lnk", "a.exe. ")) assertTrue(Sistema.executa(File(n)), n)
        for (n in listOf("a.pdf", "exe", "foto.jpg", "nota.md")) assertFalse(Sistema.executa(File(n)), n)
    }
    @Test fun `sessao guardada volta e sai`() {
        val c = Context(p, p); Sessao(c).token = "segredo-123"
        val escrito = File(p, "sessao.properties").readText()
        assertEquals(!Sistema.WINDOWS, "segredo-123" in escrito); assertEquals("segredo-123", Sessao(Context(p, p)).token)
        Sessao(Context(p, p)).token = null; assertNull(Sessao(Context(p, p)).token)
    }
    @Test fun `roteiros do Windows sem aspas duplas`() { for (r in listOf("som", "fala", "atualizar")) assertFalse('"' in Windows.roteiro(r), r) }

    /* ---------- só no Windows ---------- */
    private fun soWindows() = assumeTrue(Sistema.WINDOWS, "só no Windows")
    @Test fun `sessao de outro computador nao quebra`() { soWindows(); assertNull(Windows.decifrar("dpapi:AAAA")); assertNull(Windows.decifrar("solto")); val x = Windows.cifrar("ç"); assertEquals("ç", Windows.decifrar(x)); assertNotEquals("ç", x) }
    @Test fun `pasta de downloads e nome proibido`() {
        soWindows(); assertTrue(File(Windows.baixados()).isDirectory)
        val u = Context(p, p).contentResolver.insert(Uri("downloads:"), ContentValues().apply { put("nome", "Áudio 14:30?.txt") })!!; Context(p, p).contentResolver.openOutputStream(u)!!.use { it.write(1) }
        val f = u.arquivo!!; assertTrue(f.exists() && f.name.startsWith("Áudio 14_30_"), f.path); f.delete()
    }
    @Test fun `som do celular e do navegador vira wav`() {
        soWindows()
        for (n in listOf("tom.m4a", "tom.webm")) { val t = File(p, "$n.wav").apply { createNewFile() }; Sistema.paraWav(bem(n), t)
            AudioSystem.getAudioInputStream(t).use { val s = it.frameLength / it.format.frameRate; assertTrue(s in .8f..1.3f, "$n: $s s, ${it.format}"); assertTrue(it.readAllBytes().any { b -> b.toInt() !in -1..1 }, "$n: mudo") } }
        val t = File(p, "x.wav").apply { createNewFile() }; assertFails { Sistema.paraWav(File(p, "lixo.m4a").apply { writeText("nada") }, t) }
    }
    /** A fala de verdade, mas gravada num arquivo: a máquina de teste não tem caixa de som, nem voz em português. Prova os dois tipos de voz do Windows com a que houver. */
    @Test fun `voz do Windows`() {
        soWindows(); var provadas = 0
        for (novas in listOf("", "1")) for (lingua in listOf("pt", "en")) {
            val f = File(p, "fala$novas$lingua.wav"); val b = Windows.powershell("fala", mapOf("MV_RITMO" to "0", "MV_FALA" to f.path, "MV_LINGUA" to lingua, "MV_NOVAS" to novas)).start()
            val r = b.inputReader(); val primeira = r.readLine()
            if (primeira == "sem-voz") { println("voz $lingua ${if (novas.isEmpty()) "antiga" else "nova"}: não há nesta máquina"); continue }
            if (primeira != "pronto") fail(b.errorReader().readText())
            b.outputStream.use { it.write((Base64.getEncoder().encodeToString("Olá, Artur. Está tudo pronto.".toByteArray()) + "\n").toByteArray()); it.flush(); assertEquals("ok", r.readLine()) }
            b.waitFor(); assertTrue(f.length() > 20_000, "fala de ${f.length()} bytes"); println("voz $lingua ${if (novas.isEmpty()) "antiga" else "nova"}: falou, ${f.length()} bytes"); provadas++
        }
        assertTrue(provadas > 0, "nenhuma voz para provar")
    }
    @Test fun `certificados do Windows somados aos do Java`() {
        soWindows(); val antes = System.getProperty("javax.net.ssl.trustStore")
        try { Windows.certificados(p); val f = File(System.getProperty("javax.net.ssl.trustStore")); val soma = java.security.KeyStore.getInstance(f, "changeit".toCharArray())
            assertTrue(soma.aliases().toList().any { it.startsWith("windows-") }); assertTrue(soma.size() > 100, "${soma.size()}")
            val s = java.net.URI("https://minha-vida.minha-vida-app.workers.dev/privacidade.html").toURL().openConnection() as java.net.HttpURLConnection; assertTrue(s.responseCode in 200..499)
        } finally { if (antes == null) System.clearProperty("javax.net.ssl.trustStore") }
    }
}
