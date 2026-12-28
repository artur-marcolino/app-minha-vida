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

/** O app que está no ar, o de teste e o do Windows moram no mesmo servidor: um nunca pode oferecer o arquivo do outro, e a volta do login é a deste app. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [36], application = App::class)
class AtualizacaoDoNovoTest {
    private fun com(resposta: String): Mv { val app = RuntimeEnvironment.getApplication() as App; semRede(app, { if (it == "/api/app/versao") resposta else null }); return app.mv }
    @Test fun ignoraADoAppDeTeste() = assertNull(runBlocking { Atualizacao.procurar(com("""{"codigo":99,"nome":"9.9.9","tamanho":1,"sha256":"x","para":"novo"}""")) })
    @Test fun ignoraADoWindows() = assertNull(runBlocking { Atualizacao.procurar(com("""{"codigo":99,"nome":"9.9.9","tamanho":1,"sha256":"x","para":"windows"}""")) })
    @Test fun aceitaADele() = assertEquals(99, runBlocking { Atualizacao.procurar(com("""{"codigo":99,"nome":"9.9.9","tamanho":1,"sha256":"x"}""")) }?.codigo)
    @Test fun oLoginVoltaParaEste() = assertFalse(com("{}").enderecoLogin().contains("app="))
}
