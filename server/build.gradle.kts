plugins {
    id("sora.kotlin")
}

val driver = configurations.dependencyScope("driver")
val driverPath = configurations.resolvable("driverPath") { extendsFrom(driver.get()) }
val runtime = configurations.dependencyScope("runtime")
val runtimePath = configurations.resolvable("runtimePath") { extendsFrom(runtime.get()) }
val client = configurations.dependencyScope("client")
val clientPath = configurations.resolvable("clientPath") { extendsFrom(client.get()) }

dependencies {
    implementation(project(":compiler"))
    implementation(project(":client"))
    driver(project(":native:llvm", "nativeLibrary"))
    runtime(project(":native:runtime", "nativeLibrary"))
    client(project(":client"))
}

val konan = providers.systemProperty("user.home").map { "$it/.konan" }
val stockHome = providers.gradleProperty("sora.kotlin.home").orElse(konan.map { "$it/kotlin-native-prebuilt-windows-x86_64-2.4.21" })

tasks.register<gg.sona.sora.gradle.DistributionTask>("distribution") {
    group = "build"
    description = "Builds a Kotlin/Native home whose compiler is Sora"
    stock = stockHome
    sysroot = konan.map { "$it/dependencies/msys2-mingw-w64-x86_64-2" }
    javaHome = javaToolchains.launcherFor(java.toolchain).map { it.metadata.installationPath.asFile.path }
    clientJars.from(clientPath)
    serverJars.from(tasks.jar, configurations.runtimeClasspath)
    driverDirectory.from(driverPath)
    runtimeDirectory.from(runtimePath)
    outputDirectory = layout.buildDirectory.dir("distributions")
}
