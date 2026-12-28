#include "Heap.h"
#include "Platform.h"

namespace {

constexpr size_t kInitialSpaceSize = size_t{64} << 20;

}

extern "C" {

void sora_main();

sora::Object* sora_allocate_slow(sora::TypeInfo* type, uint32_t elementCount) { return sora::heap.allocate(type, elementCount); }

void sora_set_stress(bool enabled) { sora::heap.setStress(enabled); }

int64_t sora_collection_count() { return static_cast<int64_t>(sora::heap.collectionCount()); }

void sora_print_long(int64_t value) {
    char digits[21];
    auto* cursor = digits + sizeof(digits);
    *--cursor = '\n';
    auto magnitude = value < 0 ? 0 - static_cast<uint64_t>(value) : static_cast<uint64_t>(value);
    do *--cursor = static_cast<char>('0' + magnitude % 10);
    while (magnitude /= 10);
    if (value < 0) sora::writeOutput("-", 1);
    sora::writeOutput(cursor, static_cast<size_t>(digits + sizeof(digits) - cursor));
}

[[noreturn]] void sora_start() {
    sora::heap.initialize(kInitialSpaceSize);
    sora_main();
    sora::exitProcess(0);
}

}
