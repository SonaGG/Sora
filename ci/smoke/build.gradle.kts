import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

plugins {
    kotlin("multiplatform") version "2.4.21"
}

kotlin {
    val system = System.getProperty("os.name").lowercase()
    val isArm = System.getProperty("os.arch") in setOf("aarch64", "arm64")
    val host: KotlinNativeTarget = when {
        system.startsWith("windows") -> mingwX64("host")
        system.startsWith("mac") -> if (isArm) macosArm64("host") else macosX64("host")
        else -> if (isArm) linuxArm64("host") else linuxX64("host")
    }
    host.binaries.executable { entryPoint = "smoke.main" }

    sourceSets.commonTest.dependencies {
        implementation(kotlin("test"))
    }
}
