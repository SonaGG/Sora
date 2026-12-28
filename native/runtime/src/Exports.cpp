#include "Heap.h"
#include "Platform.h"

namespace {

constexpr size_t kInitialSpaceSize = size_t{64} << 20;

}

extern "C" {

void flint_main();

flint::Object* flint_allocate_slow(flint::TypeInfo* type, uint32_t elementCount) { return flint::heap.allocate(type, elementCount); }

void flint_set_stress(bool enabled) { flint::heap.setStress(enabled); }

int64_t flint_collection_count() { return static_cast<int64_t>(flint::heap.collectionCount()); }

void flint_print_long(int64_t value) {
    char digits[21];
    auto* cursor = digits + sizeof(digits);
    *--cursor = '\n';
    auto magnitude = value < 0 ? 0 - static_cast<uint64_t>(value) : static_cast<uint64_t>(value);
    do *--cursor = static_cast<char>('0' + magnitude % 10);
    while (magnitude /= 10);
    if (value < 0) flint::writeOutput("-", 1);
    flint::writeOutput(cursor, static_cast<size_t>(digits + sizeof(digits) - cursor));
}

[[noreturn]] void flint_start() {
    flint::heap.initialize(kInitialSpaceSize);
    flint_main();
    flint::exitProcess(0);
}

}
