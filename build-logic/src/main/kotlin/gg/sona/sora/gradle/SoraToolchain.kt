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

    private val kotlinVersion: Provider<String> = providers.gradleProperty("sora.kotlin.versions").map { it.substringAfterLast(',') }

    private val libraryVersion: Provider<Int> by lazy { kotlinNative.map { it.substringAfterLast('-').split('.')[1].toInt() } }

    val testLanguage: Provider<String> by lazy { libraryVersion.map { "2.$it" } }

    val previousLanguage: Provider<String> by lazy { libraryVersion.map { "2.${it - 1}" } }

    val unitesSetup: Provider<Boolean> by lazy { libraryVersion.map { it >= 5 } }

    val kotlinNative: Provider<String> = providers.gradleProperty("sora.kotlin.home").orElse(konan.zip(kotlinVersion) { directory, version -> "$directory/${host.kotlinNativeDirectory(version)}" })

    val targets: Provider<List<RuntimePlatform>> = providers.gradleProperty("sora.targets")
        .map { names -> names.split(',').map { RuntimePlatform.valueOf(it.trim().uppercase().replace('-', '_')) } }
        .orElse(host.defaultTargets)

    val testTargets: Provider<List<RuntimePlatform>> by lazy {
        targets.zip(libraryVersion) { platforms, version -> if (version >= 5) platforms - RuntimePlatform.MACOS_X64 else platforms }
    }

    private val appleSdk: Provider<String> by lazy {
        providers.exec { commandLine("xcrun", "--sdk", "macosx", "--show-sdk-path") }.standardOutput.asText.map(String::trim)
    }

    fun sysroot(platform: RuntimePlatform): Provider<String> =
        if (platform.isMac) appleSdk else dependencies.map { "$it/${platform.sysroot}" }

    fun compilerFlags(platform: RuntimePlatform): Provider<List<String>> =
        dependencies.zip(sysroot(platform)) { directory, root -> platform.toolchainFlags(directory) + "--sysroot=$root" }

    val interopKlibs: Provider<String> = providers.gradleProperty("sora.interop.klibs")

    val linuxDistribution: Provider<String> = providers.gradleProperty("sora.wsl.distribution").orElse("Ubuntu")

    private val emulators: Provider<Map<String, String>> = providers.gradlePropertiesPrefixedBy("sora.emulator.")

    fun properties(): List<String> = emulators.get().map { (name, command) -> "-D$name=$command" } + listOf(
        "-Dsora.dependencies=${dependencies.get()}",
        "-Dsora.kotlin.home=${kotlinNative.get()}",
        "-Dsora.llvm.home=${llvm.get()}",
        "-Dsora.host.klib=${host.runtime.klibName}",
    )
}
