import gg.sona.sora.gradle.DistributionTask
import gg.sona.sora.gradle.HostFiles
import gg.sona.sora.gradle.SoraToolchain

plugins {
    id("sora.kotlin")
    id("sora.publish")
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

val toolchain = SoraToolchain(providers)

tasks.register<DistributionTask>("distribution") {
    group = "build"
    description = "Builds a Kotlin/Native home whose compiler is Sora"
    stock = toolchain.kotlinNative
    dependencies = toolchain.dependencies
    javaHome = javaToolchains.launcherFor(java.toolchain).map { it.metadata.installationPath.asFile.path }
    clientJars.from(clientPath)
    serverJars.from(tasks.jar, configurations.runtimeClasspath)
    driverDirectory.from(driverPath)
    runtimeDirectory.from(runtimePath)
    outputDirectory = layout.buildDirectory.dir("distributions")
}

val archives = tasks.register("archives") {
    group = "build"
    description = "Packs Sora for every host whose driver and runtime are in the directory sora.hosts"
}

fun AbstractArchiveTask.pack(host: String, driver: Any, runtimes: List<Any>) {
    archiveBaseName = "sora"
    archiveClassifier = host
    destinationDirectory = layout.buildDirectory.dir("archives")
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
    into("sora-$version")
    from(layout.settingsDirectory) { include("LICENSE.md", "NOTICE.md", "licenses/**") }
    into("bin") {
        from("src/main/scripts") { include(if (host.startsWith("windows")) "sora.bat" else "sora") }
        filePermissions { unix("755") }
    }
    into("client") {
        from(clientPath) { rename("kotlin-stdlib-.*", "kotlin-stdlib.jar") }
    }
    into("server") { from(tasks.jar, configurations.runtimeClasspath) }
    into("native") { from(driver) }
    into("runtime") { from(runtimes) }
}

fun archive(host: String, driver: Any, runtimes: List<Any>): TaskProvider<out AbstractArchiveTask> {
    val name = "archive" + host.split('-').joinToString("") { it.replaceFirstChar(Char::uppercase) }
    return if (host.startsWith("windows")) {
        tasks.register<Zip>(name) { pack(host, driver, runtimes) }
    } else {
        tasks.register<Tar>(name) {
            pack(host, driver, runtimes)
            compression = Compression.GZIP
            archiveExtension = "tar.gz"
        }
    }
}

val hosts = providers.gradleProperty("sora.hosts").map { HostFiles(file(it)) }.orNull
val testedRuntimes = hosts?.names.orEmpty().map { host -> fileTree(hosts!!.libraries(host)) { include("$host/**") } }
val packed = hosts?.names?.associateWith { archive(it, hosts.driver(it), testedRuntimes) }
    ?: toolchain.host.runtime.directory.let { mapOf(it to archive(it, driverPath, listOf(runtimePath))) }
archives.configure { dependsOn(packed.values) }

val published = packed.entries.groupBy({ if (it.key.startsWith("macos")) "distribution-macos" else "distribution" }, { it.value })
for ((name, files) in published) {
    publishing.publications.register<MavenPublication>(name) { files.forEach { artifact(it) } }
}
