package app.minhavida

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.*
import app.minhavida.dados.Conversas
import app.minhavida.pc.Sistema
import app.minhavida.ui.*
import app.minhavida.ui.kobo.Kobo
import com.github.takahirom.roborazzi.*
import com.sun.net.httpserver.HttpServer
import io.github.takahirom.roborazzi.captureRoboImage
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.net.InetSocketAddress
import java.util.TimeZone
import kotlin.test.*

/** As mesmas fotos em tamanho de computador, com a coluna dos agentes ao lado (docs/nativo/FOTOS.md). Só no notebook: a letra sai um pouco diferente em cada sistema. */
@OptIn(ExperimentalTestApi::class, ExperimentalRoborazziApi::class)
class FotosTest {
    private fun foto(nome: String, agente: Boolean) = foto(nome) { Cena.montar(it, agente) }
    private fun foto(nome: String, cena: (Conversas) -> app.minhavida.dados.ConversaAberta) {
        assumeTrue(!Sistema.WINDOWS && System.getenv("CI") == null, "só no notebook")
        TimeZone.setDefault(TimeZone.getTimeZone("America/Sao_Paulo"))
        val app = App(); Cena.guardar(app); app.getSharedPreferences("sessao", 0).edit().putString("t", "teste").commit(); val cs = Conversas.de(app); val c = cena(cs)
        runDesktopComposeUiTest(1366, 820) { naoPintar()
            mainClock.autoAdvance = false
            setContent { CompositionLocalProvider(LocalContext provides app) { Kobo { CascaPc(remember { Navegador(listOf(Rota(Area.HOJE), Rota(Area.RAMI, "conversa:${c.id}"))) }) } } }
            repeat(40) { if (cs.agentes.lista == null) { mainClock.advanceTimeByFrame(); Thread.sleep(50) } }; assertNotNull(cs.agentes.lista, "a coluna dos agentes não chegou: ${cs.agentes.erro}")
            repeat(4) { mainClock.advanceTimeByFrame() }
            pintando { onRoot().captureRoboImage("src/test/fotos/$nome.png", RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(outputDirectoryPath = "build/fotos", changeThreshold = 0f))) }
        }
    }
    @Test fun `a Rami pede, no computador`() = foto("pc-rami", false)
    @Test fun `um agente pede, no computador`() = foto("pc-agente", true)
    @Test fun `ditando, no computador`() = foto("pc-ditado") { Cena.ditando(it, Cena.Fala.OUVINDO) }

    private companion object {
                const val DIA = 86_400_000L; val agora = System.currentTimeMillis()
        val dezHoras = java.time.LocalDate.now(java.time.ZoneId.of("America/Sao_Paulo")).atTime(10, 0).atZone(java.time.ZoneId.of("America/Sao_Paulo")).toInstant().toEpochMilli() // hoje, para a foto não mudar amanhã
        /** Só a lista dos agentes responde; o resto falha, como sem conexão. Tem de existir antes de o app ler o endereço. */
        val servidor = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { e ->
                val t = if (e.requestURI.path == "/api/hermes/agentes") """{"agentes":[{"id":"ag1","titulo":"Apagar rascunhos antigos","estado":"rodando","run":"run_foto0001","criado":1,"inicio":${agora + DIA},"ultima":${agora + DIA},"modelo":"Claude Opus 5.6","pedidos":[{"id":"p1","comando":"rm -rf ~/rascunhos/2025 ~/rascunhos/velhos","motivo":"Apagar arquivos sem volta"}]},{"id":"ag2","titulo":"Planilha do aluguel","estado":"parado","fim":$dezHoras,"modelo":"Claude Opus 5.6"}]}""" else "{}"
                e.sendResponseHeaders(if (t == "{}") 503 else 200, t.toByteArray().size.toLong()); e.responseBody.use { it.write(t.toByteArray()) }
            }
            start(); System.setProperty("mv.teste", "http://127.0.0.1:${address.port}")
        }
    }
}
