#pragma once

#include <stdint.h>

#if defined(_WIN32) && defined(SORA_BUILD)
#define SORA_API extern "C" __declspec(dllexport)
#else
#define SORA_API extern "C" __attribute__((visibility("default")))
#endif

struct SoraOptions {
    const char* triple;
    const char* cpu;
    const char* features;
    uint32_t optimizationLevel;
    uint32_t outputKind;
    uint32_t compressedShift;
    uint32_t debuggable;
    uint32_t vectorLevel;
    uint32_t shared;
    uint32_t collects;
};

struct SoraBitcode {
    const uint8_t* data;
    uint64_t size;
};

struct SoraArtifact {
    uint8_t* data;
    uint64_t size;
    uint32_t failed;
    uint32_t reserved;
};

SORA_API void sora_compile(const uint8_t* module, uint64_t size, const SoraBitcode* libraries, uint32_t libraryCount,
                           const SoraOptions* options, SoraArtifact* result);
SORA_API void sora_compile_bitcode(const uint8_t* bitcode, uint64_t size, const SoraOptions* options, SoraArtifact* result);
SORA_API void sora_link(const char* const* arguments, uint32_t count, SoraArtifact* result);
SORA_API void sora_release(SoraArtifact* artifact);
