import java.util.Properties

plugins {
    alias(libs.plugins.android.app)
    alias(libs.plugins.kotlin.compose)
}

// Chave de assinatura fora do git (veja docs/nativo/OPERACAO.md). Sem ela, só a versão de teste é gerada.
val assinatura = Properties().apply { rootProject.file("assinatura.properties").takeIf { it.exists() }?.inputStream()?.use(::load) }

android {
    namespace = "app.minhavida"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "app.minhavida"
        minSdk = 29
        targetSdk = 37
        // -Pmv.codigo e -Pmv.versao: a volta da troca. O Android não aceita versão menor por cima, então este mesmo app sai com número maior que o do novo (docs/nativo/PUBLICAR-NOVO.md)
        versionCode = providers.gradleProperty("mv.codigo").getOrElse("10").toInt()
        versionName = providers.gradleProperty("mv.versao").getOrElse("1.7.0")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "SERVIDOR", "\"https://minha-vida.minha-vida-app.workers.dev\"")
        manifestPlaceholders["servidorLocal"] = "false"
        buildConfigField("boolean", "TESTE", "false")
        buildConfigField("String", "APP", "\"\"") // quem é, para a volta do login e a atualização; o app novo é "novo"
        buildConfigField("int", "AVISOS", "2") // o que ele sabe mostrar em notificação; 3 = também lembrete, compromisso e VR (só o app novo)
    }
    signingConfigs {
        if (!assinatura.isEmpty) create("dono") {
            storeFile = file(assinatura.getProperty("arquivo"))
            storePassword = assinatura.getProperty("senha")
            keyAlias = assinatura.getProperty("nome")
            keyPassword = assinatura.getProperty("senha")
        }
    }
    buildTypes {
        debug {
            applicationIdSuffix = ".teste"
            // servidor do notebook pelo cabo: adb reverse tcp:8790 tcp:8790
            buildConfigField("String", "SERVIDOR", "\"http://127.0.0.1:8790\"")
            manifestPlaceholders["servidorLocal"] = "true"
            buildConfigField("boolean", "TESTE", "true")
        }
        // a versão de teste passada pelo mesmo encolhedor da final (R8): é nela que se prova o que vai para o celular
        create("prova") {
            initWith(getByName("debug"))
            isDebuggable = false; isMinifyEnabled = true; isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            matchingFallbacks += "release"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("dono")
        }
    }
    sourceSets.getByName("prova").setRoot("src/debug")
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { compose = true; buildConfig = true }
    androidResources { generateLocaleConfig = false; localeFilters += "pt" }
    testOptions.unitTests { isIncludeAndroidResources = true; all { fotografar(it) } }
    sourceSets.getByName("test").kotlin.directories.add("../fotos")
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

// O connector traz a tink de servidor; no Android vale a versão própria.
configurations.configureEach {
    resolutionStrategy.dependencySubstitution { substitute(module("com.google.crypto.tink:tink")).using(module("com.google.crypto.tink:tink-android:1.20.0")) }
}

// As telas olham o relógio: nos testes ele fica parado (../fotos/relogio.c), e a foto de amanhã é igual à de hoje. Só no notebook, que é onde as fotos rodam.
val noNotebook = File.separatorChar == '/' && System.getenv("CI") == null
val relogio = tasks.register<Exec>("relogio") { val c = rootProject.file("fotos/relogio.c"); val so = layout.buildDirectory.file("relogio.so").get().asFile; inputs.file(c); outputs.file(so); commandLine("gcc", "-shared", "-fPIC", "-O2", "-o", so.path, c.path, "-ldl") }

// Fotos sem emulador (docs/nativo/FOTOS.md): o normal é comparar; -Pmv.fotos=gravar troca as de referência.
fun fotografar(t: Test) {
    val gravar = providers.gradleProperty("mv.fotos").orNull == "gravar"
    t.systemProperty("roborazzi.test.record", gravar); t.systemProperty("roborazzi.test.verify", !gravar); t.inputs.files(fileTree("src/test") { include("*.txt") }, "../fotos/exemplo.json"); t.inputs.dir("src/test/fotos").optional().withPathSensitivity(PathSensitivity.RELATIVE)
    if (gravar) { t.outputs.upToDateWhen { false }; t.outputs.doNotCacheIf("gravar tem de rodar: as fotos não são saída declarada") { true } }
    t.maxHeapSize = "1g"
    if (noNotebook) { t.dependsOn(relogio); t.environment("LD_PRELOAD" to layout.buildDirectory.file("relogio.so").get().asFile.path, "TZ" to "America/Sao_Paulo") }
}

// Dados e arte do ZZZ: os mesmos do app web, copiados para dentro do APK.
val copiarZzz = tasks.register<Sync>("copiarZzz") { from(rootProject.file("../public/zzz")); into(layout.projectDirectory.dir("src/main/assets/zzz")) }
tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(copiarZzz) }

dependencies {
    implementation(project(":nucleo"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.core)
    implementation(libs.splash)
    implementation(libs.lifecycle)
    implementation(libs.work)
    implementation(libs.browser)
    implementation(libs.okhttp)
    implementation(libs.coil)
    implementation(libs.coil.okhttp)
    implementation(libs.coroutines.android)
    implementation(libs.push)
    implementation(libs.push.fcm)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test)
    androidTestImplementation(libs.test.junit)
    androidTestImplementation(libs.test.runner)
    debugImplementation(libs.compose.ui.test.manifest)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.work.teste)
    testImplementation(libs.fotos)
    testImplementation(libs.fotos.compose)
}
