#include "../src/Heap.h"
#include "TestSupport.h"

namespace sora::test {

namespace {

constexpr uint32_t kCount = 40;

void collectYoung(int64_t count) {
    auto target = heap.youngCollections() + count;
    while (heap.youngCollections() < target) Array::create(sora_int_array_type, 1000);
}

void collectFully() {
    auto target = heap.fullCollections() + 1;
    Handle<Array> kept(Array::create(sora_array_type, 4096));
    for (uint32_t index = 0; heap.fullCollections() < target; index = (index + 1) % 4096) {
        auto* array = Array::create(sora_int_array_type, 4000);
        kept->elements<CompressedReference>()[index] = compress(array);
        if (kept->state & Object::kUnlogged) heap.remember(kept);
    }
}

void store(const Handle<Array>& holder, uint32_t index, Object* value) {
    holder->elements<CompressedReference>()[index] = compress(value);
    if (holder->state & Object::kUnlogged) heap.remember(holder);
}

Array* load(Array* holder, uint32_t index) { return decompress<Array>(holder->elements<CompressedReference>()[index]); }

Array* numbered(uint32_t count, int32_t seed) {
    auto* array = Array::create(sora_int_array_type, count);
    for (uint32_t index = 0; index < count; ++index) array->elements<int32_t>()[index] = seed + static_cast<int32_t>(index);
    return array;
}

bool isNumbered(Array* array, uint32_t count, int32_t seed) {
    if (array->count != count) return false;
    for (uint32_t index = 0; index < count; ++index) {
        if (array->elements<int32_t>()[index] != seed + static_cast<int32_t>(index)) return false;
    }
    return true;
}

uint32_t lengthOf(uint32_t index) { return 1 + index * 97 % 5000; }

void checkPinned(Array* holder, Object* const* addresses) {
    for (uint32_t index = 0; index < kCount; ++index) {
        EXPECT(load(holder, index) == addresses[index]);
        EXPECT(isNumbered(load(holder, index), lengthOf(index), static_cast<int32_t>(index)));
    }
}

void checkManyPins() {
    Handle<Array> holder(Array::create(sora_array_type, kCount));
    Object* addresses[kCount];
    for (uint32_t index = 0; index < kCount; ++index) {
        store(holder, index, heap.pin(numbered(lengthOf(index), static_cast<int32_t>(index))));
        addresses[index] = load(holder, index);
        numbered(300, 0);
    }
    collectYoung(3);
    checkPinned(holder, addresses);
    collectFully();
    checkPinned(holder, addresses);
    for (uint32_t index = 0; index < kCount; ++index) heap.unpin(load(holder, index));
    collectYoung(2);
    collectFully();
    for (uint32_t index = 0; index < kCount; ++index) {
        EXPECT(isNumbered(load(holder, index), lengthOf(index), static_cast<int32_t>(index)));
    }
}

void checkPinnedHolder() {
    Handle<Array> holder(Array::create(sora_array_type, 2));
    auto* address = heap.pin(holder.get());
    store(holder, 0, numbered(10, 5));
    collectYoung(2);
    store(holder, 1, numbered(20, 6));
    collectYoung(1);
    EXPECT(holder.get() == address);
    EXPECT(isNumbered(load(holder, 0), 10, 5) && isNumbered(load(holder, 1), 20, 6));
    heap.unpin(holder.get());
    collectYoung(1);
    EXPECT(isNumbered(load(holder, 0), 10, 5) && isNumbered(load(holder, 1), 20, 6));
}

void checkNestedPins() {
    Handle<Array> array(numbered(50, 1));
    collectYoung(1);
    auto* address = heap.pin(array.get());
    EXPECT(heap.pin(array.get()) == address);
    heap.unpin(array.get());
    collectFully();
    EXPECT(array.get() == address && isNumbered(array, 50, 1));
    heap.unpin(array.get());
    collectFully();
    EXPECT(isNumbered(array, 50, 1));
}

void checkShortPins() {
    auto target = heap.youngCollections() + 3;
    while (heap.youngCollections() < target) {
        Handle<Array> array(numbered(2000, 3));
        auto* address = heap.pin(array.get());
        numbered(10, 0);
        EXPECT(isNumbered(static_cast<Array*>(address), 2000, 3));
        heap.unpin(array.get());
    }
}

}

void testPinning() {
    checkManyPins();
    checkPinnedHolder();
    checkNestedPins();
    checkShortPins();
}

}
