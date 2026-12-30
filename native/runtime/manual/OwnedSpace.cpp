#include "OwnedSpace.h"

#include "ManualSpace.h"

namespace sora {

namespace {

constexpr size_t kUnit = 16;
constexpr size_t kSmallClasses = 64;
constexpr size_t kLargestSmall = kUnit * kSmallClasses;
constexpr size_t kClasses = kSmallClasses + 32;
constexpr size_t kBuffer = size_t{16} << 10;
constexpr uint32_t kBatch = 64;
constexpr uint32_t kReleased = Object::kForwarded;
constexpr uint32_t kNextOffset = 8;
constexpr uint32_t kNextBatchOffset = 12;

struct Cache {
    Object* first[kClasses];
    uint32_t count[kClasses];
    uint8_t* top;
    uint8_t* end;
};

struct Cell {
    uint64_t words[2];
};

struct Shared {
    Mutex mutex;
    Object* batches;
};

ManualSpace space;
Shared shared[kClasses];
uint8_t* spaceBegin;
uint8_t* spaceEnd;
__thread Cache cache;

Object* linked(Object* object, uint32_t offset) { return decompress<Object>(*object->field(offset)); }

void link(Object* object, uint32_t offset, Object* next) { *object->field(offset) = compress(next); }

size_t alignedSize(const TypeInfo* type) { return (type->instanceSize + kObjectAlignment - 1) & ~(kObjectAlignment - 1); }

size_t classOf(size_t size) {
    if (size <= kLargestSmall) return (size - 1) / kUnit;
    return kSmallClasses + 64 - static_cast<size_t>(__builtin_clzll((size - 1) / kLargestSmall));
}

size_t sizeOfClass(size_t index) { return index < kSmallClasses ? (index + 1) * kUnit : kLargestSmall << (index - kSmallClasses); }

void clear(Object* object, size_t size) {
    auto* cell = reinterpret_cast<Cell*>(object);
    for (auto* end = cell + (size + kUnit - 1) / kUnit; cell < end; ++cell) {
        *cell = {};
        __asm__("" : "+r"(cell));
    }
}

Object* takeBatch(size_t index) {
    auto& source = shared[index];
    if (!__atomic_load_n(&source.batches, __ATOMIC_RELAXED)) return nullptr;
    MutexGuard guard(source.mutex);
    auto* batch = source.batches;
    if (batch) source.batches = linked(batch, kNextBatchOffset);
    return batch;
}

__attribute__((noinline)) void giveBatch(Cache& own, size_t index) {
    auto* batch = own.first[index];
    if (!batch) return;
    own.first[index] = nullptr;
    own.count[index] = 0;
    auto& target = shared[index];
    MutexGuard guard(target.mutex);
    link(batch, kNextBatchOffset, target.batches);
    target.batches = batch;
}

__attribute__((noinline)) Object* carve(Cache& own, size_t size) {
    if (size > kBuffer / 4) return reinterpret_cast<Object*>(space.take(size));
    if (size > static_cast<size_t>(own.end - own.top)) {
        own.top = space.take(kBuffer);
        own.end = own.top + kBuffer;
    }
    auto* result = own.top;
    own.top += size;
    return reinterpret_cast<Object*>(result);
}

__attribute__((noinline)) Object* refill(Cache& own, size_t index, TypeInfo* type, size_t size) {
    auto* object = takeBatch(index);
    if (object) {
        own.first[index] = linked(object, kNextOffset);
        own.count[index] = kBatch - 1;
        clear(object, size);
    } else {
        object = carve(own, sizeOfClass(index));
    }
    object->setTypeInfo(type);
    return object;
}

}

void initializeOwned(uint8_t* begin, uint8_t* end) {
    spaceBegin = begin;
    spaceEnd = end;
    space.initialize(begin, end);
}

Object* allocateOwned(TypeInfo* type) {
    auto& own = cache;
    auto size = alignedSize(type);
    auto index = classOf(size);
    auto* object = own.first[index];
    if (!object) return refill(own, index, type, size);
    own.first[index] = linked(object, kNextOffset);
    --own.count[index];
    clear(object, size);
    object->setTypeInfo(type);
    return object;
}

void releaseOwned(Object* object) {
    auto* address = reinterpret_cast<uint8_t*>(object);
    if (address < spaceBegin || address >= spaceEnd) return;
    if (object->state & kReleased) fail("An owned object was closed twice");
    auto& own = cache;
    auto index = classOf(alignedSize(object->typeInfo()));
    if (own.count[index] >= kBatch) giveBatch(own, index);
    object->state = kReleased;
    link(object, kNextOffset, own.first[index]);
    own.first[index] = object;
    ++own.count[index];
}

void returnOwned() {
    for (size_t index = 0; index < kClasses; ++index) giveBatch(cache, index);
}

}

extern "C" {

sora::Object* sora_own(sora::TypeInfo* type) { return sora::allocateOwned(type); }

void sora_reclaim(sora::Object* object) { sora::releaseOwned(object); }

}
