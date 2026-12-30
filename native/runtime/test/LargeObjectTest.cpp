#include "../src/Heap.h"
#include "TestSupport.h"

namespace sora::test {

namespace {

constexpr uint32_t kLargeCount = 60000;

void collectYoung() {
    for (auto before = heap.youngCollections(); heap.youngCollections() == before;) Array::create(sora_int_array_type, 1000);
}

void store(const Handle<Array>& holder, uint32_t index, Object* value) { holder->store(index, value); }

Array* load(Array* holder, uint32_t index) { return decompress<Array>(holder->elements<CompressedReference>()[index]); }

Array* single(int32_t value) {
    auto* array = Array::create(sora_int_array_type, 1);
    array->elements<int32_t>()[0] = value;
    return array;
}

void checkReachable() {
    Handle<Array> holder(Array::create(sora_array_type, 2));
    collectYoung();
    collectYoung();
    store(holder, 0, Array::create(sora_array_type, kLargeCount));
    Handle<Array> large(load(holder, 0));
    for (uint32_t index = 0; index < kLargeCount; index += 100) store(large, index, single(static_cast<int32_t>(index)));
    auto* address = static_cast<Array*>(large);
    for (int round = 0; round < 3; ++round) {
        collectYoung();
        EXPECT(static_cast<Array*>(large) == address);
        EXPECT(load(holder, 0) == address);
        EXPECT(address->state & Object::kUnlogged);
        store(large, 1, single(round));
        EXPECT(load(large, 1)->elements<int32_t>()[0] == round);
    }
    collectYoung();
    EXPECT(load(large, 1)->elements<int32_t>()[0] == 2);
    for (uint32_t index = 100; index < kLargeCount; index += 100) {
        EXPECT(load(large, index)->elements<int32_t>()[0] == static_cast<int32_t>(index));
    }
}

void checkSlices() {
    Handle<Array> large(Array::create(sora_array_type, kLargeCount));
    collectYoung();
    for (uint32_t step : {30000U, 7U, 64U, 1U}) {
        for (uint32_t index = 0; index < kLargeCount; index += step) store(large, index, single(static_cast<int32_t>(index + step)));
        store(large, kLargeCount - 1, single(-1));
        collectYoung();
        for (uint32_t index = 0; index < kLargeCount - 1; index += step) {
            EXPECT(load(large, index)->elements<int32_t>()[0] == static_cast<int32_t>(index + step));
        }
        EXPECT(load(large, kLargeCount - 1)->elements<int32_t>()[0] == -1);
    }
}

void checkDiscarded() {
    heap.collectFully();
    auto before = heap.oldSpace().usedBytes();
    auto fullBefore = heap.fullCollections();
    auto youngBefore = heap.youngCollections();
    for (int round = 0; round < 400; ++round) {
        auto* array = Array::create(sora_int_array_type, 200000);
        EXPECT(array->elements<int32_t>()[0] == 0 && array->elements<int32_t>()[100000] == 0 && array->elements<int32_t>()[199999] == 0);
        array->elements<int32_t>()[0] = array->elements<int32_t>()[100000] = array->elements<int32_t>()[199999] = -1;
        EXPECT(heap.oldSpace().usedBytes() <= before + (size_t{40} << 20));
    }
    auto isStressed = heap.youngCollections() - youngBefore >= 400;
    EXPECT(isStressed || heap.fullCollections() == fullBefore);
}

void checkFullCollections() {
    Handle<Array> large(Array::create(sora_array_type, kLargeCount));
    for (uint32_t index = 0; index < kLargeCount; ++index) store(large, index, single(static_cast<int32_t>(index)));
    heap.collectFully();
    auto before = heap.fullCollections();
    for (int round = 0; round < 256; ++round) collectYoung();
    EXPECT(heap.fullCollections() - before <= 24);
    EXPECT(load(large, kLargeCount - 1)->elements<int32_t>()[0] == static_cast<int32_t>(kLargeCount - 1));
}

void checkPinned() {
    auto* pinned = Array::create(sora_int_array_type, 100000);
    pinned->elements<int32_t>()[7] = 42;
    heap.pin(pinned);
    collectYoung();
    for (int round = 0; round < 100; ++round) Array::create(sora_int_array_type, 100000);
    EXPECT(pinned->elements<int32_t>()[7] == 42 && pinned->count == 100000);
    heap.unpin(pinned);
}

}

void testLargeObjects() {
    checkReachable();
    checkSlices();
    checkDiscarded();
    checkPinned();
    checkFullCollections();
    heap.collectFully();
    checkReachable();
}

}
