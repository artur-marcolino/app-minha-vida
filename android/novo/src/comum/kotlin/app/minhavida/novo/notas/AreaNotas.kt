package app.minhavida.novo.notas

import app.minhavida.novo.base.*
import app.minhavida.nucleo.novoId

/** Notas: a lista, a busca e a nota, escrita direto na tela. Prova: ferramentas/roteiros/novo_notas.py. Leia docs/nativo/RETOMAR-agenda-notas.md antes de mexer no texto. */
val AreaNotas = Area("notas", "Notas", Icone.note, "notas/inicio", 30,
    telas = listOf(Tela("notas/inicio", larguraMin = 760, pc = { t -> app.minhavida.novo.agenda.SemPuxadores { NotasNoComputador(t) } }) { t -> ListaNoCelular(t) }, Tela("notas/busca", Alto.VOLTAR) { t -> BuscaNoCelular(t) }, Tela("notas/nota", Alto.VOLTAR) { t -> NotaNoCelular(t) }),
    novo = { c -> novaNota(c) },
    busca = { texto -> achadosDasNotas(texto) },
    // "nota:<id>", "novo", "nova:<id>:<grupo>"
    destino = { c, x -> when { x.startsWith("nota:") -> abrirNota(c, x.substringAfter(':')); x == "novo" -> novaNota(c); x.startsWith("nova") -> x.split(':').let { novaNota(c, it.getOrElse(1) { "" }, it.getOrElse(2) { "" }) }; else -> c.trocar("notas/inicio") } })

internal fun novaNota(c: Casca, id: String = "", grupo: String = "") {
    if (c.noPc) { c.trocar("notas/inicio", "nova" to id.ifEmpty { novoId() }, "g" to grupo.ifEmpty { null }); return }
    if (c.topo.id != "notas/inicio") c.trocar("notas/inicio")
    c.ir("notas/nota", "id" to id.ifEmpty { novoId() }, "nova" to 1, "g" to grupo.ifEmpty { null })
}
