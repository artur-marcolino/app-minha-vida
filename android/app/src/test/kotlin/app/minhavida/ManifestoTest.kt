package app.minhavida

import android.app.Application
import android.content.*
import android.content.pm.*
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config
import java.io.File

/**
 * O contrato do app com o Android: permissões, telas, serviços e quem pode chamá-los, como ficam depois de juntar o manifesto das bibliotecas.
 * Mudou de propósito? Confira a diferença e atualize src/test/manifesto.txt no mesmo commit. Uma biblioteca nova que pede permissão também aparece aqui.
 */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [36], application = Application::class)
class ManifestoTest {
    @Test fun contratoComOAndroid() {
        val c = RuntimeEnvironment.getApplication(); val pm = c.packageManager; val p = c.packageName
        val tudo = PackageManager.GET_PERMISSIONS or PackageManager.GET_ACTIVITIES or PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS or PackageManager.GET_PROVIDERS or PackageManager.MATCH_DISABLED_COMPONENTS
        val i = pm.getPackageInfo(p, tudo); val a = i.applicationInfo!!
        fun nome(x: ComponentInfo) = "${x.name} aberto=${x.exported}"
        val linhas = buildList {
            i.requestedPermissions.orEmpty().forEach { add("permissão $it") }
            i.activities.orEmpty().forEach { add("tela ${nome(it)} modo=${it.launchMode} teclado=${it.softInputMode} gira=${it.configChanges}") }
            i.services.orEmpty().forEach { add("serviço ${nome(it)}") }; i.receivers.orEmpty().forEach { add("receptor ${nome(it)}") }
            i.providers.orEmpty().forEach { add("arquivos ${nome(it)} em ${it.authority} empresta=${it.grantUriPermissions}") }
            add("cópia de segurança do Android=${a.flags and ApplicationInfo.FLAG_ALLOW_BACKUP != 0}")
            for ((n, x) in listOf("ícone" to Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), "volta do login" to Intent(Intent.ACTION_VIEW, android.net.Uri.parse("app.minhavida:/entrar?codigo=1")).addCategory(Intent.CATEGORY_BROWSABLE)))
                add("$n abre ${pm.queryIntentActivities(x.setPackage(p), 0).map { it.activityInfo.name }}")
            add("push chega em ${pm.queryIntentServices(Intent("org.unifiedpush.android.connector.PUSH_EVENT").setPackage(p), 0).map { it.serviceInfo.name }}")
        }.sorted().joinToString("\n", postfix = "\n")
        val f = File("src/test/manifesto.txt"); if (System.getProperty("roborazzi.test.record") == "true") f.writeText(linhas)
        assertEquals("o contrato com o Android mudou: confira e atualize src/test/manifesto.txt", f.readText(), linhas)
    }
}
