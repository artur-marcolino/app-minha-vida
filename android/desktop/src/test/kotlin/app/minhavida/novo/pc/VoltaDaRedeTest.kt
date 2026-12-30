package app.minhavida.novo.pc

import app.minhavida.App
import app.minhavida.dados.Http
import app.minhavida.nucleo.Situacao
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import kotlin.test.*

/** O servidor some por um instante, sem nada por enviar: as telas dizem "Sem conexão" e têm de parar de dizer logo que ele volta, não na ronda de 90 segundos. */
class VoltaDaRedeTest {
    @Volatile private var fora = false; @Volatile private var antigo = false; private val subiu = java.util.concurrent.CopyOnWriteArrayList<String>()
    private suspend fun ate(s: Int, f: () -> Boolean): Boolean { repeat(s * 10) { if (f()) return true; kotlinx.coroutines.delay(100) }; return f() }
    private fun montar(): app.minhavida.dados.Mv { val app = App(); app.mv.prefs.edit().clear().commit(); app.mv.sessao.token = "de-mentira"; val mv = App().mv
        val c = okhttp3.OkHttpClient.Builder().addInterceptor { p -> if (fora) throw java.io.IOException("servidor fora"); val r = p.request(); val nao = antigo && r.method == "PUT" && r.url.encodedPath.endsWith("/lembretes"); if (r.method == "PUT" && !nao) subiu += r.url.encodedPath.substringAfterLast('/'); okhttp3.Response.Builder().request(p.request()).protocol(okhttp3.Protocol.HTTP_1_1).code(if (nao) 400 else 200).message("ok").header("content-type", "application/json").body((if (nao) """{"error":{"code":"bad_request","message":"Módulo desconhecido."}}""" else """{"ok":true,"rev":1,"docs":{},"revs":{}}""").toResponseBody()).build() }.build()
        for (n in listOf("cliente", "aoVivo")) Http::class.java.getDeclaredField(n).apply { isAccessible = true }.set(mv.http, c)
        return mv }
    @Test fun semNadaPorEnviarTambemTentaDeNovo() = runBlocking {
        val mv = montar()
        mv.apareceu(); assertTrue(ate(9) { mv.sincronia.pendentes.value == 0 && mv.sincronia.situacao.value == Situacao.PARADA }, "a fila não esvaziou: ${mv.sincronia.pendentes.value}, ${mv.sincronia.situacao.value}")
        fora = true; mv.sincronizarLogo(0); assertTrue(ate(5) { mv.sincronia.situacao.value == Situacao.SEM_REDE }, "não percebeu a queda: ${mv.sincronia.situacao.value}"); assertEquals(0, mv.sincronia.pendentes.value)
        fora = false; assertTrue(ate(9) { mv.sincronia.situacao.value != Situacao.SEM_REDE }, "nove segundos depois de o servidor voltar, ainda diz que não há conexão"); mv.sessao.token = null
    }
    /** O app novo pode ser usado antes de o servidor novo ir ao ar. O lembrete fica no aparelho, e sobe sozinho quando o servidor passa a conhecê-lo. */
    @Test fun oQueOServidorAntigoNaoConheciaSobeDepois() = runBlocking {
        val mv = montar(); antigo = true; mv.apareceu(); mv.criar("lembretes", app.minhavida.nucleo.objeto("id" to "l1", "title" to "Pilha")); assertTrue(ate(9) { "lembretes" in mv.sincronia.recusas() }, "o servidor antigo não recusou")
        antigo = false; mv.apareceu(); assertTrue(ate(9) { "lembretes" in subiu && mv.sincronia.recusas().isEmpty() }, "o lembrete ficou preso no aparelho: ${mv.sincronia.recusas()}"); mv.sessao.token = null
    }
}
