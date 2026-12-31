package app.minhavida.novo

import android.content.*
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import app.minhavida.App
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import org.junit.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.robolectric.*
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.io.FileNotFoundException

/** Colar na caixa da conversa: a imagem vira anexo e o texto que veio junto entra escrito. */
class ColarNaCaixaTest(escuro: Boolean) : FotoDoNovo(escuro) {
    private val app get() = RuntimeEnvironment.getApplication() as App
    @Before fun outraVez() { Conversas::class.java.getDeclaredField("unica").apply { isAccessible = true }.set(null, null) }
    private fun abre() {
        semRede(app, ::SERVIDOR_DE_FOTO); val a = Aparencia(app, app.mv.prefs); tela.mainClock.autoAdvance = false
        Robolectric.setupContentProvider(FotosDeFora::class.java, "de.fora")
        tela.setContent { CompositionLocalProvider(LocalMv provides app.mv) { ComAparencia(a) { c = rememberCasca(AREAS, "chat/inicio"); CascaCelular(c) { MenuDaVitrine(it) } } } }; anda(40)
    }
    private fun cola(d: ClipData) {
        app.getSystemService(ClipboardManager::class.java).setPrimaryClip(d)
        tela.onNode(hasSetTextAction()).performSemanticsAction(SemanticsActions.PasteText) { it() }
        repeat(20) { Thread.sleep(20); shadowOf(android.os.Looper.getMainLooper()).idle(); anda(3) }
    }
    private val caixa get() = c.topo.escrito.text.toString()
    private fun item(texto: String?, nome: String) = ClipData("x", arrayOf("text/plain", "image/png"), ClipData.Item(texto, null, Uri.parse("content://de.fora/$nome")))

    @Test fun fotoComLegenda() { abre(); cola(item("olha a foto", "foto.png")); assertEquals("olha a foto", caixa); assertEquals(1, tela.onAllNodesWithContentDescription("Tirar", substring = true).fetchSemanticsNodes().size) }
    /** A primeira mensagem não troca de tela: a conversa nasce no lugar, e o que ele cola depois é dela. */
    @Test fun depoisQueAConversaNasce() { abre(); c.topo.virar("chat/conversa", "id" to "viagem"); anda(40); cola(item(null, "foto.png")); val cs = Conversas.de(app); assertEquals("na que nasceu", 1, cs.aberta("viagem").anexos.size); assertEquals("na de antes", 0, cs.aberta("").anexos.size) }
    @Test fun aQueSumiu() { abre(); cola(item(null, "sumiu.png")); assertTrue(c.avisoAtual?.texto.orEmpty(), c.avisoAtual?.texto.orEmpty().startsWith("Não consegui abrir")) }
}

class FotosDeFora : ContentProvider() {
    override fun onCreate() = true
    override fun getType(u: Uri) = "image/png"
    override fun openFile(u: Uri, m: String): ParcelFileDescriptor { if ("sumiu" in u.path!!) throw FileNotFoundException("sumiu.png"); val f = File(context!!.cacheDir, "f.png"); f.writeBytes(ByteArray(900) { 7 }); return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY) }
    override fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor? = null
    override fun insert(u: Uri, v: ContentValues?): Uri? = null
    override fun delete(u: Uri, s: String?, a: Array<String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
}
