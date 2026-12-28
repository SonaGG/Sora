#include "Platform.h"

namespace sora {

namespace {

constexpr size_t kPrefix = 16;

}

}

extern "C" {

void* Kotlin_interop_malloc(int64_t size, int32_t alignment) {
    auto mask = static_cast<uintptr_t>(alignment) - 1;
    if (size < 0 || size > INT64_MAX - INT32_MAX - static_cast<int64_t>(sora::kPrefix)) return nullptr;
    auto* memory = static_cast<uint8_t*>(sora::allocateNative(static_cast<size_t>(size) + sora::kPrefix + mask));
    if (!memory) return nullptr;
    auto* result = reinterpret_cast<void**>((reinterpret_cast<uintptr_t>(memory) + sora::kPrefix + mask) & ~mask);
    result[-1] = memory;
    return result;
}

void Kotlin_interop_free(void* memory) {
    if (memory) sora::freeNative(static_cast<void**>(memory)[-1]);
}

void Kotlin_CPointer_CopyMemory(void* target, const void* source, int32_t count) {
    __builtin_memcpy(target, source, static_cast<size_t>(count));
}

}
