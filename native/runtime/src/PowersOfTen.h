#pragma once

#include <cstdint>

namespace sora {

using Wide = unsigned __int128;

constexpr int kPowerErrorLimit = 3;
constexpr int kMaximumSmallPower = 26;

extern const uint64_t kPowersOfFive[kMaximumSmallPower + 1];

constexpr int floorLog10PowerOfTwo(int exponent) { return (exponent * 1262611) >> 22; }
constexpr int floorLog10ThreeQuarters(int exponent) { return (exponent * 1262611 - 524031) >> 22; }
constexpr int floorLog2PowerOfTen(int exponent) { return (exponent * 1741647) >> 19; }

Wide powerOfTen(int exponent);

}
