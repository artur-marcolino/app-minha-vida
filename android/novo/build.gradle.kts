import java.util.Properties

// O app que está no ar desde a 2.0.0 (docs/nativo/PECAS-NOVAS.md). O módulo :app é o de sempre, guardado para a volta.
// Dados, rede, conversas, voz e avisos são os MESMOS arquivos dos dois (../app/src/main/kotlin/.../dados e avisos). As telas novas ficam em src/comum e o computador também as compila.
plugins {
    alias(libs.plugins.android.app)
    alias(libs.plugins.kotlin.compose)
}
val assinatura = Properties().apply { rootProject.file("assinatura.properties").takeIf { it.exists() }?.inputStream()?.use(::load) }

// O identificador, o login e o nome são os que o Artur já tinha: entra por cima do que está no celular. -Pmv.novo=1: o de teste ("Vida teste"), que instala ao lado (docs/nativo/PUBLICAR-NOVO.md).
val troca = providers.gradleProperty("mv.novo").orNull != "1"
val quem = if (troca) "app.minhavida" else "app.minhavida.novo"

android {
    namespace = "app.minhavida"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = quem
        minSdk = 29
        targetSdk = 37
        versionCode = if (troca) providers.gradleProperty("mv.codigo").getOrElse("16").toInt() else 2 // cada um na sua contagem: 11 vem depois da 1.7.0 (10); o de teste sobe a cada arquivo que vai para o celular
        versionName = if (troca) providers.gradleProperty("mv.versao").getOrElse("2.3.0") else "2.0.0-teste.2"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "SERVIDOR", "\"https://minha-vida.minha-vida-app.workers.dev\"")
        buildConfigField("boolean", "TESTE", "false")
        buildConfigField("String", "APP", if (troca) "\"\"" else "\"novo\"") // quem é, para a volta do login e a atualização; o app atual é ""
        buildConfigField("String", "ESQUEMA", "\"$quem\"") // a volta do login
        buildConfigField("int", "AVISOS", "3") // mostra lembrete, compromisso e VR
        manifestPlaceholders["servidorLocal"] = "false"; manifestPlaceholders["esquema"] = quem; manifestPlaceholders["nome"] = if (troca) "Minha Vida" else "Vida teste" // curto: "Minha Vida Novo" aparecia cortado, igual ao do atual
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
            buildConfigField("String", "SERVIDOR", "\"http://127.0.0.1:8790\"")
            buildConfigField("boolean", "TESTE", "true")
            manifestPlaceholders["servidorLocal"] = "true"; manifestPlaceholders["nome"] = "Novo (prova)"
        }
        // a de teste passada pelo mesmo encolhedor da final (R8): é nela que se prova e se mede o que vai para o celular
        create("prova") {
            initWith(getByName("debug"))
            isDebuggable = false; isMinifyEnabled = true; isShrinkResources = true; isProfileable = true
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
    sourceSets.getByName("main") {
        kotlin.directories.addAll(listOf("src/comum/kotlin", "../app/src/main/kotlin/app/minhavida/dados", "../app/src/main/kotlin/app/minhavida/avisos"))
        assets.directories.add("src/comum/assets")
    }
    sourceSets.getByName("prova").setRoot("src/debug")
    for (n in listOf("debug", "prova")) sourceSets.getByName(n).kotlin.directories.addAll(listOf("../app/src/debug/kotlin", "src/cenas/kotlin")) // as mãos dos roteiros (Digitar.kt) e a vitrine das peças
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { compose = true; buildConfig = true }
    androidResources { generateLocaleConfig = false; localeFilters += "pt" }
    testOptions.unitTests { isIncludeAndroidResources = true; all { fotografar(it) } }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}
// O número da versão vive dentro do código compilado: sem isto, subir a versão para publicar refazia todas as provas do celular por causa de um número.
// Só o de teste (debug) fica com um número parado; o assinado, que é o que o ensaio de atualização confere, leva o de verdade. Pediu um número por -Pmv.versao? Vale o pedido.
if (troca && !providers.gradleProperty("mv.versao").isPresent && !providers.gradleProperty("mv.codigo").isPresent) androidComponents.onVariants(androidComponents.selector().withBuildType("debug")) { v -> v.outputs.forEach { it.versionCode.set(11); it.versionName.set("2.0.0") } }
configurations.configureEach {
    resolutionStrategy.dependencySubstitution { substitute(module("com.google.crypto.tink:tink")).using(module("com.google.crypto.tink:tink-android:1.20.0")) }
}

// Fotos sem emulador, como as do app atual (docs/nativo/FOTOS.md): o normal é comparar; -Pmv.fotos=gravar troca as de referência. O relógio fica parado.
val noNotebook = File.separatorChar == '/' && System.getenv("CI") == null
val relogio = tasks.register<Exec>("relogio") { val c = rootProject.file("fotos/relogio.c"); val so = layout.buildDirectory.file("relogio.so").get().asFile; inputs.file(c); outputs.file(so); commandLine("gcc", "-shared", "-fPIC", "-O2", "-o", so.path, c.path, "-ldl") }
fun fotografar(t: Test) {
    val gravar = providers.gradleProperty("mv.fotos").orNull == "gravar"
    t.systemProperty("roborazzi.test.record", gravar); t.systemProperty("roborazzi.test.verify", !gravar); t.inputs.files(fileTree("src/test/fotos")).withPathSensitivity(PathSensitivity.RELATIVE)
    if (gravar) { t.outputs.upToDateWhen { false }; t.outputs.doNotCacheIf("gravar tem de rodar: as fotos não são saída declarada") { true } }
    t.maxHeapSize = "1g"
    if (noNotebook) { t.dependsOn(relogio); t.environment("LD_PRELOAD" to layout.buildDirectory.file("relogio.so").get().asFile.path, "TZ" to "America/Sao_Paulo") }
}

dependencies {
    implementation(project(":nucleo"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.activity.compose)
    implementation(libs.core)
    implementation(libs.splash)
    implementation(libs.lifecycle)
    implementation(libs.work)
    implementation(libs.browser)
    implementation(libs.webkit) // as travas da página HTML da conversa (PaginaNoCelular.kt)
    implementation(libs.okhttp)
    implementation(libs.coil)
    implementation(libs.coil.okhttp)
    implementation(libs.coroutines.android)
    implementation(libs.push)
    implementation(libs.push.fcm)
    debugImplementation(libs.compose.ui.test.manifest)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.work.teste)
    testImplementation(libs.fotos)
    testImplementation(libs.fotos.compose)
}
