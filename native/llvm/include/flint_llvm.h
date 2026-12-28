#pragma once

#include <stdint.h>

#if defined(_WIN32) && defined(FLINT_BUILD)
#define FLINT_API extern "C" __declspec(dllexport)
#else
#define FLINT_API extern "C"
#endif

struct FlintOptions {
    const char* triple;
    const char* cpu;
    const char* features;
    uint32_t optimizationLevel;
    uint32_t outputKind;
    uint32_t compressedShift;
    uint32_t reserved;
};

struct FlintArtifact {
    uint8_t* data;
    uint64_t size;
    uint32_t failed;
    uint32_t reserved;
};

FLINT_API void flint_compile(const uint8_t* module, uint64_t size, const FlintOptions* options, FlintArtifact* result);
FLINT_API void flint_compile_bitcode(const uint8_t* bitcode, uint64_t size, const FlintOptions* options, FlintArtifact* result);
FLINT_API void flint_link(const char* const* arguments, uint32_t count, FlintArtifact* result);
FLINT_API void flint_release(FlintArtifact* artifact);
