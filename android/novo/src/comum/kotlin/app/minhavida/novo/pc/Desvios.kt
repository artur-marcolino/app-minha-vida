package app.minhavida.novo.pc

import app.minhavida.dados.Conversas
import app.minhavida.novo.base.*
import app.minhavida.novo.chat.ArquivosDaConversa
import app.minhavida.novo.chat.abrirImagem
import app.minhavida.novo.chat.abrirPagina
import app.minhavida.nucleo.pagina

/**
 * Telas que no celular são inteiras e no computador têm outro lugar: a busca é a janela do Ctrl K, o agente e o arquivo abrem ao lado da conversa.
 * de: a coluna que pediu; nulo quando veio do menu, de um aviso ou da busca. true: já foi para o lugar.
 */
internal fun desviosDaMesa(m: MesaPc, id: String, p: Map<String, String>, de: Coluna?): Boolean { val doPainel = de != null && de === m.painel?.coluna
    when (id) {
        "chat/busca" -> m.abrePaleta()
        "chat/conversas" -> m.abrePaleta(so = SoNaPaleta.CONVERSAS)
        "chat/voz" -> { m.abreConversa(p["id"], p); m.uso.tela.let { m.vozPedida = it.chave } }
        "chat/agente" -> if (doPainel) return false else if (de?.conversa == true) m.telaNoPainel(id, p) else m.trocar("chat/agentes", p)
        "chat/arquivo" -> { val cs = Conversas.de(m.app); val q = cs.aberta(p["c"].orEmpty()).arquivos[p["id"].orEmpty()]; if (q?.imagem == true) abrirImagem(m, cs, q) else if (q?.pagina == true) abrirPagina(m, cs, q) else if (doPainel) return false else m.telaNoPainel(id, p) }
        else -> return false
    }
    return true
}
/** Os arquivos de uma conversa, na coluna da direita. */
internal fun arquivosDaConversa(m: MesaPc, cs: Conversas, id: String) { (m.colunas.find { it.idDaConversa == id }?.casca ?: m.raiz).painel("Arquivos") { ArquivosDaConversa(cs, id) } }
