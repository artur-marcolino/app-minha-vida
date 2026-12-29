package app.minhavida.novo.controle

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.*
import app.minhavida.novo.base.*
import app.minhavida.novo.pc.ProvaDoNovoPc
import app.minhavida.nucleo.*
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*
import java.io.File
import kotlin.test.*

/** Os dados do Controle contra o servidor de mentira: o que aparece na hora, o que volta atrás e o que fica no aparelho. */
@OptIn(ExperimentalTestApi::class)
class EstadoTest : ProvaDoNovoPc() {
    private val cena = CenaDoControle(); private val meu = System.nanoTime()
    private fun novo() = EstadoDoControle(app.mv, File(app.filesDir, "controle-$meu.json"))
    private fun com(f: ComposeUiTest.(EstadoDoControle, Casca) -> Unit) { cena(); sv.controle = cena; janela { m -> val k = novo(); app.mv.escopo.launch { k.ler() }; ate("leu") { k.lidoEm > 0 }; f(k, m.raiz); sv.controle = null } }
    private fun EstadoDoControle.v(id: String) = aj(id)!!.valor

    @Test fun `muda na tela ja, grava e entra no historico uma vez so`() = com { k, c -> cena.demora = 400; val antes = k.hist.size
        runOnIdle { k.mudar(c, "memory.memory_enabled", JsonPrimitive(false)) }; assertEquals("desligado", k.aj("memory.memory_enabled")!!.texto); assertEquals(antes + 1, k.hist.size); assertEquals(JsonPrimitive(true), cena.valores["memory.memory_enabled"], "o servidor ainda não respondeu"); val chave = k.hist[0].chave
        ate("gravou") { k.hist[0].n > 0 && cena.valores["memory.memory_enabled"] == JsonPrimitive(false) }; anda(); assertEquals(antes + 1, k.hist.size); assertEquals(chave, k.hist[0].chave, "a linha não pisca ao ganhar número"); assertTrue(k.aj("memory.memory_enabled")!!.espera != null)
        runOnIdle { k.desfazer(c, k.hist[0].n) }; ate("voltou") { k.v("memory.memory_enabled") == JsonPrimitive(true) && k.hist.any { it.desfeita } && k.hist[0].volta }; assertEquals(JsonPrimitive(true), cena.valores["memory.memory_enabled"])
    }
    @Test fun `toques seguidos no contador viram um pedido so`() = com { k, c -> cena.recebidos.clear(); repeat(3) { runOnIdle { k.somar(c, "approvals.timeout", 1) }; anda(60) }; assertEquals("8 minutos", k.aj("approvals.timeout")!!.texto); ate("um pedido") { cena.valores["approvals.timeout"] == JsonPrimitive(8) }; anda(800); assertEquals(1, cena.recebidos.size, "${cena.recebidos}")
        runOnIdle { k.somar(c, "approvals.timeout", 1); k.somar(c, "approvals.timeout", -1) }; anda(900); assertEquals(1, cena.recebidos.size, "foi e voltou: nada a gravar"); assertEquals("8 minutos", k.aj("approvals.timeout")!!.texto) }
    @Test fun `tocar logo depois de desfazer grava`() = com { k, c -> for (demora in listOf(0L, 40L, 300L)) { cena.demora = demora; repeat(6) { i -> val passo = i * 90; runOnIdle { k.somar(c, "approvals.timeout", 1) }; ate("gravou 6 ($demora)") { cena.valores["approvals.timeout"] == JsonPrimitive(6) && k.hist[0].n > 0 }; val n = k.hist[0].n; app.mv.escopo.launch { k.desfazer(c, n) }; ate("voltou") { k.aj("approvals.timeout")!!.numero == 5.0 }; Thread.sleep(passo.toLong())
        runOnIdle { k.somar(c, "approvals.timeout", 1) }; ate("gravou de novo, $passo ms depois, demora $demora") { cena.valores["approvals.timeout"] == JsonPrimitive(6) && k.hist[0].n > n }; val m = k.hist[0].n; app.mv.escopo.launch { k.desfazer(c, m) }; ate("limpo") { cena.valores["approvals.timeout"] == JsonPrimitive(5) && k.aj("approvals.timeout")!!.numero == 5.0 && k.hist[0].volta }; anda(60) } } }
    @Test fun `toque durante a gravacao nao se perde nem briga com o valor velho`() = com { k, c -> cena.demora = 500; runOnIdle { k.mudar(c, "app.max_agentes", JsonPrimitive(4)) }; anda(100); Thread.sleep(150); runOnIdle { k.mudar(c, "app.max_agentes", JsonPrimitive(5)) }; ate("o último vale") { cena.valores["app.max_agentes"] == JsonPrimitive(5) && k.hist[0].n > 0 }; anda(); assertEquals("5 agentes", k.aj("app.max_agentes")!!.texto); assertFalse(ha("Olhe de novo antes de mudar.")) }
    @Test fun `o perigoso pergunta, e desistir devolve o controle ao lugar`() = com { k, c -> runOnIdle { k.mudar(c, "fer.terminal", JsonPrimitive(false)) }; ate("perguntou") { ha("Sem o Terminal, os agentes quase não trabalham.") }; assertEquals(JsonPrimitive(true), k.v("fer.terminal")); anda(); clica("Deixar como está"); anda(); assertEquals(JsonPrimitive(true), cena.valores["fer.terminal"]); assertFalse(k.hist[0].ajuste == "fer.terminal")
        runOnIdle { k.mudar(c, "fer.terminal", JsonPrimitive(false)) }; ate("de novo") { ha("Desligar mesmo assim") }; anda(); clica("Desligar mesmo assim"); ate("mudou") { cena.valores["fer.terminal"] == JsonPrimitive(false) && k.v("fer.terminal") == JsonPrimitive(false) } }
    @Test fun `sem rede nada muda, a tela diz, e a ultima leitura abre de novo`() = com { k, c -> ate("guardou no aparelho") { File(app.filesDir, "controle-$meu.json").let { it.exists() && it.readText().contains("\"hist\":[{") } }; sv.fora = true; runOnIdle { k.mudar(c, "memory.memory_enabled", JsonPrimitive(false)) }; ate("avisou") { ha("Sem conexão. Nada mudou.") }; assertEquals(JsonPrimitive(true), k.v("memory.memory_enabled")); assertFalse(k.hist[0].ajuste == "memory.memory_enabled")
        val outro = novo(); assertEquals(73, outro.todos().size, "reabrir sem rede mostra o que já tinha lido"); assertEquals(k.hist.map { it.n }, outro.hist.map { it.n }); app.mv.escopo.launch { outro.ler() }; ate("diz que está sem rede") { outro.erro == "Sem conexão." }; assertEquals(73, outro.todos().size); sv.fora = false; app.mv.escopo.launch { outro.ler() }; ate("em dia") { outro.erro.isEmpty() } }
    @Test fun `leitura que chega no meio nao apaga a mudanca que esta indo`() = com { k, c -> cena.demora = 300; runOnIdle { k.somar(c, "approvals.timeout", 1) }; app.mv.escopo.launch { k.ler() }; Thread.sleep(700); anda(100); assertEquals("6 minutos", k.aj("approvals.timeout")!!.texto); assertEquals("approvals.timeout", k.hist[0].ajuste); ate("gravou") { k.hist[0].n > 0 }; assertEquals(1, k.hist.count { it.ajuste == "approvals.timeout" }) }
    @Test fun `mudou por fora no meio, nao passa por cima`() = com { k, c -> cena.valores["app.max_agentes"] = JsonPrimitive(7); runOnIdle { k.mudar(c, "app.max_agentes", JsonPrimitive(4)) }; ate("avisou") { ha("Agentes ao mesmo tempo já tinha mudado para 7 agentes. Olhe de novo antes de mudar.") }; ate("mostra o de agora") { k.aj("app.max_agentes")!!.texto == "7 agentes" }; assertEquals(JsonPrimitive(7), cena.valores["app.max_agentes"]) }
    @Test fun `mudar um ajuste refaz uma linha, nao a lista`() = com { k, c -> val refez = HashMap<String, Int>(); val ids = k.ids("ferramentas"); runOnIdle { c.folha("Conta") { for (id in ids) Conta(k, id, refez) } }; anda(); val antes = HashMap(refez); assertTrue(antes.size > 20); runOnIdle { k.mudar(c, "fer.tts", JsonPrimitive(true)) }; ate("gravou") { cena.valores["fer.tts"] == JsonPrimitive(true) && k.hist[0].n > 0 }; anda()
        assertEquals(setOf("fer.tts"), refez.filter { it.value != antes[it.key] }.keys) }
    @Composable private fun Conta(k: EstadoDoControle, id: String, refez: HashMap<String, Int>) { T(k.aj(id)!!.texto); SideEffect { refez[id] = (refez[id] ?: 0) + 1 } }
}
