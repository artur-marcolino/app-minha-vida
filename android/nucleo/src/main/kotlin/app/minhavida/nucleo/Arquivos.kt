package app.minhavida.nucleo

import java.io.File
import java.nio.file.FileSystemException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.StandardCopyOption

/**
 * Põe o arquivo novo no lugar do antigo de uma vez só. File.renameTo não serve: no Windows ele falha calado quando o antigo existe.
 * Lá a troca também é recusada enquanto alguém (uma leitura, o antivírus) está com o antigo aberto: tenta de novo por uns 2 segundos.
 */
fun trocarArquivo(novo: File, antigo: File) {
    var espera = 10L
    while (true) try { Files.move(novo.toPath(), antigo.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); return }
    catch (e: FileSystemException) { if (e is NoSuchFileException || espera > 1000) throw e; Thread.sleep(espera); espera *= 2 }
}

private val RESERVADOS = Regex("^(con|prn|aux|nul|com[0-9]|lpt[0-9])(\\..*)?$", RegexOption.IGNORE_CASE)
/** Um nome que qualquer sistema aceita gravar (o Windows recusa : ? * e outros, ponto no fim e nomes como CON). */
fun nomeGravavel(n: String): String {
    val s = n.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().trimEnd('.', ' ').take(180).ifEmpty { "arquivo" }
    return if (RESERVADOS.matches(s)) "_$s" else s
}
