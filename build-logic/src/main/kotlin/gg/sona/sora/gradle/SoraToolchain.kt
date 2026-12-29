package gg.sona.sora.gradle

import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory

class SoraToolchain(private val providers: ProviderFactory) {
    val host: HostPlatform = HostPlatform.current

    val konan: Provider<String> = providers.gradleProperty("sora.konan.home")
        .orElse(providers.systemProperty("user.home").map { "$it/.konan" })
        .map { it.replace('\\', '/') }

    val dependencies: Provider<String> = konan.map { "$it/dependencies" }

    val llvm: Provider<String> = providers.gradleProperty("sora.llvm.home").orElse(dependencies.map { "$it/${host.llvm}" })

    val kotlinNative: Provider<String> = providers.gradleProperty("sora.kotlin.home").orElse(konan.map { "$it/${host.kotlinNativeDirectory}" })

    val targets: Provider<List<RuntimePlatform>> = providers.gradleProperty("sora.targets")
        .map { names -> names.split(',').map { RuntimePlatform.valueOf(it.trim().uppercase().replace('-', '_')) } }
        .orElse(host.defaultTargets)

    val linuxDistribution: Provider<String> = providers.gradleProperty("sora.wsl.distribution").orElse("Ubuntu")

    fun properties(): List<String> = listOf(
        "-Dsora.dependencies=${dependencies.get()}",
        "-Dsora.kotlin.home=${kotlinNative.get()}",
        "-Dsora.llvm.home=${llvm.get()}",
        "-Dsora.host.klib=${host.runtime.klibName}",
    )
}
