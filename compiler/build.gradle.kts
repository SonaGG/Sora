import gg.sona.sora.gradle.SoraToolchain
import gg.sona.sora.gradle.TestInteropTask
import gg.sona.sora.gradle.TestProgramsTask

plugins {
    id("sora.library")
    application
}

val driver = configurations.dependencyScope("driver")
val driverPath = configurations.resolvable("driverPath") { extendsFrom(driver.get()) }
val runtime = configurations.dependencyScope("runtime")
val runtimePath = configurations.resolvable("runtimePath") { extendsFrom(runtime.get()) }

dependencies {
    api(project(":lower"))
    api(project(":link"))
    api(project(":interop"))
    testImplementation(testFixtures(project(":link")))
    testImplementation("org.junit.platform:junit-platform-launcher:1.10.1")
    driver(project(":native:llvm", "nativeLibrary"))
    runtime(project(":native:runtime", "nativeLibrary"))
}

val toolchain = SoraToolchain(providers)
val kotlinNative = toolchain.kotlinNative

val librarySources = layout.settingsDirectory.dir("library/src")

val testInterop = tasks.register<Sync>("testInterop") { into(layout.buildDirectory.dir("test-interop")) }
val testPrograms = tasks.register<Sync>("testPrograms") { into(layout.buildDirectory.dir("test-programs")) }
val testEdits = tasks.register<Sync>("testEdits") { into(layout.buildDirectory.dir("test-edits")) }

for (platform in toolchain.testTargets.get()) {
    val suffix = platform.taskSuffix

    val interop = tasks.register<TestInteropTask>("testInterop$suffix") {
        sources.set(layout.projectDirectory.dir("src/test/interop"))
        llvmHome.set(toolchain.llvm)
        kotlinNativeHome.set(kotlinNative)
        compilerFlags.set(toolchain.compilerFlags(platform))
        this.platform.set(platform)
        outputDirectory.set(layout.buildDirectory.dir("interop/${platform.directory}"))
    }

    val interopKlibs = toolchain.interopKlibs.orNull?.let { fileTree(layout.settingsDirectory.dir("$it/${platform.klibName}")) } ?: files(interop).asFileTree

    val library = tasks.register<TestProgramsTask>("testLibrary$suffix") {
        val system = if (platform.directory.startsWith("windows")) "mingwMain" else "unixMain"
        sources.from(listOf("commonMain", "nativeMain", system).map { fileTree(librarySources.dir("$it/kotlin")) })
        commonRoot.set(librarySources.dir("commonMain"))
        kotlinNativeHome.set(kotlinNative)
        target.set(platform.klibName)
        libraryName.set("library")
        outputDirectory.set(layout.buildDirectory.dir("library/${platform.directory}"))
    }

    val programs = tasks.register<TestProgramsTask>("testPrograms$suffix") {
        val others = listOf("windows", "macos").filter { !platform.directory.startsWith(it) } + listOf("unix").filter { platform.directory.startsWith("windows") }
        sources.from(fileTree("src/test/programs") { exclude(others.map { "$it/**" }) })
        libraries.from(interopKlibs.matching { include("*.klib") }, files(library).asFileTree)
        kotlinNativeHome.set(kotlinNative)
        target.set(platform.klibName)
        outputDirectory.set(layout.buildDirectory.dir("programs/${platform.directory}"))
    }

    val olderPrograms = tasks.register<TestProgramsTask>("testOlderPrograms$suffix") {
        sources.from(fileTree("src/test/older"))
        kotlinNativeHome.set(kotlinNative)
        target.set(platform.klibName)
        libraryName.set("older")
        olderFormat.set(toolchain.previousLanguage)
        outputDirectory.set(layout.buildDirectory.dir("older-programs/${platform.directory}"))
    }

    val tuplePrograms = tasks.register<TestProgramsTask>("testTuplePrograms$suffix") {
        sources.from(fileTree("src/test/tuples"))
        libraries.from(files(library).asFileTree)
        kotlinNativeHome.set(kotlinNative)
        target.set(platform.klibName)
        libraryName.set("tuples")
        options.set(listOf("-XXLanguage:+FullValueClasses", "-XXLanguage:+NameBasedDestructuring"))
        outputDirectory.set(layout.buildDirectory.dir("tuple-programs/${platform.directory}"))
    }

    val setupPrograms = tasks.register<TestProgramsTask>("testSetupPrograms$suffix") {
        sources.from(fileTree("src/test/setup"))
        kotlinNativeHome.set(kotlinNative)
        target.set(platform.klibName)
        libraryName.set("setup")
        options.set(listOf("-XXLanguage:+CompanionBlocks"))
        outputDirectory.set(layout.buildDirectory.dir("setup-programs/${platform.directory}"))
    }

    val rejectedPrograms = tasks.register<TestProgramsTask>("testRejectedPrograms$suffix") {
        sources.from(fileTree("src/test/rejected"))
        libraries.from(files(library).asFileTree)
        kotlinNativeHome.set(kotlinNative)
        target.set(platform.klibName)
        libraryName.set("rejected")
        outputDirectory.set(layout.buildDirectory.dir("rejected-programs/${platform.directory}"))
    }

    val version = { version: String -> listOf("-language-version", version, "-api-version", version) }
    val inliner = "IrIntraModuleInlinerBeforeKlibSerialization"
    val variants = mapOf(
        "language-2.2" to version("2.2"),
        "language-2.3" to version("2.3"),
        "language-2.3-inlined" to version("2.3") + "-XXLanguage:+$inliner",
        "language-2.4-plain" to listOf("-XXLanguage:-$inliner"),
        "language-2.2-undescribed" to version("2.2"),
    ).map { (name, options) ->
        tasks.register<TestProgramsTask>("testPrograms$suffix-$name") {
            sources.from(fileTree("src/test/older"))
            kotlinNativeHome.set(kotlinNative)
            target.set(platform.klibName)
            libraryName.set(name)
            this.options.set(options)
            leavesOutDescriptions.set(name.endsWith("-undescribed"))
            outputDirectory.set(layout.buildDirectory.dir("variant-programs/${platform.directory}/$name"))
        }
    }

    val mixtures = listOf("2.3" to "2.4", "2.4" to "2.3").flatMap { (libraryVersion, programVersion) ->
        val library = tasks.register<TestProgramsTask>("testMixedLibrary$suffix-$libraryVersion") {
            sources.from(fileTree("src/test/mixed/library"))
            kotlinNativeHome.set(kotlinNative)
            target.set(platform.klibName)
            libraryName.set("mixed-library-$libraryVersion")
            options.set(version(libraryVersion))
            outputDirectory.set(layout.buildDirectory.dir("mixed-programs/${platform.directory}/library-$libraryVersion"))
        }
        val program = tasks.register<TestProgramsTask>("testMixedProgram$suffix-$programVersion") {
            sources.from(fileTree("src/test/mixed/program"))
            libraries.from(files(library).asFileTree)
            kotlinNativeHome.set(kotlinNative)
            target.set(platform.klibName)
            libraryName.set("mixed-program-$programVersion")
            options.set(version(programVersion))
            outputDirectory.set(layout.buildDirectory.dir("mixed-programs/${platform.directory}/program-$programVersion"))
        }
        listOf(library, program)
    }

    for (edit in listOf("original", "body", "text", "addition")) {
        val name = edit.replaceFirstChar(Char::uppercase)
        val root = layout.buildDirectory.dir("edit-sources/${platform.directory}/$edit")
        val editedSources = tasks.register<Sync>("testEditSources$suffix$name") {
            val changes = layout.projectDirectory.dir("src/test/edits/$edit")
            val replaced = changes.asFile.list().orEmpty().toSet()
            from(changes)
            if (edit != "original") from("src/test/edits/original") { exclude { it.name in replaced } }
            into(root)
        }
        val library = tasks.register<TestProgramsTask>("testEdits$suffix$name") {
            sources.from(editedSources.map { it.outputs.files.asFileTree })
            sourceRoot.set(root)
            kotlinNativeHome.set(kotlinNative)
            target.set(platform.klibName)
            outputDirectory.set(layout.buildDirectory.dir("edits/${platform.directory}/$edit"))
        }
        testEdits.configure { into("${platform.klibName}/$edit") { from(library) } }
    }

    testInterop.configure { into(platform.klibName) { from(interopKlibs) } }
    val newerPrograms = if (toolchain.unitesSetup.get()) listOf(setupPrograms) else emptyList()
    testPrograms.configure { into(platform.klibName) { from(library, programs, olderPrograms, tuplePrograms, rejectedPrograms, variants, mixtures, newerPrograms) } }
}

