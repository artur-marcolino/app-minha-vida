package app.minhavida.novo

import android.content.Context
import android.os.Looper
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import app.minhavida.App
import app.minhavida.dados.*
import app.minhavida.novo.agenda.AgendaViva
import app.minhavida.novo.agenda.EnviarAgenda
import app.minhavida.novo.notas.EnviarFotos
import app.minhavida.nucleo.*
import kotlinx.coroutines.*
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.*
import java.security.cert.Certificate
import java.util.*
import javax.crypto.KeyGeneratorSpi
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

/** O cofre de chaves do Android, de mentira: pode não responder (fora), como o de verdade faz às vezes, e conta as chaves que criou. */
object Cofre {
    @Volatile var fora = false; var criadas = 0; val chaves = HashMap<String, SecretKey>()
    class Guarda : KeyStoreSpi() {
        override fun engineLoad(s: InputStream?, p: CharArray?) {}
        override fun engineLoad(p: KeyStore.LoadStoreParameter?) {}
        override fun engineGetKey(a: String, p: CharArray?): Key? { if (fora) throw UnrecoverableKeyException("o cofre não respondeu"); return chaves[a] }
        override fun engineContainsAlias(a: String) = a in chaves
        override fun engineGetCertificateChain(a: String?): Array<Certificate>? = null
        override fun engineGetCertificate(a: String?): Certificate? = null
        override fun engineGetCreationDate(a: String?): Date? = null
        override fun engineSetKeyEntry(a: String?, k: Key?, p: CharArray?, c: Array<out Certificate>?) {}
        override fun engineSetKeyEntry(a: String?, k: ByteArray?, c: Array<out Certificate>?) {}
        override fun engineSetCertificateEntry(a: String?, c: Certificate?) {}
        override fun engineDeleteEntry(a: String?) {}
        override fun engineAliases(): Enumeration<String> = Collections.enumeration(chaves.keys)
        override fun engineSize() = chaves.size
        override fun engineIsKeyEntry(a: String?) = true
        override fun engineIsCertificateEntry(a: String?) = false
        override fun engineGetCertificateAlias(c: Certificate?): String? = null
        override fun engineStore(s: OutputStream?, p: CharArray?) {}
    }
    class Gera : KeyGeneratorSpi() {
        private var nome = ""
        override fun engineInit(r: SecureRandom?) {}
        override fun engineInit(p: java.security.spec.AlgorithmParameterSpec?, r: SecureRandom?) { nome = (p as android.security.keystore.KeyGenParameterSpec).keystoreAlias }
        override fun engineInit(t: Int, r: SecureRandom?) {}
        override fun engineGenerateKey(): SecretKey = SecretKeySpec(ByteArray(32).also(SecureRandom()::nextBytes), "AES").also { chaves[nome] = it; criadas++ }
    }
    val provedor = object : Provider("AndroidKeyStore", 1.0, "de mentira") { init { put("KeyStore.AndroidKeyStore", Guarda::class.java.name); put("KeyGenerator.AES", Gera::class.java.name) } }
}

