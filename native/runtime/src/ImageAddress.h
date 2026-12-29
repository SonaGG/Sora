#pragma once

#include <cstdint>

namespace sora {

#ifdef __APPLE__
constexpr uintptr_t kImageBase = uintptr_t{1} << 32;
#else
constexpr uintptr_t kImageBase = 0;
#endif
constexpr uintptr_t kImageLimit = kImageBase + (uintptr_t{1} << 32);

template <typename T>
T* inImage(uint32_t address) {
    return reinterpret_cast<T*>(kImageBase | address);
}

}
