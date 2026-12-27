package app.minhavida

import android.provider.Settings
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import app.minhavida.dados.ConversaPorVoz.Fase
import app.minhavida.dados.Conversas
import app.minhavida.dados.PortuguesLocal
import com.github.takahirom.roborazzi.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import java.util.TimeZone

/** Fotos da conversa com um pedido de aprovação, sem emulador (docs/nativo/FOTOS.md). O app tem um tema só: claro e escuro no Android têm de dar a mesma imagem. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [36], application = App::class, qualifiers = CELULAR)
class FotosTest {
    @get:Rule val tela = createComposeRule()
    init { TimeZone.setDefault(TimeZone.getTimeZone("America/Sao_Paulo")) }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun foto(nome: String, agente: Boolean) = foto(nome) { Cena.montar(it, agente) }
    @OptIn(ExperimentalRoborazziApi::class)
    private fun foto(nome: String, cena: (Conversas) -> app.minhavida.dados.ConversaAberta) {
        val app = RuntimeEnvironment.getApplication() as App
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        semRede(app); logado(app); Cena.guardar(app); val c = cena(Conversas.de(app))
        tela.mainClock.autoAdvance = false
        tela.setContent { Cena.Tela(c) }
        repeat(6) { tela.mainClock.advanceTimeByFrame() }
        tela.onRoot().captureRoboImage("src/test/fotos/$nome.png", RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(outputDirectoryPath = "build/fotos", changeThreshold = 0f)))
    }
    /** O cofre de chaves do Android não existe aqui: marca a conta como aberta por dentro. Sem sessão de verdade, todo pedido à rede falha, como sem conexão. */
    private fun logado(app: App) {
        @Suppress("UNCHECKED_CAST") (app.mv.javaClass.getDeclaredField("_logado").apply { isAccessible = true }.get(app.mv) as MutableStateFlow<Boolean>).value = true
        Conversas::class.java.getDeclaredField("unica").apply { isAccessible = true }.set(null, null) // a do teste anterior
    }
    @Test fun ramiPede() = foto("celular-rami", false)
    @Test fun agentePede() = foto("celular-agente", true)
    @Test fun ditando() = foto("celular-ditado") { Cena.ditando(it, Cena.Fala.OUVINDO) }
    @Test fun ditandoSemRede() = foto("celular-ditado-sem-rede") { Cena.ditando(it, Cena.Fala.SEM_REDE) }
    @Test @Config(qualifiers = "w360dp-h740dp-420dpi") fun ditadoTerminandoNaTelaEstreita() = foto("celular-ditado-terminando") { Cena.ditando(it, Cena.Fala.TERMINANDO) }
    @Test @Config(qualifiers = "w360dp-h740dp-420dpi") fun ditadoFalhouNaTelaEstreita() = foto("celular-ditado-falhou") { Cena.ditando(it, Cena.Fala.FALHOU) }
    @Test fun vozOuvindo() = foto("celular-voz-ouvindo") { Cena.porVoz(it, Fase.OUVINDO, "Me lembra de levar a carteirinha do plano amanhã e") }
    @Test fun vozPensando() = foto("celular-voz-pensando") { c -> Cena.porVoz(c, Fase.PENSANDO, "O que eu tenho para fazer hoje?") }
    @Test fun vozFalando() = foto("celular-voz-falando") { Cena.porVoz(it, Fase.FALANDO) }
    @Test fun vozPausada() = foto("celular-voz-pausada") { Cena.porVoz(it, Fase.PAUSADA, motivo = "Pausei porque o fone saiu.") }
    @Test fun vozSemRede() = foto("celular-voz-sem-rede") { Cena.porVoz(it, Fase.SEM_REDE, "Anota isso aí: comprar pão.") }
    @Test fun vozErro() = foto("celular-voz-erro") { Cena.porVoz(it, Fase.ERRO, motivo = "O microfone está ocupado por outro app.", portugues = PortuguesLocal.BAIXAR) }
    @Test fun vozComPedido() = foto("celular-voz-pedido") { Cena.porVoz(it, Fase.PENSANDO) }
    @Test @Config(qualifiers = "w360dp-h640dp-420dpi") fun vozNaTelaPequena() = foto("celular-voz-pequena") { Cena.porVoz(it, Fase.OUVINDO, "Me lembra de levar a carteirinha do plano amanhã e também de pagar o condomínio, que vence na segunda, e ver se sobrou", portugues = PortuguesLocal.NAO_TEM) }
    @Test @Config(qualifiers = "w411dp-h891dp-night-420dpi") fun ramiPedeComOAndroidNoEscuro() = foto("celular-rami", false)
}
private const val CELULAR = "w411dp-h891dp-420dpi"
