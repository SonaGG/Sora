#include "Heap.h"
#include "Platform.h"
#include "StaticObjects.h"
#include "VectorLevel.h"
#include "World.h"

extern "C" {

void sora_main();

sora::Object* sora_allocate(sora::TypeInfo* type, uint32_t elementCount) { return sora::heap.allocate(type, elementCount); }

void sora_poll() { sora::world.poll(); }

void sora_return() { sora::world.enter(); }

void sora_set_stress(bool enabled) { sora::heap.setStress(enabled); }

void sora_remember(sora::Object* object) { sora::heap.remember(object); }

void sora_remember_element(sora::Object* array, const sora::CompressedReference* element) { sora::heap.remember(array, element, 1); }

int64_t sora_young_collections() { return sora::heap.youngCollections(); }

int64_t sora_full_collections() { return sora::heap.fullCollections(); }

int64_t sora_nanoseconds() { return sora::monotonicNanoseconds(); }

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
#ifdef __x86_64__
    sora_vector_level = static_cast<uint32_t>(sora::ProcessorFeatures::read().level());
#endif
    sora::compressStaticReferences();
    sora::heap.initialize();
    sora::world.attach();
    sora::constructForeignObjects();
    sora_main();
    sora::world.detach();
    sora::exitProcess(0);
}

}
