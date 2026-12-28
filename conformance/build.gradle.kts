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
    description = "Measures the share of the Kotlin codegen box tests that Sora passes"
    classpath = files(directory.map { it.dir("classes").asFileTree })
    mainClass = "gg.sona.sora.conformance.Main"
    javaLauncher = javaToolchains.launcherFor(java.toolchain)
    outputs.upToDateWhen { false }
    jvmArgs("-Xmx2g", "-XX:+UseParallelGC", "--enable-native-access=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow")
    jvmArgumentProviders.add {
        val snapshotDirectory = directory.get().asFile
        listOf(
            "-Dsora.native.dir=$snapshotDirectory/native",
            "-Dsora.runtime.dir=$snapshotDirectory/runtime",
            "-Dsora.sysroot=${konan.get()}/dependencies/msys2-mingw-w64-x86_64-2",
            "-Dsora.kotlin.home=${konan.get()}/kotlin-native-prebuilt-windows-x86_64-2.4.21",
            "-Dsora.conformance.home=$project",
        )
    }
}
