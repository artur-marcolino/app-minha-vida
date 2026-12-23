import org.jetbrains.compose.desktop.application.dsl.TargetFormat

// Versão de computador. Compila as MESMAS telas do app Android (../app/src/main/kotlin); a pasta "par" imita o pouco do Android que elas usam.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.desktop)
}
val versao = "1.1.0"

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
}

// a arte do ZZZ é copiada para os assets pelo módulo do Android
tasks.named("processResources") { dependsOn(":app:copiarZzz") }

compose.desktop.application {
    mainClass = "app.minhavida.PrincipalKt"
    jvmArgs += listOf("-Xmx512m", "-Dmv.versao=$versao")
    nativeDistributions {
        targetFormats(TargetFormat.Deb)
        packageName = "minha-vida"
        packageVersion = versao
        description = "Minha Vida"
        vendor = "Artur"
        modules("java.net.http", "jdk.httpserver", "jdk.unsupported")
        linux {
            iconFile.set(file("icone.png")); menuGroup = "Office"; appCategory = "utils"; shortcut = true
        }
    }
}
