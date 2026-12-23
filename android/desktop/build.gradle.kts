import org.jetbrains.compose.desktop.application.dsl.TargetFormat

// Versão de computador. Compila as MESMAS telas do app Android (../app/src/main/kotlin); a pasta "par" imita o pouco do Android que elas usam.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.desktop)
}
// -Pmv.versao e -Pmv.codigo existem para o teste de atualização do GitHub gerar um instalador "mais novo"
val versao = providers.gradleProperty("mv.versao").getOrElse("1.3.0")
val codigo = providers.gradleProperty("mv.codigo").getOrElse("4") // o mesmo versionCode do celular; precisa subir para o app oferecer a atualização
val noWindows = System.getProperty("os.name").startsWith("Windows")

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21) }
    sourceSets["main"].kotlin {
        srcDir("../app/src/main/kotlin")
        // cada um destes tem o seu par em src/main/kotlin, com "Pc" no nome
        exclude("app/minhavida/App.kt", "app/minhavida/MainActivity.kt", "app/minhavida/avisos/Avisos.kt", "app/minhavida/dados/Aparelho.kt", "app/minhavida/dados/Sessao.kt", "app/minhavida/dados/Atualizacao.kt", "app/minhavida/dados/ConversasVoz.kt")
    }
}
java { sourceCompatibility = JavaVersion.VERSION_21; targetCompatibility = JavaVersion.VERSION_21 }
sourceSets["main"].resources.srcDirs("../app/src/main/assets", "../app/src/main/res/font")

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
}
tasks.test {
    useJUnitPlatform()
    testLogging { events("passed", "failed", "skipped"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL; showStandardStreams = true }
}

// a arte do ZZZ é copiada para os assets pelo módulo do Android
tasks.named("processResources") { dependsOn(":app:copiarZzz") }

compose.desktop.application {
    mainClass = "app.minhavida.PrincipalKt"
    jvmArgs += listOf("-Xmx512m", "-Dmv.versao=$versao", "-Dmv.codigo=$codigo")
    nativeDistributions {
        targetFormats(TargetFormat.Deb, TargetFormat.Msi) // cada um só sai no próprio sistema
        packageName = if (noWindows) "Minha Vida" else "minha-vida"
        packageVersion = versao
        description = "Minha Vida"
        vendor = "Artur"
        modules("java.net.http", "jdk.httpserver", "jdk.unsupported")
        if (noWindows) modules("jdk.crypto.mscapi") // os certificados do Windows
        windows {
            iconFile.set(file("icone.ico")); menu = true; menuGroup = "Minha Vida"; shortcut = true
            installationPath = "Programs/Minha Vida" // com barra normal: a invertida se perde no caminho até o instalador. Dentro de %LOCALAPPDATA%; os dados ficam em ...\Minha Vida
            perUserInstall = true // sem pedir senha de administrador
            upgradeUuid = "6f0c0f5e-3b0a-4f0e-9c0b-6d5d1c7a2e41" // nunca mude: é por ele que a versão nova substitui a antiga
        }
        linux {
            iconFile.set(file("icone.png")); menuGroup = "Office"; appCategory = "utils"; shortcut = true
        }
    }
}
