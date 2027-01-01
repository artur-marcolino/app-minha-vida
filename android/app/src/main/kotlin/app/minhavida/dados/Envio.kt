package app.minhavida.dados

import app.minhavida.nucleo.*
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.util.UUID

/** Até aqui a mensagem que não saiu vai sozinha quando dá. Mais velha que isso ela espera o toque dele: o assunto pode ter mudado, e a Rami age no que lê. */
const val VAI_SOZINHA = 30 * 60_000L

/**
 * Uma mensagem em que ele tocou em Enviar e o servidor ainda não confirmou. Fica no disco desde o toque (Conversas.saindo), com o app vivo ou morto, e só sai de lá quando o servidor diz que recebeu,
 * ou quando volta para a caixa. O nome (id) é um só do começo ao fim: é por ele que o servidor reconhece a repetida (src/envios.js).
 */
data class Envio(
    val id: String, /** vazia enquanto a conversa não nasce */ val conversa: String, val gaveta: String, val texto: String, val anexos: List<Anexo> = emptyList(), /** arquivos que já eram da mensagem repetida */ val extras: List<String> = emptyList(),
    val repetida: Boolean = false, /** não saiu da caixa: o que está escrito lá é outra coisa */ val solta: Boolean = false, val voz: Boolean = false, val porta: Boolean = false, val aberta: String = "", val mesa: JsonObject? = null,
    /** a permissão escolhida antes de a conversa existir */ val modo: String = "", /** a resposta em que ela entrou no meio, se foi assim que tentou */ val meio: String = "", /** interrompida na voz: até onde ele ouviu a resposta de antes */ val ouviu: String = "",
    val em: Long, /** o último toque dele em Enviar ou Tentar: é daqui que se conta a idade */ val toque: Long = em,
    /** parou: só vai se ele tocar */ val parada: Boolean = false, val motivo: String = "",
    /** só na memória: a primeira ida ainda não voltou, e a tela a mostra como sempre mostrou */ val indo: Boolean = false, /** só na memória: a última tentativa não achou o servidor */ val semRede: Boolean = false,
    /** na voz: o que já estava pronto e ele não ouviu */ val perdeu: String = "", /** Boca rápida ligada quando ele falou */ val boca: Boolean = false,
) {
    val guarda get() = conversa.ifEmpty { gaveta }
    val ids get() = extras + anexos.mapNotNull { it.id }
    /** Como ela aparece na conversa. */
    val completo get() = listOf(texto.trim(), ids.joinToString("\n") { "[[arquivo:$it]]" }).filter { it.isNotEmpty() }.joinToString("\n\n")
    /** A tela mostra o estado dela: a primeira ida, sem anexo por subir, parece com qualquer mensagem. */
    val aparece get() = !indo || anexos.any { it.id == null }
    val estado get() = if (parada) "não enviada" else if (semRede) "sai quando a rede voltar" else "enviando"
    fun velha(agora: Long = System.currentTimeMillis()) = agora - toque !in -60_000..VAI_SOZINHA

    internal fun json() = objeto("id" to id, "conversa" to conversa, "gaveta" to gaveta, "texto" to texto, "anexos" to JsonArray(anexos.map(::anexoEmJson)), "extras" to extras, "repetida" to repetida, "solta" to solta, "voz" to voz, "porta" to porta, "aberta" to aberta, "mesa" to mesa, "modo" to modo, "meio" to meio, "ouviu" to ouviu, "perdeu" to perdeu, "boca" to boca, "em" to em, "toque" to toque, "parada" to parada, "motivo" to motivo)
    companion object {
        fun nome() = "f_" + UUID.randomUUID().toString().replace("-", "")
        internal fun de(o: JsonObject, pasta: File) = Envio(o.txt("id"), o.txt("conversa"), o.txt("gaveta"), o.txt("texto"), o["anexos"].lista().orEmpty().mapNotNull { it.obj()?.let { a -> anexoDoJson(a, pasta) } }, o["extras"].lista().orEmpty().mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }, o.sim("repetida"), o.sim("solta"), o.sim("voz"), o.sim("porta"), o.txt("aberta"), o["mesa"].obj(), o.txt("modo"), o.txt("meio"), o.txt("ouviu"), o.longo("em"), o.longo("toque"), o.sim("parada"), o.txt("motivo"), perdeu = o.txt("perdeu"), boca = o.sim("boca"))
    }
}

internal fun anexoEmJson(a: Anexo) = objeto("local" to a.local, "nome" to a.nome, "tipo" to a.tipo, "tamanho" to a.tamanho, "arquivo" to a.arquivo.name, "voz" to a.voz, "dur" to a.dur,
    "meta" to a.meta?.let { m -> objeto("id" to m.id, "nome" to m.nome, "tipo" to m.tipo, "tamanho" to m.tamanho, "origem" to "dono", "criado" to m.criado) })
/** Nulo: o arquivo sumiu do aparelho antes de subir. */
internal fun anexoDoJson(o: JsonObject, pasta: File): Anexo? { val meta = o["meta"].obj()?.let(::arquivoDe); val f = File(pasta, o.txt("arquivo"))
    return if (meta == null && !f.exists()) null else Anexo(o.txt("local"), o.txt("nome"), o.txt("tipo"), o.longo("tamanho"), f, if (meta != null) Anexo.Estado.PRONTO else Anexo.Estado.PARADO, meta = meta, voz = o.sim("voz"), dur = o.longo("dur")) }
