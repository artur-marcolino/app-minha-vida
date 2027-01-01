package app.minhavida.novo.chat

import androidx.compose.runtime.Immutable
import app.minhavida.nucleo.*

/**
 * A conversa virada linhas da lista. A chave é a posição (turno e parte), não o id: a resposta ao vivo e a mesma resposta lida do histórico ficam no
 * mesmo lugar, e nada pula quando uma troca pela outra. Tudo aqui é valor comparável: linha igual não se redesenha.
 */
@Immutable internal sealed interface Item { val k: String }
@Immutable internal data class Eu(override val k: String, val texto: String, val arquivos: List<String>) : Item
/** cima: o espaço antes, em dp, conforme o que veio antes. */
@Immutable internal data class Fala(override val k: String, val turno: String, val texto: String, val cima: Int) : Item
@Immutable internal data class Passos(override val k: String, val id: String, val itens: List<BlocoConversa>, val lista: List<ItemDaConversa>, val vivo: Boolean) : Item
@Immutable internal data class Anexado(override val k: String, val id: String) : Item
@Immutable internal data class DeAgente(override val k: String, val trab: String, val titulo: String) : Item
@Immutable internal data class DeSub(override val k: String, val b: BlocoConversa.Sub) : Item
@Immutable internal data class Pede(override val k: String, val b: BlocoConversa.Aprovar) : Item
/** O que ele mandou no meio da resposta. */
@Immutable internal data class NoMeio(override val k: String, val texto: String) : Item
@Immutable internal data class Nota(override val k: String, val texto: String) : Item
/** Ainda não há nada para mostrar. depois: já houve texto, e só aparece se a pausa for comprida. */
@Immutable internal data class Espera(override val k: String, val depois: Boolean, val passou: Int) : Item
@Immutable internal data class Mudou(override val k: String, val texto: String) : Item
@Immutable internal data class Pe(override val k: String, val turno: String, val erro: String, val aviso: String, val repete: Boolean, val ultima: Boolean, val temTexto: Boolean, /** sonnet ou opus, só nas respostas por voz com a Boca rápida */ val quem: String = "") : Item

internal fun itensDoTurno(t: Turno, i: Int, ultima: Boolean): List<Item> {
    if (t.dono) return listOf(Eu("$i:0", semMarcadores(t.texto), arquivosDo(t.texto)))
    val out = ArrayList<Item>(); fun k() = "$i:${out.size}"
    val blocos = t.blocos.ifEmpty { if (t.texto.isEmpty()) emptyList() else listOf(BlocoConversa.Texto(t.texto)) }
    // a lista de tarefas mora dentro dos passos
    val lista = (blocos.lastOrNull { it is BlocoConversa.Lista } as? BlocoConversa.Lista)?.itens.orEmpty(); val partes = agrupar(blocos.filter { it !is BlocoConversa.Lista }); val ultimoGrupo = partes.indexOfLast { it is ParteConversa.Grupo }
    if (lista.isNotEmpty() && ultimoGrupo < 0) out += Passos(k(), "lista", emptyList(), lista, t.viva && partes.isEmpty())
    partes.forEachIndexed { n, p -> when (p) {
        is ParteConversa.Grupo -> out += Passos(k(), p.id, p.itens, if (n == ultimoGrupo) lista else emptyList(), t.viva && n == partes.lastIndex)
        is ParteConversa.Um -> when (val b = p.b) {
            is BlocoConversa.Texto -> for (x in trechos(b.texto, t.viva)) out += when (x) {
                is TrechoConversa.Texto -> { val fs = fatias(x.t); for (f in fs.dropLast(1)) out += Fala(k(), t.id, f, cima(out)); Fala(k(), t.id, fs.last(), cima(out)) }
                is TrechoConversa.ArquivoConversa -> Anexado(k(), x.id)
            }
            is BlocoConversa.Voce -> out += NoMeio(k(), semMarcadores(b.texto))
            is BlocoConversa.Nota -> out += Nota(k(), b.texto)
            is BlocoConversa.Trabalho -> out += DeAgente(k(), b.trab, b.titulo)
            is BlocoConversa.Sub -> out += DeSub(k(), b)
            is BlocoConversa.Aprovar -> out += Pede(k(), b)
            else -> Unit
        }
    } }
    val fim = out.lastOrNull()
    if (t.viva) { if (fim == null) out += Espera(k(), false, 0) else if (fim !is Passos && !(fim is Pede && fim.b.estado == BlocoConversa.PENDENTE)) out += Espera(k(), fim is Fala, t.texto.length) }
    else { for (m in t.mudancas) out += Mudou(k(), m); out += Pe(k(), t.id, t.erro, t.aviso, t.podeRepetir, ultima, t.texto.isNotBlank(), t.quem) }
    return out
}

