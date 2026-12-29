package app.minhavida.novo.pc

import android.content.Context
import app.minhavida.App
import app.minhavida.BuildConfig
import app.minhavida.avisos.Avisos
import app.minhavida.avisos.Mural
import app.minhavida.dados.Http
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import kotlin.test.*

/** O programa pergunta pelos avisos do próprio app (lembrete, compromisso só daqui, VR). As telas de sempre não sabem abri-los: só as novas os mostram. */
class AvisosDoAppTest {
    private val postos = LinkedHashMap<String, String>(); private val toques = HashMap<String, (String) -> Unit>()
    private var resposta = ""; @Volatile private var pedidos = 0
    private fun app(): App { val app = App(); app.mv.prefs.edit().clear().commit()
        val c = okhttp3.OkHttpClient.Builder().addInterceptor { p -> if (p.request().url.encodedPath == "/api/hermes/avisos") pedidos++; okhttp3.Response.Builder().request(p.request()).protocol(okhttp3.Protocol.HTTP_1_1).code(200).message("ok").header("content-type", "application/json").body(resposta.toResponseBody()).build() }.build()
        for (n in listOf("cliente", "aoVivo")) Http::class.java.getDeclaredField(n).apply { isAccessible = true }.set(app.mv.http, c)
        Avisos.deProva = object : Mural { override fun por(chave: String, titulo: String, texto: String, botoes: Boolean, aoTocar: (String) -> Unit) { postos[chave] = "$titulo: $texto"; toques[chave] = aoTocar }; override fun tirar(chave: String) { postos -= chave }; override fun fechar() {} }
        return app }
    private fun aviso(id: String, abrir: String) = """{"id":"$id","em":1,"titulo":"Lembrete","texto":"Pagar o boleto","abrir":"$abrir"}"""
    private fun diz(vararg a: String) = """{"agora":${System.currentTimeMillis()},"mensagens":[],"pedidos":[],"avisos":[${a.joinToString()}]}"""

    @AfterTest fun limpa() { Avisos.deProva = null; System.clearProperty("mv.novo") }
    @Test fun mostraUmaVezELevaAoLugar() = runBlocking {
        System.setProperty("mv.novo", "1"); assertTrue(BuildConfig.NOVO); assertFalse(Avisos.DE_FABRICA, "ao lado do de sempre, nasce calado"); val app = app(); Avisos.desligar(app)
        resposta = diz(aviso("velho", "vr")); Avisos.olhar(app); assertTrue(postos.isEmpty(), "o que já tinha passado quando o programa abriu não aparece")
        resposta = diz(aviso("velho", "vr"), aviso("a", "dia:2027-01-12"), aviso("b", "vr")); repeat(3) { Avisos.olhar(app) }
        assertEquals(mapOf("app-a" to "Lembrete: Pagar o boleto", "app-b" to "Lembrete: Pagar o boleto"), postos.toMap())
        val foi = ArrayList<String>(); Context.aoIr = { foi += it }; toques.getValue("app-a")("abrir"); toques.getValue("app-b")("abrir"); java.awt.EventQueue.invokeAndWait {}; assertEquals(listOf("AGENDA|dia:2027-01-12", "FINANCAS|vr"), foi)
    }
    /** A chave dos Ajustes: quem nunca mexeu nela vê "desligado", e a ronda tem de obedecer. */
    @Test fun desligadoDeFabricaNaoPergunta() = runBlocking {
        System.setProperty("mv.novo", "1"); app().mv.sessao.token = "de-mentira"; val app = app(); assertTrue(app.mv.logadoAgora); resposta = diz(); Avisos.desligar(app); pedidos = 0
        Avisos.registrar(app); kotlinx.coroutines.delay(700); assertEquals(0, pedidos, "nunca mexeu na chave: calado")
        Avisos.desligar(app); app.mv.prefs.edit().putBoolean("avisos", true).commit(); Avisos.registrar(app); kotlinx.coroutines.delay(700); assertTrue(pedidos > 0, "ligou: pergunta")
        Avisos.desligar(app); app.mv.sessao.token = null; app.mv.prefs.edit().clear().commit(); Unit
    }
}
