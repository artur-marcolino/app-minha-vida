import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import java.net.URI
import java.security.MessageDigest
import java.util.zip.ZipFile

// Versão de computador. Compila as MESMAS telas do app Android (../app/src/main/kotlin); a pasta "par" imita o pouco do Android que elas usam.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.desktop)
}
// -Pmv.versao e -Pmv.codigo existem para o teste de atualização do GitHub gerar um instalador "mais novo"
// Sem opção sai o que está no ar: as telas novas com o nome, a pasta de dados, o login e o código de troca de sempre. -Pmv.troca=0: as telas antigas, para a volta (docs/nativo/PUBLICAR-NOVO.md).
// -Pmv.novo=1: o de teste, "Minha Vida Novo", num instalador só dele, que fica AO LADO: outro nome, outra pasta, outro atalho e outro código de troca.
val novo = providers.gradleProperty("mv.novo").orNull == "1"
val troca = !novo && providers.gradleProperty("mv.troca").orNull != "0"
val versao = if (novo) "2.0.0-teste.2" else if (troca) providers.gradleProperty("mv.versao").getOrElse("2.5.2") else providers.gradleProperty("mv.versao").getOrElse("1.7.0")
val codigo = if (novo) "2" else if (troca) providers.gradleProperty("mv.codigo").getOrElse("22") else providers.gradleProperty("mv.codigo").getOrElse("10") // o mesmo versionCode do celular; precisa subir para o app oferecer a atualização
val noWindows = System.getProperty("os.name").startsWith("Windows")

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21) }
    sourceSets["main"].kotlin {
        srcDir("../app/src/main/kotlin")
        srcDir("../novo/src/comum/kotlin") // as telas do app novo (docs/nativo/PECAS-NOVAS.md): compilam aqui desde já
        // cada um destes tem o seu par em src/main/kotlin, com "Pc" no nome
        exclude("app/minhavida/App.kt", "app/minhavida/MainActivity.kt", "app/minhavida/avisos/Avisos.kt", "app/minhavida/dados/Aparelho.kt", "app/minhavida/dados/Sessao.kt", "app/minhavida/dados/Atualizacao.kt", "app/minhavida/dados/ConversasVoz.kt", "app/minhavida/dados/VozAndroid.kt")
    }
}
java { sourceCompatibility = JavaVersion.VERSION_21; targetCompatibility = JavaVersion.VERSION_21 }
sourceSets["main"].resources.srcDirs("../app/src/main/assets", "../app/src/main/res/font", "../novo/src/comum/assets", "../novo/src/main/res/font")

