package app.minhavida

import app.minhavida.dados.Conversas
import javax.swing.SwingUtilities
import kotlin.test.*

/** Sozinho na classe: Conversas é uma por processo, e o defeito só aparece em quem a cria. */
class SemContaTest {
    @Test fun `criar as conversas sem conta conectada não derruba o programa`() {
        val app = App(); app.getSharedPreferences("sessao", 0).edit().clear().commit(); app.getSharedPreferences("prefs", 0).edit().clear().putString("conversa.pref", "{\"rami\":{}}").commit(); assertFalse(app.mv.logado.value)
        var cs: Conversas? = null; SwingUtilities.invokeAndWait { cs = Conversas.de(app) } // na linha da janela, como no programa: ali a limpeza de quem saiu da conta roda na hora
        assertNull(cs!!.lista); assertNull(cs!!.pref, "o que era da conta anterior não fica")
    }
}
