# Sora

A compiler, garbage collector and runtime for Kotlin/Native, made for games and desktop apps. Sora takes the place of the
stock compiler when a Kotlin Multiplatform project links its programs. Existing source code and libraries work unchanged.

## Use it

Add the plugin to `settings.gradle.kts`:

```kotlin
pluginManagement {
    repositories {
        maven("https://maven.cloverclient.com/releases") { content { includeGroupAndSubgroups("gg.sona") } }
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
    id("gg.sona.sora") version "<version>"
}
```

The versions are on the [releases page](https://github.com/SonaGG/Sora/releases).
The first build installs Sora in `~/.konan/sora`, and builds then use it for every Kotlin/Native target that it supports.
Sora itself runs on Java 25, which the second plugin downloads when it is missing. The project can
use another version.

`-Psora.enabled=false` builds with the stock compiler again.

## Supported

| Machine | Kotlin 2.4 | Kotlin 2.5 |
| --- | --- | --- |
| Windows x64 | Yes | Yes |
| Linux x64 | Yes | Yes |
| macOS arm64 | Yes | Yes |
| macOS x64 | Yes | No, Kotlin 2.5 has no libraries for it |

The plugin picks the version that fits the Kotlin plugin of the project. Executables, tests and shared libraries are linked
by Sora. Static libraries, Apple frameworks and other targets, such as iOS, still go to the stock compiler.

Every release also has a command line tool, which exists for Linux arm64 too.

## Library

[`gg.sona:sora-library`](library/README.md) is optional. It adds:

- `@NoAllocation`, which fails the build when a function allocates
- `FlatArray` and `FlatList`, which store value classes without objects
- ownership and borrows that are checked during the build, with `Arc`, `Mutex` and native buffers
- jobs that run on every processor
- control over when short collections happen

## Build it

Building needs Java 25, CMake, Ninja and a C++ toolchain. LLVM and Kotlin/Native are expected in `~/.konan`, where
`python3 ci/toolchain.py ~/.konan <host>` puts them.

```
./gradlew :server:distribution
./gradlew check
```

The modules follow the way of a program through the compiler:

| Module | Purpose |
| --- | --- |
| `klib`, `interop` | Read Kotlin libraries and C bindings |
| `lower`, `mir` | Turn Kotlin IR into Sora's own IR and analyse the whole program |
| `codegen`, `native/llvm` | Generate machine code with LLVM |
| `link` | Link with LLD, or with Apple's linker on macOS |
| `native/runtime` | Collector, threads and runtime functions |
| `compiler`, `server`, `client` | Compiler, its server and the part that Gradle starts |
| `gradle-plugin` | The plugin |
| `library` | The Kotlin library, a Gradle build of its own that stays on Kotlin 2.4 |
| `conformance` | Runs the tests of the Kotlin compiler |

## License

Copyright 2026 Sona Interactive, Inc.

Sora is free for noncommercial use under the [PolyForm Noncommercial License 1.0.0](LICENSE.md). This covers hobby projects,
research, education and charities.

**Commercial use needs a paid license from Sona Interactive, Inc.** Sora's runtime becomes part of every program that it
compiles, so this includes building programs that are sold or used to make money.

[NOTICE.md](NOTICE.md) lists the software of others that the downloads contain.
