#include "Array.h"
#include "DecompositionTables.h"

namespace sora {

namespace {

constexpr int32_t kNotFound = -1;
constexpr int32_t kFirstDecomposable = 0xC0;
constexpr int kStartShift = 11;
constexpr int kLengthShift = 6;
constexpr uint32_t kMappingLengthMask = 0x7FF;
constexpr uint32_t kClassLengthMask = 0x1F;
constexpr uint32_t kClassMask = 0x3F;
constexpr uint8_t kSupplementaryFlag = 0x80;
constexpr size_t kMaximumDecomposition = 4;

struct Mapping {
    int32_t first;
    int32_t second;
};

const uint32_t* lastRunBefore(const uint32_t* runs, uint32_t count, int32_t codePoint) {
    auto limit = (static_cast<uint32_t>(codePoint) + 1) << kStartShift;
    while (count > 1) {
        auto half = count / 2;
        if (runs[half] < limit) runs += half;
        count -= half;
    }
    return runs;
}

int32_t findMapping(int32_t codePoint) {
    if (codePoint < kFirstDecomposable) return kNotFound;
    auto* run = lastRunBefore(kMappingRuns, kMappingRunCount, codePoint);
    auto offset = static_cast<uint32_t>(codePoint) - (*run >> kStartShift);
    if (offset >= (*run & kMappingLengthMask)) return kNotFound;
    return static_cast<int32_t>(kMappingRunIndices[run - kMappingRuns] + offset);
}

Mapping mappingAt(int32_t index) {
    int32_t first = kMappingUnits[index];
    int32_t mark = kMappingMarks[index] & ~kSupplementaryFlag;
    bool isSupplementary = kMappingMarks[index] & kSupplementaryFlag;
    if (!mark) return {first | isSupplementary << 17, kNotFound};
    return {first | isSupplementary << 16, kCombiningMarks[mark - 1] | isSupplementary << 16};
}

int32_t decompose(int32_t codePoint, int32_t* output) {
    int32_t marks[kMaximumDecomposition];
    size_t markCount = 0;
    for (int32_t index; (index = findMapping(codePoint)) != kNotFound;) {
        auto mapping = mappingAt(index);
        codePoint = mapping.first;
        if (mapping.second != kNotFound) marks[markCount++] = mapping.second;
    }
    auto* target = output;
    *target++ = codePoint;
    while (markCount) *target++ = marks[--markCount];
    return static_cast<int32_t>(target - output);
}

}

}

extern "C" {

int32_t Kotlin_text_regex_getCanonicalClassInternal(int32_t codePoint) {
    auto run = *sora::lastRunBefore(sora::kClassRuns, sora::kClassRunCount, codePoint);
    auto offset = static_cast<uint32_t>(codePoint) - (run >> sora::kStartShift);
    return offset <= (run >> sora::kLengthShift & sora::kClassLengthMask) ? sora::kCombiningClasses[run & sora::kClassMask] : 0;
}

bool Kotlin_text_regex_hasSingleCodepointDecompositionInternal(int32_t codePoint) {
    for (uint32_t index = 0; index < sora::kMappingCount; ++index) {
        if (sora::kMappingUnits[index] != static_cast<uint16_t>(codePoint)) continue;
        auto mapping = sora::mappingAt(static_cast<int32_t>(index));
        if (mapping.first == codePoint && mapping.second == sora::kNotFound) return true;
    }
    return false;
}

sora::Array* Kotlin_text_regex_getDecompositionInternal(int32_t codePoint) {
    if (sora::findMapping(codePoint) == sora::kNotFound) return nullptr;
    int32_t units[sora::kMaximumDecomposition];
    auto count = static_cast<uint32_t>(sora::decompose(codePoint, units));
    auto* result = sora::Array::create(sora_int_array_type, count);
    __builtin_memcpy(result->elements<int32_t>(), units, count * sizeof(int32_t));
    return result;
}

int32_t Kotlin_text_regex_decomposeCodePoint(int32_t codePoint, sora::Array* output, int32_t start) {
    return sora::decompose(codePoint, output->elements<int32_t>() + start);
}

int32_t Kotlin_text_regex_decomposeString(sora::Array* input, int32_t length, sora::Array* output) {
    auto* source = input->elements<int32_t>();
    auto* target = output->elements<int32_t>();
    int32_t count = 0;
    for (int32_t index = 0; index < length; ++index) count += sora::decompose(source[index], target + count);
    return count;
}

}
