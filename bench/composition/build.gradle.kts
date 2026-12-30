plugins {
    kotlin("multiplatform") version "2.4.21"
    kotlin("plugin.compose") version "2.4.21"
}

kotlin {
    val host = if (System.getProperty("os.name").startsWith("Windows")) mingwX64("host") else linuxX64("host")
    host.binaries.executable { entryPoint = "composition.main" }

    sourceSets.commonMain.dependencies {
        implementation("org.jetbrains.compose.runtime:runtime:1.12.1")
        implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
    }
}
