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

/** A Mesa no celular, claro e escuro, em 390 e 360, com as peças inventadas de CenaDaMesa. */
class MesaFotosTest(escuro: Boolean) : FotoDoNovo(escuro) {
    @Before fun outraVez() { Conversas::class.java.getDeclaredField("unica").apply { isAccessible = true }.set(null, null) }
    private fun mesa(nome: String, quais: Int, quadros: Int = 60, letra: Float = 1f, antes: () -> Unit = {}) { val agora = LocalDateTime.of(2026, 12, 23, 10, 0).atZone(ZoneId.of("America/Sao_Paulo")).toInstant().toEpochMilli(); val s = CenaDaMesa(agora, quais)
        val app = RuntimeEnvironment.getApplication() as App; app.mv.prefs.edit().putBoolean("mesa.ligada", true).putBoolean("mesa.existe", true).commit()
        foto("mesa-$nome", "chat/mesa", dados = """{"tasks":{"items":[{"id":"cafe","title":"Comprar café","due":"2026-12-24","done":false}]}}""", letra = letra, quadros = quadros, rede = { p -> if (p.startsWith("/api/hermes/mesa")) s.responder("GET", p, null)!!.second.toString() else SERVIDOR_DE_FOTO(p) }, antes = antes) }
    private val est get() = app.minhavida.novo.mesa.EstadoDaMesa.de(Conversas.de(RuntimeEnvironment.getApplication()), "celular")

    @Test fun cinco() = mesa("cinco", 5)
    @Test fun vazia() = mesa("vazia", 0)
    @Test fun uma() = mesa("uma", 1)
    @Test fun cheia() = mesa("cheia", 13)
    @Test fun apontada() = mesa("apontada", 5) { est.abreAqui("pc_gastos01", app.minhavida.nucleo.Tam.M); est.aponta("pc_gastos01") }
    @Test fun comparar() = mesa("comparar", 6) { est.junta("pc_gastos02", "pc_gastos01") }
    @Test fun letraGrande() = mesa("letra-grande", 5, letra = 1.3f)
    @Test @Config(qualifiers = "w360dp-h740dp-320dpi") fun estreita() = mesa("360", 5)
}
