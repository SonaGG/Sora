#include "Platform.h"
#include "String.h"

namespace sora {

namespace {

constexpr int32_t kUnalignedAccess = 1;
constexpr int32_t kLittleEndian = 1;
constexpr int32_t kPagedAllocator = 0;

#ifdef _WIN32
constexpr int32_t kSystemFamily = 4;
#elif defined(__APPLE__)
constexpr int32_t kSystemFamily = 1;
#else
constexpr int32_t kSystemFamily = 3;
#endif

#ifdef __aarch64__
constexpr int32_t kProcessorArchitecture = 2;
#else
constexpr int32_t kProcessorArchitecture = 4;
#endif

String* toString(NativeText text) { return text.units ? String::fromUnits(text.units, text.length) : nullptr; }

}

}

extern "C" {

int64_t Kotlin_system_getSteadyTimeNanos() { return sora::monotonicNanoseconds(); }

int64_t Kotlin_system_getSteadyTimeMicros() { return sora::monotonicNanoseconds() / 1000; }

int64_t Kotlin_system_getSteadyTimeMillis() { return sora::monotonicNanoseconds() / 1000000; }

int64_t Kotlin_system_getSystemTimeNanos() { return sora::systemNanoseconds(); }

[[noreturn]] void Kotlin_system_exitProcess(int32_t code) { sora::exitProcess(code); }

int32_t Konan_Platform_canAccessUnaligned() { return sora::kUnalignedAccess; }

int32_t Konan_Platform_isLittleEndian() { return sora::kLittleEndian; }

int32_t Konan_Platform_getOsFamily() { return sora::kSystemFamily; }

int32_t Konan_Platform_getCpuArchitecture() { return sora::kProcessorArchitecture; }

int32_t Konan_Platform_getAllocator() { return sora::kPagedAllocator; }

bool Konan_Platform_isDebugBinary() { return false; }

int32_t Konan_Platform_getAvailableProcessors() { return sora::processorCount(); }

sora::String* Konan_Platform_getAvailableProcessorsEnv() {
    char16_t buffer[64];
    return sora::toString(sora::environmentVariable(u"KOTLIN_NATIVE_AVAILABLE_PROCESSORS", buffer, 64));
}

sora::String* Konan_Platform_getProgramName() { return sora::toString(sora::programName()); }

uint64_t Kotlin_native_concurrent_currentThreadId() { return sora::threadIdentifier(); }

}
