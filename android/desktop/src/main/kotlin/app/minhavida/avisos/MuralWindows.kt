package app.minhavida.avisos

import app.minhavida.pc.Windows
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Avisos do Windows 10 e 11 (toast), pelo PowerShell que vem com ele: resources/windows/avisar.ps1. Ficam na central até serem vistos.
 * O botão abre um endereço registrado só para este usuário, que chama este programa; a cópia já aberta recebe o toque (Principal.kt).
 */
object MuralWindows : Mural {
    /** O app novo instala ao lado do de sempre: com o mesmo endereço, o botão do aviso de um abriria o outro, e fechar um apagaria os avisos do outro. */
    fun esquemaDe(novo: Boolean) = "app.minhavida.pc" + if (novo) ".novo" else ""
    fun nomeDe(novo: Boolean) = "Minha Vida" + if (novo) " Novo" else ""
    val ESQUEMA = esquemaDe(app.minhavida.BuildConfig.AO_LADO)
    private class Aberto(val chave: String, val aoTocar: (String) -> Unit)
    private val segredos = ConcurrentHashMap<String, Aberto>() // segredo do aviso -> aviso
    private val fila = Executors.newSingleThreadExecutor { Thread(it, "avisos").apply { isDaemon = true } }
    private val programa get() = System.getProperty("jpackage.app-path").orEmpty()
    private fun marca(chave: String) = java.security.MessageDigest.getInstance("SHA-256").digest(chave.encodeToByteArray()).take(12).joinToString("") { "%02x".format(it) }

    override fun por(chave: String, titulo: String, texto: String, botoes: Boolean, aoTocar: (String) -> Unit) {
        val segredo = guardar(chave, aoTocar)
        rodar("por", mapOf("MV_MARCA" to marca(chave), "MV_TITULO" to titulo, "MV_TEXTO" to texto, "MV_BOTOES" to if (botoes) "1" else "", "MV_TOQUE" to "$ESQUEMA://aviso/$segredo/"))
    }
    internal fun guardar(chave: String, aoTocar: (String) -> Unit): String {
        val segredo = ByteArray(20).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        segredos.entries.removeIf { it.value.chave == chave }; segredos[segredo] = Aberto(chave, aoTocar); return segredo
    }
    override fun tirar(chave: String) { if (segredos.entries.removeIf { it.value.chave == chave }) rodar("tirar", mapOf("MV_MARCA" to marca(chave))) }
    override fun fechar() { val n = segredos.isNotEmpty(); segredos.clear(); if (n) runCatching { processo("limpar", emptyMap()).start() } }

    /** false = segredo desconhecido: aviso de uma abertura anterior, já trocado, ou chamado por outra pessoa. */
    fun tocado(endereco: String): Boolean {
        val (segredo, acao) = Regex("^${Regex.escape(ESQUEMA)}://aviso/([0-9a-f]{40})/(abrir|sim|nao)/?$").find(endereco.trim())?.destructured ?: return false
        val a = segredos.remove(segredo) ?: return false // um toque só
        a.aoTocar(acao); return true
    }
    private fun processo(acao: String, valores: Map<String, String>) = Windows.powershell("avisar", valores + mapOf("MV_ACAO" to acao, "MV_PROGRAMA" to programa, "MV_ESQUEMA" to ESQUEMA, "MV_NOME" to nomeDe(app.minhavida.BuildConfig.AO_LADO), "MV_ANTES" to (if (app.minhavida.BuildConfig.TESTE) "--teste=" + app.minhavida.BuildConfig.SERVIDOR else ""), "MV_ICONE" to iconeDoAviso.path)).redirectErrorStream(true)
    private fun rodar(acao: String, valores: Map<String, String>) { fila.execute { runCatching {
        val p = processo(acao, valores).start(); val saida = p.inputStream.bufferedReader().readText().trim()
        if (!p.waitFor(20, TimeUnit.SECONDS)) p.destroyForcibly()
        System.err.println(if (p.exitValue() == 0) "I/Avisos: $acao entregue ao Windows" else "W/Avisos: $acao: $saida")
    }.onFailure { System.err.println("W/Avisos: $it") } } }
}
