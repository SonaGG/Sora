import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

plugins {
    kotlin("multiplatform") version "2.4.21" apply false
}

subprojects {
    plugins.apply("org.jetbrains.kotlin.multiplatform")
    extensions.configure<KotlinMultiplatformExtension> {
        val system = System.getProperty("os.name").lowercase()
        val isArm = System.getProperty("os.arch") in setOf("aarch64", "arm64")
        val host = when {
            system.startsWith("windows") -> mingwX64("host")
            system.startsWith("mac") -> if (isArm) macosArm64("host") else macosX64("host")
            else -> if (isArm) linuxArm64("host") else linuxX64("host")
        }
        host.binaries.executable { entryPoint = "smoke.main" }
    }
}
