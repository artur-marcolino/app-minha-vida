package app.minhavida.nucleo

import kotlin.test.Test
import kotlin.test.assertEquals

class ConversaPedidoTest {
    @Test fun pedidoDoPluginFicaLegivel() {
        assertEquals("rm -rf x" to "perigoso", pedidoLegivel("rm -rf x", "perigoso"))
        assertEquals("a\nb" to "Publicar", pedidoLegivel("<terminal> (plugin approval rule)", "Publicar\na\nb"))
    }
}
