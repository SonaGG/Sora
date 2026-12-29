plugins {
    kotlin("multiplatform") version "2.4.21"
    kotlin("plugin.compose") version "2.4.21"
}

kotlin {
    val isArm = System.getProperty("os.arch") in setOf("aarch64", "arm64")
    val compose = if (isArm) "1.13.0" else "1.10.3"
    val host = if (isArm) macosArm64("host") else macosX64("host")
    host.binaries.executable { entryPoint = "screen.main" }

    sourceSets.commonMain.dependencies {
        implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
        implementation("org.jetbrains.compose.ui:ui:$compose")
        implementation("org.jetbrains.compose.foundation:foundation:$compose")
    }
}
