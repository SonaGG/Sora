#pragma once

#include <cstdint>

namespace sora {

uintptr_t findLandingPad(const uint8_t* table, uintptr_t function, uintptr_t returnAddress);

}
