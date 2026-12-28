#pragma once

#include <cstdint>

namespace sora {

constexpr uint32_t kMappingRunCount = 213;
constexpr uint32_t kMappingCount = 2032;
constexpr uint32_t kClassRunCount = 197;

extern const uint32_t kMappingRuns[kMappingRunCount];
extern const uint16_t kMappingRunIndices[kMappingRunCount];
extern const uint16_t kMappingUnits[kMappingCount];
extern const uint8_t kMappingMarks[kMappingCount];
extern const uint16_t kCombiningMarks[];
extern const uint32_t kClassRuns[kClassRunCount];
extern const uint8_t kCombiningClasses[];

}
