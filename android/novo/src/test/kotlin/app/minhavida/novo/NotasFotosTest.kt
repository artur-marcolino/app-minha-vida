package app.minhavida.novo

import app.minhavida.App
import app.minhavida.novo.base.Vibra
import app.minhavida.novo.notas.*
import org.junit.*
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** As Notas no celular, com os dados do protótipo. */
class NotasFotosTest(escuro: Boolean) : FotoDoNovo(escuro) {
    private val app get() = RuntimeEnvironment.getApplication() as App
    private val viva get() = NotasViva.de(app.mv, app)
    private fun no(nome: String, estado: String = "cheio", letra: Float = 1f, quadros: Int = 70, antes: () -> Unit = {}) { NotasExemplo.semear(app, app.mv, estado); foto("notas-$nome", "notas/inicio", letra = letra, quadros = quadros) { AgendaExemplo.depois(app, app.mv); anda(30); antes() } }
    private fun nota(nome: String, id: String, estado: String = "cheio", letra: Float = 1f, q: String? = null, antes: () -> Unit = {}) = no(nome, estado, letra) { c.ir("notas/nota", "id" to id, "q" to q); anda(60); check(c.topo.id == "notas/nota" && c.topo.abre.value > .99f) { "a nota não abriu: ${c.pilha.map { it.id }} ${c.topo.abre.value}" }; antes() }

    @Test fun lista() = no("lista")
    @Test fun tres() = no("tres", "tres")
    @Test fun muitas() = no("muitas", "trezentas")
    @Test fun vazio() = no("vazio", "vazio")
    @Test fun grupoVazio() = no("grupo-vazio", "grupovazio")
    @Test fun aberta() = nota("nota", "paraty")
    @Test fun reuniao() = nota("reuniao", "reuniao")
    @Test fun imagem() = nota("imagem", "series")
    @Test fun tabela() = nota("tabela", "fecha")
    @Test fun proposta() = nota("proposta", "paraty", "proposta")
    @Test fun conflito() = nota("conflito", "reuniao", "conflito")
    @Test fun nova() = no("nova") { c.ir("notas/nota", "id" to "nova1", "nova" to 1) }
    @Test fun naoExiste() = nota("nao-existe", "sumida")
    @Test fun busca() = no("busca") { c.ir("notas/busca"); anda(40); c.topo.escreve("bia") }
    @Test fun escolheGrupo() = no("grupo") { c.escolheGrupo(viva, "paraty") }
    @Test fun arrumaGrupos() = no("grupos") { c.arrumaGrupos(viva) }
    @Test fun novoGrupo() = no("novo-grupo") { c.nomeiaGrupo(viva, null) { } }
    @Test fun compartilhar() = no("compartilhar") { c.compartilhaNota(viva, viva.nota("paraty")!!) }
    @Test fun link() = no("link") { c.pedeLink("", "livro") { _, _ -> } }
    @Test @Config(qualifiers = "w360dp-h740dp-320dpi") fun estreita() = nota("nota-360", "reuniao", letra = 1.3f)
    @Test @Config(qualifiers = "w360dp-h740dp-320dpi") fun lista360() = no("lista-360")
    @Test @Config(qualifiers = "w411dp-h891dp-320dpi") fun lista411() = no("lista-411")
}
