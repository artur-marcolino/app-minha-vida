plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
dependencies {
    api(libs.serialization)
    api(libs.coroutines)
    testImplementation(kotlin("test"))
    testImplementation(libs.coroutines.test)
}
tasks.test {
    useJUnitPlatform()
    environment("MV_TESTE_URL", System.getenv("MV_TESTE_URL") ?: "")
    inputs.property("servidor", System.getenv("MV_TESTE_URL") ?: "")
    testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
