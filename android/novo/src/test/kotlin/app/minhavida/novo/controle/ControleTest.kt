package app.minhavida.novo.controle

import app.minhavida.App
import app.minhavida.dados.Http
import app.minhavida.novo.FotoDoNovo
import app.minhavida.nucleo.*
import kotlinx.coroutines.launch
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail

/** O Controle no celular, com o servidor de mentira na memória: uma foto por assunto e por estado. */
class ControleTest(escuro: Boolean) : FotoDoNovo(escuro) {
    private val cena = CenaDoControle(); private val app get() = RuntimeEnvironment.getApplication() as App; private val k get() = EstadoDoControle.de(app.mv, app.filesDir)
    private fun liga() { val c = OkHttpClient.Builder().addInterceptor { x -> val r = x.request(); val u = r.url; if (!u.encodedPath.startsWith("/api/controle")) throw java.io.IOException("só o Controle"); val b = r.body?.let { okio.Buffer().also(it::writeTo).readUtf8() }?.takeIf { it.isNotEmpty() }?.let { lerJson(it).obj() }
            val (s, o) = cena.responder(r.method, u.encodedPath + (u.encodedQuery?.let { "?$it" } ?: ""), b); Response.Builder().request(r).protocol(Protocol.HTTP_1_1).code(s).message("ok").body(o.toString().toResponseBody("application/json".toMediaType())).build() }.build()
        for (n in listOf("cliente", "aoVivo")) Http::class.java.getDeclaredField(n).apply { isAccessible = true }.set(app.mv.http, c) }
    private fun ate(oque: String, f: () -> Boolean) { val t0 = android.os.SystemClock.uptimeMillis(); repeat(300) { if (f()) return; anda(4); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(10)) /* sem isto o relógio do Android quase não anda, e a espera de 420 ms do contador não termina */; Thread.sleep(10) }; fail("não aconteceu: $oque, em ${android.os.SystemClock.uptimeMillis() - t0} ms do relógio do Android. Tempo: ${k.aj("approvals.timeout")?.texto}, servidor ${cena.valores["approvals.timeout"]}, histórico ${k.hist.take(3).map { "${it.n} ${it.ajuste} ${it.de}>${it.para}" }}, pedidos ${cena.recebidos.takeLast(8)}") }
    private fun tela(nome: String, assunto: String = "geral", vararg p: Pair<String, Any?>, antes: () -> Unit = {}) = foto("controle-$nome", "controle/geral", quadros = 90, rede = { q -> if (q.startsWith("/api/controle")) cena.responder("GET", q, null).second.toString() else null }) { // a rede já responde quando a tela nasce: a falha de uma leitura antiga chegava depois da boa e a foto saía "Sem conexão"
        liga(); k.let { x -> app.mv.escopo.launch { x.ler() } }; ate("leu") { k.lidoEm > 0 && k.erro.isEmpty() }; if (assunto != "geral") { c.ir("controle/$assunto", *p); anda(40) } else app.mv.escopo.launch { for (q in listOf("saude", "conexoes", "skills", "memoria", "agendadas")) k.lerParte(q) }; anda(60); Thread.sleep(200); anda(20); antes() }

    @Test fun geral() = tela("geral")
    @Test fun modelos() = tela("modelos", "modelos")
    @Test fun permissoes() = tela("permissoes", "permissoes")
    @Test fun ferramentas() = tela("ferramentas", "ferramentas")
    @Test fun conexoes() = tela("conexoes", "conexoes")
    @Test fun skills() = tela("skills", "skills")
    @Test fun skill() = tela("skill", "skill", "nome" to "pesquisa-de-compras")
    @Test fun memoria() = tela("memoria", "memoria")
    @Test fun agentes() = tela("agentes", "agentes")
    @Test fun agendadas() = tela("agendadas", "agendadas")
    @Test fun agendando() = tela("agendando", "agendadas") { c.topo.escreve("Todo domingo às 21h, separe a roupa") }
    @Test fun saude() = tela("saude", "saude")
    @Test fun historico() = tela("historico", "historico")
    @Test fun avancado() = tela("avancado", "avancado")
    @Test fun buscando() = tela("buscando") { c.topo.escreve("senha") }
    @Test fun detalhe() = tela("detalhe", "modelos") { c.abrirAjuste(k, "model.default"); anda(40); k.mudar(c, "model.default", k.aj("model.default")!!.opcoes[2].v); ate("gravou") { k.hist.first().n > 0 && k.hist.first().ajuste == "model.default" }; anda(60) }
    /** A folha cresce para cima: o botão tem de continuar debaixo do dedo depois da primeira mudança, e depois de desfazer. */
    @Test fun oControleNaoSaiDoDedo() = tela("contador", "permissoes") { c.abrirAjuste(k, "approvals.timeout"); anda(60); fun alto() = tela.onNodeWithContentDescription("Mais: Tempo para você responder").getBoundsInRoot().top.value;
         val antes = alto()
        tela.onNodeWithContentDescription("Mais: Tempo para você responder").performClick(); val visto = ArrayList<Float>(); repeat(30) { anda(1); visto += alto() }; val linhas = tela.onAllNodes(hasText("", true), useUnmergedTree = true).fetchSemanticsNodes().filter { it.boundsInRoot.top > 600 }.joinToString { "${it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)} ${it.boundsInRoot.top / 2}-${it.boundsInRoot.bottom / 2}" }; assertTrue("a folha se mexeu: era $antes, foi $visto. $linhas", visto.all { kotlin.math.abs(it - antes) <= 1.1f }); ate("gravou") { k.hist.first().n > 0 && k.hist.first().ajuste == "approvals.timeout" }; anda(40); assertEquals(antes, alto(), 1.1f)
        k.desfazer(c, k.hist.first().n); ate("voltou") { k.aj("approvals.timeout")!!.numero == 5.0 }; anda(60); assertEquals(antes, alto(), 1.1f); tela.onNodeWithContentDescription("Mais: Tempo para você responder").performClick(); ate("gravou de novo") { k.aj("approvals.timeout")!!.numero == 6.0 && k.hist.first().n > 0 && k.hist.first().para.startsWith("6") }; anda(60) }
    @Test fun yolo() = tela("yolo", "permissoes") { k.mudar(c, "conversa.modo", kotlinx.serialization.json.JsonPrimitive("yolo")); ate("perguntou") { c.folhas.isNotEmpty() }; anda(40) }
    @Test @Config(qualifiers = "w360dp-h740dp-320dpi") fun geral360() = tela("geral-360")
    @Test @Config(qualifiers = "w360dp-h740dp-320dpi") fun saude360() = tela("saude-360", "saude")
    @Test @Config(qualifiers = "w360dp-h740dp-320dpi") fun permissoes360() = tela("permissoes-360", "permissoes")
    @Test @Config(qualifiers = "w411dp-h915dp-320dpi") fun geral411() = tela("geral-411")
    @Test @Config(qualifiers = "w411dp-h915dp-320dpi") fun historico411() = tela("historico-411", "historico")
}