dependencies {
    implementation(project(":nucleo"))
    implementation(compose.desktop.currentOs)
    implementation(libs.pc.material3)
    implementation(libs.pc.lifecycle)
    implementation(libs.okhttp)
    implementation(libs.coil)
    implementation(libs.coil.okhttp)
    implementation(libs.coroutines.swing)
    implementation(libs.jna)
    testImplementation(kotlin("test"))
    testImplementation(libs.fotos.pc)
}
sourceSets["test"].kotlin.srcDir("../novo/src/cenas/kotlin")
sourceSets["test"].kotlin.srcDir("../fotos") // a cena das fotos, a mesma do celular (docs/nativo/FOTOS.md)
val noNotebook = File.separatorChar == '/' && System.getenv("CI") == null
val relogio = tasks.register<Exec>("relogio") { val c = rootProject.file("fotos/relogio.c"); val so = layout.buildDirectory.file("relogio.so").get().asFile; inputs.file(c); outputs.file(so); commandLine("gcc", "-shared", "-fPIC", "-O2", "-o", so.path, c.path, "-ldl") }
// o que uma rodada deixou não entra na outra. Tarefa à parte, e não um doFirst: a ação levaria junto este arquivo inteiro, e subir o número da versão refaria todas as provas
val limparPastas = tasks.register<Delete>("limparPastas") { delete(fileTree(layout.buildDirectory.dir("tmp/test"))) }
tasks.test {
    dependsOn(limparPastas); useJUnitPlatform()
    val gravar = providers.gradleProperty("mv.fotos").orNull == "gravar"
    systemProperty("roborazzi.test.record", gravar); systemProperty("roborazzi.test.verify", !gravar); inputs.dir("src/test/fotos").optional().withPathSensitivity(PathSensitivity.RELATIVE)
    if (gravar) { outputs.upToDateWhen { false }; outputs.doNotCacheIf("gravar tem de rodar: as fotos não são saída declarada") { true } }
    inputs.file("../fotos/exemplo.json").withPathSensitivity(PathSensitivity.RELATIVE)
    if (noNotebook) { dependsOn(relogio); environment("LD_PRELOAD" to layout.buildDirectory.file("relogio.so").get().asFile.path, "TZ" to "America/Sao_Paulo") } // relógio parado, como nas fotos do celular
    setForkEvery(1) // cada classe no seu processo: o endereço do servidor é lido uma vez só
    // várias ao mesmo tempo no notebook, cada uma com a sua pasta (../fotos/relogio.c). No GitHub e no Windows não há relogio.c: uma por vez, como sempre
    if (noNotebook) maxParallelForks = providers.gradleProperty("mv.juntas").getOrElse("3").toInt() // com 4 não ficou mais rápido: falta memória, não processador
    environment("MV_PASTA", temporaryDir.path) // também no Windows: sem isto as provas gravam na pasta do programa instalado, e ele abre com a sessão inventada delas
    if (File.separatorChar == '/') { environment("PATH", "$projectDir/src/test/sem-animacao" + File.pathSeparator + System.getenv("PATH")); environment("SKIKO_RENDER_API", "SOFTWARE") } // as fotos só rodam no Linux
    testLogging { events("passed", "failed", "skipped"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL; showStandardStreams = true }
}

// a arte do ZZZ é copiada para os assets pelo módulo do Android
tasks.named("processResources") { dependsOn(":app:copiarZzz") }

// O programa que mostra uma página HTML com o WebView2 do Windows (src/main/pagina/Pagina.cs). O compilador é o que vem em todo Windows; as duas peças da Microsoft vêm do NuGet, conferidas pela soma.
val WEBVIEW2 = "1.0.4443.33"; val SOMA_WEBVIEW2 = "a570cb0767db31c525040c4f889aa32cedbd71ff92d5fc2e0e98b85f9530d44b"
val montarPagina = tasks.register("montarPagina") {
    val cs = file("src/main/pagina/Pagina.cs"); val sai = layout.buildDirectory.dir("pagina"); val guarda = File(gradle.gradleUserHomeDir, "webview2/$WEBVIEW2.nupkg"); val versaoDele = WEBVIEW2; val somaDele = SOMA_WEBVIEW2; val vale = noWindows; val icone = file("icone.ico")
    inputs.files(cs, icone); inputs.property("webview2", versaoDele); outputs.dir(sai)
    doLast {
        val d = sai.get().asFile.resolve("windows"); d.deleteRecursively(); d.mkdirs(); if (!vale) return@doLast
        fun soma(f: File) = MessageDigest.getInstance("SHA-256").digest(f.readBytes()).joinToString("") { "%02x".format(it) }
        if (!guarda.exists() || soma(guarda) != somaDele) { guarda.parentFile.mkdirs(); URI("https://api.nuget.org/v3-flatcontainer/microsoft.web.webview2/$versaoDele/microsoft.web.webview2.$versaoDele.nupkg").toURL().openStream().use { i -> guarda.outputStream().use { i.copyTo(it) } } }
        check(soma(guarda) == somaDele) { "o WebView2 baixado não é o esperado" }
        ZipFile(guarda).use { z -> for ((de, para) in listOf("lib/net462/Microsoft.Web.WebView2.Core.dll" to "Microsoft.Web.WebView2.Core.dll", "runtimes/win-x64/native/WebView2Loader.dll" to "WebView2Loader.dll", "LICENSE.txt" to "WebView2-LICENSE.txt")) z.getInputStream(z.getEntry(de)).use { i -> d.resolve(para).outputStream().use { i.copyTo(it) } } }
        val p = ProcessBuilder(System.getenv("SystemRoot") + "\\Microsoft.NET\\Framework64\\v4.0.30319\\csc.exe", "/nologo", "/optimize", "/platform:x64", "/target:winexe", "/codepage:65001", "/win32icon:${icone.path}", "/r:System.Windows.Forms.dll", "/r:System.Drawing.dll", "/r:${d.resolve("Microsoft.Web.WebView2.Core.dll")}", "/out:${d.resolve("pagina.exe")}", cs.path).redirectErrorStream(true).start()
        val t = p.inputStream.bufferedReader().readText(); check(p.waitFor() == 0) { t }
    }
}
tasks.matching { it.name == "prepareAppResources" }.configureEach { dependsOn(montarPagina) }

compose.desktop.application {
    mainClass = "app.minhavida.PrincipalKt"
    // a placa guarda o que já desenhou, em blocos que dobram e não voltam: sem teto eram 256 MB de cache, e o programa chegou a 743 MB na placa. Medidas em docs/nativo/MEMORIA-PC.md; o limite, em roteiros/memoria.ps1
    // o coletor do Java reservava 13 ajudantes num processador de 12 linhas, com 12 MB só para eles; com 4 + 1 as pausas são as mesmas
    jvmArgs += listOf("-Dskiko.gpu.resourceCacheLimit=48M", "-XX:ParallelGCThreads=4", "-XX:ConcGCThreads=1")
    jvmArgs += listOfNotNull("-Xmx512m", "-Dmv.versao=$versao", "-Dmv.codigo=$codigo", if (novo) "-Dmv.novo=1" else if (troca) "-Dmv.troca=1" else null)
    nativeDistributions {
        appResourcesRootDir.set(layout.buildDirectory.dir("pagina"))
        targetFormats(TargetFormat.Deb, TargetFormat.Msi) // cada um só sai no próprio sistema
        packageName = (if (noWindows) "Minha Vida" else "minha-vida") + if (!novo) "" else if (noWindows) " Novo" else "-novo"
        packageVersion = if (novo) "2.0.2" else versao // o instalador só aceita números: 2.0.N é o 2.0.0-teste.N, e precisa subir a cada entrega
        description = if (novo) "Minha Vida Novo" else "Minha Vida"
        vendor = "Artur"
        modules("java.net.http", "jdk.httpserver", "jdk.unsupported")
        if (noWindows) modules("jdk.crypto.mscapi") // os certificados do Windows
        windows {
            iconFile.set(file("icone.ico")); menu = true; menuGroup = if (novo) "Minha Vida Novo" else "Minha Vida"; shortcut = true
            // o programa vai para %LOCALAPPDATA%\Minha Vida (o gerador não aceita subpasta em instalação de um usuário só); os dados, para ...\Minha Vida Dados
            perUserInstall = true // sem pedir senha de administrador
            upgradeUuid = if (novo) "d43b0fc7-db1a-40c8-8ac0-04dac56bf7fe" else "6f0c0f5e-3b0a-4f0e-9c0b-6d5d1c7a2e41" // nunca mude nenhum dos dois: é por ele que a versão nova substitui a antiga
        }
        linux {
            iconFile.set(file("icone.png")); menuGroup = "Office"; appCategory = "utils"; shortcut = true
        }
    }
}
