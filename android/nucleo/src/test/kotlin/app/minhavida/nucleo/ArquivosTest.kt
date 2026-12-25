package app.minhavida.nucleo

import java.io.File
import kotlin.concurrent.thread
import kotlin.io.path.createTempDirectory
import kotlin.test.*

class ArquivosTest {
    private val p = createTempDirectory("mv ação ").toFile()
    @AfterTest fun limpar() { p.deleteRecursively() }

    @Test fun `troca por cima do que existe`() {
        val a = File(p, "a.json").apply { writeText("velho") }; val n = File(p, "a.json.novo").apply { writeText("novo") }
        trocarArquivo(n, a); assertEquals("novo", a.readText()); assertFalse(n.exists())
    }
    @Test fun `troca mesmo com alguem lendo o antigo`() {
        val a = File(p, "a.json").apply { writeText("velho") }; val n = File(p, "a.json.novo").apply { writeText("novo") }
        val s = a.inputStream(); val t = thread { Thread.sleep(300); s.close() }
        trocarArquivo(n, a); t.join(); assertEquals("novo", a.readText())
    }
    @Test fun `sem o novo, diz na hora`() { assertFailsWith<java.nio.file.NoSuchFileException> { trocarArquivo(File(p, "nada"), File(p, "a")) } }
    @Test fun `nome aceito em qualquer sistema`() {
        assertEquals("Áudio 14_30.wav", nomeGravavel("Áudio 14:30.wav")); assertEquals("a_b_c", nomeGravavel("a/b\\c"))
        assertEquals("_CON.txt", nomeGravavel("CON.txt")); assertEquals("conta.txt", nomeGravavel("conta.txt")); assertEquals("fim", nomeGravavel("fim. ")); assertEquals("arquivo", nomeGravavel(" . "))
    }
}
