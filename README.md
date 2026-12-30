# Sora

A compiler, garbage collector and runtime for Kotlin/Native, made for games and desktop apps. It replaces the stock compiler
in Kotlin Multiplatform projects, without changes to the code.

## Use it

In `settings.gradle.kts`:

```kotlin
pluginManagement {
    repositories {
        maven("https://maven.cloverclient.com/releases")
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
    id("gg.sona.sora") version "<version>"
}
```

Versions are on the [releases page](https://github.com/SonaGG/Sora/releases). `-Psora.enabled=false` switches back to the stock
compiler.

Sora works with Kotlin 2.4 and 2.5 on Windows x64, Linux x64 and macOS arm64, and with Kotlin 2.4 on macOS x64. Other targets,
such as iOS, still use the stock compiler.

The optional [library](library/README.md) adds allocation checks, flat arrays, ownership and parallel jobs.

## Build it

```
python3 ci/toolchain.py ~/.konan <host>
./gradlew :server:distribution
```

This needs Java 25, CMake, Ninja and a C++ toolchain.

## License

[PolyForm Noncommercial 1.0.0](LICENSE.md). Copyright 2026 Sona Interactive, Inc.
