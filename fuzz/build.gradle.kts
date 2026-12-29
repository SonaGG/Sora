plugins {
    id("sora.kotlin")
}

val driver = configurations.dependencyScope("driver")
val driverPath = configurations.resolvable("driverPath") { extendsFrom(driver.get()) }
val runtime = configurations.dependencyScope("runtime")
val runtimePath = configurations.resolvable("runtimePath") { extendsFrom(runtime.get()) }

dependencies {
    implementation(project(":compiler"))
    implementation(project(":codegen"))
    implementation(project(":conformance"))
    driver(project(":native:llvm", "nativeLibrary"))
    runtime(project(":native:runtime", "nativeLibrary"))
}

val snapshot = tasks.register<Sync>("snapshot") {
    into(layout.buildDirectory.dir("snapshot"))
    into("classes") {
        from(tasks.jar)
        from(configurations.runtimeClasspath)
    }
    into("native") { from(driverPath) }
    into("runtime") { from(runtimePath) }
}

tasks.register<JavaExec>("run") {
    val directory = layout.buildDirectory.dir("snapshot")
    val konan = providers.systemProperty("user.home").map { "$it/.konan" }
    val project = layout.projectDirectory.asFile
    dependsOn(snapshot)
    group = "verification"
    description = "Compares random programs compiled by the stock compiler and by Sora"
    classpath = files(directory.map { it.dir("classes").asFileTree })
    mainClass = "gg.sona.sora.fuzz.Main"
    javaLauncher = javaToolchains.launcherFor(java.toolchain)
    outputs.upToDateWhen { false }
    jvmArgs("-Xmx2g", "-XX:+UseParallelGC", "--enable-native-access=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow")
    jvmArgumentProviders.add {
        val snapshotDirectory = directory.get().asFile
        listOf(
            "-Dsora.native.dir=$snapshotDirectory/native",
            "-Dsora.runtime.dir=$snapshotDirectory/runtime",
            "-Dsora.dependencies=${konan.get()}/dependencies",
            "-Dsora.kotlin.home=${konan.get()}/kotlin-native-prebuilt-windows-x86_64-2.4.21",
            "-Dsora.fuzz.home=$project",
        )
    }
}