private fun cima(l: List<Item>) = when (l.lastOrNull()) { null -> 0; is Passos -> 8; else -> 14 }
private val CERCA = Regex("^ {0,3}(```+|~~~+)"); private const val FATIA = 900
/**
 * Uma resposta comprida vira várias linhas da lista: só se mede o que está à vista, e a cada palavra nova só se refaz o último pedaço. O corte é sempre numa linha vazia, fora de
 * código e nunca no meio de uma lista ou citação, contado do começo: o texto que cresce no fim não muda os cortes já feitos.
 */
internal fun fatias(t: String): List<String> {
    if (t.length <= FATIA) return listOf(t)
    val out = ArrayList<String>(); var de = 0; var i = 0; var cerca: String? = null
    while (i < t.length) {
        val f = t.indexOf('\n', i).let { if (it < 0) t.length else it }; val l = t.substring(i, f)
        CERCA.find(l)?.groupValues?.get(1)?.let { c -> val a = cerca; if (a == null) cerca = c else if (c[0] == a[0] && c.length >= a.length) cerca = null }
        if (cerca == null && l.isBlank() && i - de >= FATIA && f + 1 < t.length) {
            var p = f + 1; while (p < t.length && t[p] == '\n') p++
            val prox = t.substring(p, t.indexOf('\n', p).let { if (it < 0) t.length else it }); val antes = t.substring(de, i).trimEnd().substringAfterLast('\n')
            // a linha seguinte ainda pode estar chegando: só corto quando ela já diz o que é
            val inteira = prox.length > 4 || p + prox.length < t.length
            if (inteira && !(CONTINUA.containsMatchIn(prox) && (CONTINUA.containsMatchIn(antes)))) { out += t.substring(de, i).trimEnd('\n'); de = p; i = p; continue }
        }
        i = f + 1
    }
    out += t.substring(de); return out
}
private val CONTINUA = Regex("^(?:\\s+\\S|\\s*(?:[-*+]|\\d+[.)])\\s|>|\\|)")

/** antes: tudo até a última pergunta. ultimos: a resposta mais nova, ao vivo ou não; é a única que chega palavra por palavra. */
@Immutable internal class Montado(val antes: List<Item>, val ultimos: List<Item>, val turno: Int, val viva: Boolean) {
    /** Onde está a última pergunta dele. */
    val pergunta = antes.indexOfLast { it is Eu }
    val vazio get() = antes.isEmpty() && ultimos.isEmpty()
    companion object { val NADA = Montado(emptyList(), emptyList(), -1, false) }
}

/** Monta as linhas fora da linha da tela, e só refaz o turno que mudou. Uma conta por vez. */
internal class Montador {
    private var velhos: List<Turno> = emptyList(); private var feitos: List<List<Item>> = emptyList(); private var ult = -1
    fun montar(turnos: List<Turno>, viva: Turno?): Montado {
        val u = if (viva != null) turnos.size else turnos.indexOfLast { !it.dono }
        val l = turnos.mapIndexed { i, t -> if (i < velhos.size && (i == u) == (i == ult) && velhos[i] == t) feitos[i] else itensDoTurno(t, i, i == u).also(::preparar) }
        velhos = turnos; feitos = l; ult = u
        val solta = viva == null && turnos.lastOrNull()?.dono == false
        val fim = if (viva != null) itensDoTurno(viva, turnos.size, true).also(::preparar) else if (solta) l.last() else emptyList()
        return Montado((if (solta) l.dropLast(1) else l).flatten(), fim, if (viva != null) turnos.size else turnos.lastIndex, viva?.viva == true)
    }
    private fun preparar(l: List<Item>) { for (x in l) if (x is Fala) Escritos.de(x.texto) }
}
