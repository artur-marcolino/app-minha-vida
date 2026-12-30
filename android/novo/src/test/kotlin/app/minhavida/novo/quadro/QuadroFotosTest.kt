package app.minhavida.novo.quadro

import app.minhavida.App
import app.minhavida.dados.Conversas
import app.minhavida.novo.FotoDoNovo
import app.minhavida.novo.semRede
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Before
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** O Quadro no celular, com as cenas da maquete: cada foto tem a irmã em maquetes-minha-vida/plantao/pranchas/fonte/fotos (c-*.png). */
class QuadroFotosTest(escuro: Boolean) : FotoDoNovo(escuro) {
    @Before fun outraVez() { Conversas::class.java.getDeclaredField("unica").apply { isAccessible = true }.set(null, null) }
    private fun quadro(nome: String, coluna: String, cena: String = "plantao", letra: Float = 1f, antes: () -> Unit = {}) { val rede = { p: String -> if (p == "/api/hermes/agentes") CenaDoQuadro.lista(cena).toString() else null }
        semRede(RuntimeEnvironment.getApplication() as App, rede); runBlocking { withTimeoutOrNull(400) { Conversas.de(RuntimeEnvironment.getApplication()).agentes.vigiar() } }
        foto("quadro-$nome", "chat/agentes", "coluna" to coluna, dados = "{}", letra = letra, rede = rede, antes = antes) }
    @Test fun ideias() = quadro("ideias", "ideias")
    @Test fun fila() = quadro("fila", "fila")
    @Test fun fazendo() = quadro("fazendo", "fazendo")
    @Test fun voce() = quadro("voce", "voce")
    @Test fun pronto() = quadro("pronto", "pronto")
    @Test fun parado() = quadro("parado", "fazendo", "parado")
    @Test fun vazio() = quadro("vazio", "fazendo", "vazio")
    @Test fun muitos() = quadro("muitos", "fazendo", "muitos")
    @Test @Config(qualifiers = "w360dp-h844dp-320dpi") fun ideiasEstreita() = quadro("ideias-360", "ideias")
    @Test @Config(qualifiers = "w360dp-h844dp-320dpi") fun voceEstreita() = quadro("voce-360", "voce")
    @Test fun letraGrande() = quadro("letra-grande", "voce", letra = 1.3f)
}