fun toolProperties(): CommandLineArgumentProvider {
    val driverDirectory = driverPath.map { it.singleFile }
    val runtimeDirectory = runtimePath.map { it.singleFile }
    val dependencies = toolchain.dependencies
    return CommandLineArgumentProvider {
        listOf(
            "-Dsora.native.dir=${driverDirectory.get()}",
            "-Dsora.runtime.dir=${runtimeDirectory.get()}",
            "-Dsora.dependencies=${dependencies.get()}",
        )
    }
}

tasks.codeRules { documentedSources.from(fileTree(layout.settingsDirectory.dir("library/src"))) }

tasks.processResources {
    val version = project.version.toString()
    inputs.property("version", version)
    filesMatching("sora.properties") { expand("version" to version) }
}

application {
    mainClass = "gg.sona.sora.compiler.Main"
    applicationDefaultJvmArgs = listOf("--enable-native-access=ALL-UNNAMED")
}

tasks.named<JavaExec>("run") {
    inputs.files(driverPath, runtimePath)
    jvmArgumentProviders.add(toolProperties())
}

tasks.test {
    val programs = layout.buildDirectory.dir("test-programs")
    val interop = layout.buildDirectory.dir("test-interop")
    val standardLibrary = kotlinNative.map { "$it/klib/common/stdlib" }
    val platform = kotlinNative.map { "$it/klib/platform" }
    val language = toolchain.testLanguage
    inputs.files(driverPath, runtimePath, testPrograms, testInterop, testEdits)
    val edits = layout.buildDirectory.dir("test-edits")
    maxHeapSize = "4g"
    systemProperty("junit.jupiter.execution.parallel.enabled", true)
    systemProperty("junit.jupiter.execution.parallel.mode.default", "concurrent")
    systemProperty("junit.jupiter.execution.parallel.mode.classes.default", "concurrent")
    systemProperty("junit.jupiter.execution.parallel.config.strategy", "fixed")
    systemProperty("junit.jupiter.execution.parallel.config.fixed.parallelism", (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 8))
    providers.gradleProperty("sora.test.shard").orNull?.let { systemProperty("sora.test.shard", it) }
    jvmArgumentProviders.add(toolProperties())
    jvmArgumentProviders.add {
        listOf(
            "-Dsora.test.programs=${programs.get().asFile}",
            "-Dsora.test.edits=${edits.get().asFile}",
            "-Dsora.test.interop=${interop.get().asFile}",
            "-Dsora.test.stdlib=${standardLibrary.get()}",
            "-Dsora.test.platform=${platform.get()}",
            "-Dsora.test.language=${language.get()}",
        )
    }
}
