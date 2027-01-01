package app.minhavida.novo

import app.minhavida.App
import app.minhavida.dados.Conversas
import app.minhavida.nucleo.objeto
import org.junit.Before
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneId

/** A Mesa no celular (MesaDeLer.kt), claro e escuro, em 390 e 360, com os textos da maquete aprovada e 62 coisas na lista (CenaDaMesa.celular). */
class MesaFotosTest(escuro: Boolean) : FotoDoNovo(escuro) {
    @Before fun outraVez() { Conversas::class.java.getDeclaredField("unica").apply { isAccessible = true }.set(null, null) }
    private val est get() = app.minhavida.novo.mesa.EstadoDaMesa.de(Conversas.de(RuntimeEnvironment.getApplication()), "leitura")
    private fun mesa(nome: String, calma: Boolean = false, vazia: Boolean = false, destaques: Int = 0, quadros: Int = 60, letra: Float = 1f, antes: () -> Unit = {}) { val agora = LocalDateTime.of(2026, 12, 23, 13, 30).atZone(ZoneId.of("America/Sao_Paulo")).toInstant().toEpochMilli(); val s = CenaDaMesa(agora, 0); if (!vazia) s.celular(calma); if (destaques > 0) s.comDestaques(destaques)
        val app = RuntimeEnvironment.getApplication() as App; app.mv.prefs.edit().putBoolean("mesa.ligada", true).putBoolean("mesa.existe", true).commit()
        foto("mesa-$nome", "chat/mesa", dados = """{"tasks":{"items":[{"id":"cafe","title":"Escolher a música da ponte","due":"","done":false}]}}""", letra = letra, quadros = quadros, rede = { p -> if (p.startsWith("/api/hermes/mesa")) s.responder("GET", p, null)?.second?.toString() else SERVIDOR_DE_FOTO(p) }, antes = { anda(50); antes() }) }
    private fun consulta(q: String) { c.ir("chat/consultar", "tipo" to q) }

    @Test fun novas() = mesa("novas")
    @Test fun calma() = mesa("calma", calma = true)
    @Test fun vazia() = mesa("vazia", vazia = true)
    @Test fun destaque() = mesa("destaque", calma = true, destaques = 2)
    @Test fun pedidos() = mesa("pedidos") { est.leitura.abreFolha++ }
    @Test fun pedidosComDestaque() = mesa("pedidos-destaque", calma = true, destaques = 2) { est.leitura.abreFolha++ }
    @Test fun escolhida() = mesa("escolhida", calma = true) { est.aponta("fl_f2") }
    @Test fun respostas() = mesa("respostas") { consulta("RESPOSTAS") }
    @Test fun agentes() = mesa("agentes") { consulta("AGENTES") }
    @Test fun arquivos() = mesa("arquivos") { consulta("ARQUIVOS") }
    @Test fun agenda() = mesa("agenda") { consulta("AGENDA") }
    @Test fun peca() = mesa("peca") { c.ir("chat/peca", "id" to "pc_tab01") }
    @Test fun fixadas() = mesa("fixadas") { est.leitura.fixar(listOf("pc_tab01")); est.leitura.fixar(listOf("fl_f2")); est.leitura.semAviso() }
    @Test fun comparar() = mesa("comparar") { est.leitura.junta("pc_tab02", "pc_tab01"); est.leitura.semAviso(); c.ir("chat/peca", "id" to est.visiveis.single().id) }
    @Test fun letraGrande() = mesa("letra-grande", letra = 1.3f)
    @Test fun letraGrandeRespostas() = mesa("letra-grande-respostas", letra = 1.3f) { consulta("RESPOSTAS") }
    @Test @Config(qualifiers = "w360dp-h740dp-320dpi") fun estreita() = mesa("360-novas")
    @Test @Config(qualifiers = "w360dp-h740dp-320dpi") fun estreitaDestaque() = mesa("360-destaque", calma = true, destaques = 2)
    @Test @Config(qualifiers = "w360dp-h740dp-320dpi") fun estreitaArquivos() = mesa("360-arquivos") { consulta("ARQUIVOS") }
    @Test @Config(qualifiers = "w360dp-h740dp-320dpi") fun estreitaEscolhida() = mesa("360-escolhida", calma = true) { est.aponta("fl_f2") }
}