/** O Android abre o app só para mandar o que ficou por enviar. Conta que não abre é diferente de conta que não existe: com as duas tratadas igual, o trabalho agendado saía da lista sem ter mandado. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [36], application = App::class)
class EnvioComOAppFechadoTest {
    private val app = RuntimeEnvironment.getApplication() as App; private val subiu = java.util.concurrent.CopyOnWriteArrayList<String>(); @Volatile private var responde = 200; private val pedidos = java.util.concurrent.CopyOnWriteArrayList<String>()
    @Before fun antes() { Security.removeProvider("AndroidKeyStore"); Security.addProvider(Cofre.provedor); Cofre.fora = false; Cofre.criadas = 0; Cofre.chaves.clear(); WorkManagerTestInitHelper.initializeTestWorkManager(app); renasce(); app.mv.sessao.token = "conta-de-mentira"; app.mv.prefs.edit().putString("eu", "{}").commit(); renasce(); assertTrue(app.mv.logado.value) }
    @After fun depois() { Security.removeProvider("AndroidKeyStore") }

    /** O processo morreu e o Android começou outro: tudo volta do disco. */
    private fun renasce() {
        shadowOf(Looper.getMainLooper()).idle(); app.mv.escopo.cancel(); val mv = Mv(app); App::class.java.getDeclaredField("mv").apply { isAccessible = true }.set(app, mv)
        // sem a conta o app não diz de onde vem, e o servidor recusa com 403 antes de olhar a sessão
        val c = okhttp3.OkHttpClient.Builder().addInterceptor { p -> val r = p.request(); val s = if (mv.sessao.token == null) { if (r.method == "GET") 401 else 403 } else responde; pedidos += r.url.encodedPath; if (s == 0) throw java.io.IOException("servidor fora")
            if (r.method != "GET" && s == 200) subiu += r.url.encodedPath.substringAfter("/api/")
            okhttp3.Response.Builder().request(r).protocol(okhttp3.Protocol.HTTP_1_1).code(s).message("x").body((if (s == 403) """{"error":{"code":"forbidden","message":"Origem não permitida."}}""" else if (r.method == "GET") """{"docs":{},"revs":{}}""" else """{"rev":1}""").toResponseBody()).build() }.build()
        for (n in listOf("cliente", "aoVivo")) Http::class.java.getDeclaredField(n).apply { isAccessible = true }.set(mv.http, c)
    }
    private inline fun <reified W : ListenableWorker> roda(tentativa: Int = 0): String = espera { (TestListenableWorkerBuilder<W>(app).setRunAttemptCount(tentativa).build() as androidx.work.CoroutineWorker).doWork().javaClass.simpleName }
    /** O envio passa pela linha principal, que aqui só anda quando se manda. */
    private fun <T> espera(f: suspend () -> T): T { val r = CoroutineScope(Dispatchers.IO).async { f() }; val fim = System.nanoTime() + 20_000_000_000; while (!r.isCompleted && System.nanoTime() < fim) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5) }; assertTrue("o envio não terminou", r.isCompleted); return runBlocking { r.await() } }
    private fun semRede(f: () -> Unit) { responde = 0; f(); responde = 200 }
    private fun disco(n: String) = File(app.filesDir, n).let { if (it.exists()) it.readText() else "" }

    @Test fun `com a chave falhando a nota e o gasto continuam por enviar, e sobem quando ela volta`() {
        semRede { app.mv.criar("notes", objeto("id" to "n1", "title" to "Pilha")); app.mv.criar("tx", objeto("id" to "g1", "v" to 10)); espera { app.mv.rodarSincronia() }; app.mv.sumiu() }
        Cofre.fora = true; renasce(); assertEquals(2, app.mv.sincronia.pendentes.value)
        assertEquals("Retry", roda<Enviar>()); assertEquals(emptyList<String>(), subiu.toList()); assertTrue("Pilha" in disco("docs/notes.json"))
        Cofre.fora = false; org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(2)); assertEquals("no mesmo processo", "Success", roda<Enviar>(1)); assertEquals(listOf("docs/notes", "docs/tx"), subiu.filter { it.startsWith("docs/") }); assertTrue("a tela de entrar tem de sair", app.mv.logado.value)
    }
    @Test fun `com a chave falhando o compromisso e a foto continuam por enviar`() {
        semRede { agenda().criar("a1", objeto("titulo" to "Dentista", "dia" to "2027-01-12")); app.mv.sumiu()
            File(app.filesDir, "notas-imagens").mkdirs(); File(app.filesDir, "notas-imagens/f1.jpg").writeBytes(ByteArray(3)); File(app.filesDir, "notas-fila").mkdirs(); Thread.sleep(300) }
        File(app.filesDir, "notas-fila").let { p -> ArmazemArquivos(p).run { gravar("imagens-fila", """{"ids":["f1"]}"""); descarregar() } }
        Cofre.fora = true; renasce(); pedidos.clear(); assertEquals("Retry", roda<EnviarAgenda>()); assertEquals("Retry", roda<EnviarFotos>()); assertEquals(emptyList<String>(), subiu.toList()); assertTrue("Dentista" in disco("agenda/agenda-fila.json"))
        assertEquals("sem a conta nada sai do aparelho", emptyList<String>(), pedidos.filter { it.startsWith("/api/") })
        Cofre.fora = false; org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(2)); assertEquals("no mesmo processo", "Success", roda<EnviarFotos>(1)); assertEquals("Success", roda<EnviarAgenda>(1)); assertTrue(subiu.toString(), "agenda/criar" in subiu && "notas/imagens/f1" in subiu)
    }
    @Test fun `ler a conta nunca cria uma chave nova por cima da dele`() {
        assertEquals(1, Cofre.criadas); val dele = HashMap(Cofre.chaves); Cofre.chaves.clear(); renasce(); assertNull(app.mv.sessao.token); assertEquals("criou outra chave só de ler", 1, Cofre.criadas)
        Cofre.chaves.putAll(dele); renasce(); assertEquals("conta-de-mentira", app.mv.sessao.token)
    }
    @Test fun `servidor fora por muitas horas nao faz o envio desistir`() {
        semRede { app.mv.criar("notes", objeto("id" to "n1", "title" to "Pilha")); assertEquals("Retry", roda<Enviar>(8)); assertEquals("Retry", roda<Enviar>(40)) }; assertEquals("Success", roda<Enviar>(41)); assertEquals(listOf("docs/notes"), subiu.filter { it.startsWith("docs/") })
    }
    private fun agenda(): AgendaSincronia { val a = AgendaViva.de(app.mv, app); shadowOf(Looper.getMainLooper()).idle(); return a.javaClass.getDeclaredField("sinc").apply { isAccessible = true }.get(a) as AgendaSincronia }
    @Test fun `sessao vencida guarda o compromisso que faltava enviar, e sair da conta apaga`() {
        val s = agenda()
        app.mv.prefs.edit().remove("eu").commit(); responde = 401; s.criar("a1", objeto("titulo" to "Dentista", "dia" to "2027-01-12")); espera { app.mv.rodarSincronia() }; espera { delay(200) }; assertFalse(app.mv.logado.value)
        assertEquals("a tela diz que está guardado aqui", 1, s.estado.value.naFila)
        app.mv.sessao.token = "outra"; responde = 200; assertEquals("Success", roda<EnviarAgenda>()); assertTrue("agenda/criar" in subiu)
        renasce(); val n = agenda(); responde = 0; n.criar("a1", objeto("titulo" to "Exame", "dia" to "2027-01-13")); assertEquals(1, n.estado.value.naFila); espera { app.mv.sair() }; espera { delay(200) }; assertEquals(0, n.estado.value.naFila)
    }
    /** O Android só avisa que o app saiu da tela cerca de um segundo depois. Morto nesse meio-tempo, nada ficava agendado. */
    @Test fun `a tentativa que falha com o app na tela ja deixa o envio agendado`() {
        fun lista(n: String = "enviar-garantia") = androidx.work.WorkManager.getInstance(app).getWorkInfosForUniqueWork(n).get().map { it.id to it.state.name }
        semRede { assertFalse(espera { app.mv.rodarSincronia() }); assertEquals("nada por mandar, nada agendado", 0, lista().size); app.mv.criar("notes", objeto("id" to "n1", "title" to "Pilha")); assertFalse(espera { app.mv.rodarSincronia() }); assertFalse(espera { app.mv.rodarSincronia() }) }
        val g = lista().single(); assertEquals("ENQUEUED", g.second); app.mv.sumiu(); val e = lista("enviar").single(); app.mv.sumiu()
        assertNotEquals("ao sair, o envio recomeça", e, lista("enviar").single { it.second == "ENQUEUED" }); assertEquals("a troca não mexe na garantia", listOf(g), lista())
    }
    /** O que a tela de entrar promete quando a chave não volta mais: ele entra outra vez e o que mudou sobe. */
    @Test fun `com a chave perdida, entrar outra vez manda o que estava guardado`() {
        semRede { app.mv.criar("notes", objeto("id" to "n1", "title" to "Pilha")); agenda().criar("a1", objeto("titulo" to "Dentista", "dia" to "2027-01-12")); espera { app.mv.rodarSincronia() }; app.mv.sumiu() }
        Cofre.chaves.clear(); renasce(); assertFalse(app.mv.logado.value); agenda(); espera { delay(200) }; assertEquals(emptyList<String>(), subiu.toList())
        Mv::class.java.getDeclaredMethod("entrou", String::class.java).apply { isAccessible = true }.invoke(app.mv, "conta-nova"); assertTrue(app.mv.logado.value); assertNull(app.mv.recadoLogin.value)
        assertEquals("Success", roda<Enviar>()); assertEquals("Success", roda<EnviarAgenda>()); assertEquals(1, subiu.count { it == "docs/notes" }); assertEquals(1, subiu.count { it == "agenda/criar" })
    }
    @Test fun `sem conta e sem nada a mandar o envio termina`() { espera { app.mv.sair() }; renasce(); assertEquals("Success", roda<Enviar>()) }
}
