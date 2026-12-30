#pragma once

#include <cstdint>

namespace sora {

#if defined(__APPLE__) && defined(__aarch64__)
constexpr uintptr_t kReferenceBase = uintptr_t{1} << 40;
constexpr uintptr_t kImageBase = kReferenceBase;
#elif defined(__APPLE__)
constexpr uintptr_t kReferenceBase = 0;
constexpr uintptr_t kImageBase = uintptr_t{1} << 32;
#else
constexpr uintptr_t kReferenceBase = 0;
constexpr uintptr_t kImageBase = 0;
#endif
constexpr uintptr_t kImageLimit = kImageBase + (uintptr_t{1} << 32);

template <typename T>
T* inImage(uint32_t address) {
    return reinterpret_cast<T*>(kImageBase | address);
}

}
