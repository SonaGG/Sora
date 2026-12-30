#include "../src/Heap.h"
#include "TestSupport.h"

extern "C" int64_t sora_allocated_bytes(sora::Object*);

namespace sora::test {

namespace {

constexpr uint32_t kCount = 1000;
constexpr uint32_t kLargeCount = 60000;

int64_t survivingBytes() { return heap.youngLog().survivingBytes(); }

void checkAllocated() {
    for (int round = 0; round < 5000; ++round) {
        auto before = sora_allocated_bytes(nullptr);
        auto* array = Array::create(sora_int_array_type, kCount);
        EXPECT(sora_allocated_bytes(nullptr) - before == static_cast<int64_t>(array->size()));
    }
    auto before = sora_allocated_bytes(nullptr);
    auto* large = Array::create(sora_int_array_type, kLargeCount);
    EXPECT(sora_allocated_bytes(nullptr) - before == static_cast<int64_t>(large->size()));
}

void checkPauses() {
    auto& log = heap.youngLog();
    auto count = log.count();
    auto total = log.totalPause();
    auto fullBefore = heap.fullCollections();
    heap.collectYoung();
    if (heap.fullCollections() == fullBefore) EXPECT(log.count() == count + 1 && log.totalPause() >= total);
    EXPECT(log.longestPause() > 0 && log.longestPause() <= log.totalPause());
    count = log.count();
    heap.collectFully();
    EXPECT(log.count() <= count + 1);
}

void checkSurviving(uint32_t elements) {
    heap.collectFully();
    auto count = heap.youngLog().count();
    Handle<Array> kept(Array::create(sora_int_array_type, elements));
    auto before = survivingBytes();
    heap.collectYoung();
    if (heap.youngLog().count() != count + 1) return;
    EXPECT(survivingBytes() - before == static_cast<int64_t>(kept->size()));
    before = survivingBytes();
    heap.collectYoung();
    EXPECT(survivingBytes() == before);
}

}

void testYoungLog() {
    checkAllocated();
    checkPauses();
    for (uint32_t elements : {1U, kCount, 5000U, kLargeCount}) checkSurviving(elements);
}

}
