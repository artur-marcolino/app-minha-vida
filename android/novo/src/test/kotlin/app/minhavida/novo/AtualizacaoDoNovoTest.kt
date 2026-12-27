package app.minhavida.novo

import app.minhavida.App
import app.minhavida.dados.Atualizacao
import app.minhavida.dados.Mv
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Os dois apps moram no mesmo servidor: o novo nunca pode oferecer o arquivo do atual, e a volta do login tem de dizer qual dos dois pediu. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [36], application = App::class)
class AtualizacaoDoNovoTest {
    private fun com(resposta: String): Mv { val app = RuntimeEnvironment.getApplication() as App; semRede(app, { if (it == "/api/app/versao") resposta else null }); return app.mv }
    @Test fun ignoraAVersaoDoAppAtual() = assertNull(runBlocking { Atualizacao.procurar(com("""{"codigo":99,"nome":"9.9.9","tamanho":1,"sha256":"x"}""")) })
    @Test fun ignoraADoWindows() = assertNull(runBlocking { Atualizacao.procurar(com("""{"codigo":99,"nome":"9.9.9","tamanho":1,"sha256":"x","para":"windows"}""")) })
    @Test fun aceitaADele() = assertEquals(99, runBlocking { Atualizacao.procurar(com("""{"codigo":99,"nome":"9.9.9","tamanho":1,"sha256":"x","para":"novo"}""")) }?.codigo)
    @Test fun oLoginDizQuemPediu() = assertTrue(com("{}").enderecoLogin().endsWith("&app=novo"))
}
