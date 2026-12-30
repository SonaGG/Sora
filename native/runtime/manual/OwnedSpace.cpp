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

Object* takeBatch(size_t index) {
    auto& source = shared[index];
    if (!__atomic_load_n(&source.batches, __ATOMIC_RELAXED)) return nullptr;
    MutexGuard guard(source.mutex);
    auto* batch = source.batches;
    if (batch) source.batches = linked(batch, kNextBatchOffset);
    return batch;
}

void giveBatch(size_t index) {
    auto* batch = cache.first[index];
    if (!batch) return;
    cache.first[index] = nullptr;
    cache.count[index] = 0;
    auto& target = shared[index];
    MutexGuard guard(target.mutex);
    link(batch, kNextBatchOffset, target.batches);
    target.batches = batch;
}

Object* carve(size_t size) {
    if (size > kBuffer / 4) return reinterpret_cast<Object*>(space.take(size));
    if (size > static_cast<size_t>(cache.end - cache.top)) {
        cache.top = space.take(kBuffer);
        cache.end = cache.top + kBuffer;
    }
    auto* result = cache.top;
    cache.top += size;
    return reinterpret_cast<Object*>(result);
}

}

void initializeOwned(uint8_t* begin, uint8_t* end) {
    spaceBegin = begin;
    spaceEnd = end;
    space.initialize(begin, end);
}

Object* allocateOwned(TypeInfo* type) {
    auto size = alignedSize(type);
    auto index = classOf(size);
    auto* object = cache.first[index];
    if (!object) {
        object = takeBatch(index);
        cache.count[index] = object ? kBatch : 0;
    }
    if (object) {
        cache.first[index] = linked(object, kNextOffset);
        if (cache.count[index]) --cache.count[index];
        __builtin_memset(object, 0, size);
    } else {
        object = carve(sizeOfClass(index));
    }
    object->setTypeInfo(type);
    return object;
}

void releaseOwned(Object* object) {
    auto* address = reinterpret_cast<uint8_t*>(object);
    if (address < spaceBegin || address >= spaceEnd) return;
    if (object->state & kReleased) fail("An owned object was closed twice");
    auto index = classOf(alignedSize(object->typeInfo()));
    if (cache.count[index] >= kBatch) giveBatch(index);
    object->state = kReleased;
    link(object, kNextOffset, cache.first[index]);
    cache.first[index] = object;
    ++cache.count[index];
}

void returnOwned() {
    for (size_t index = 0; index < kClasses; ++index) giveBatch(index);
}

}

extern "C" {

sora::Object* sora_own(sora::TypeInfo* type) { return sora::allocateOwned(type); }

void sora_reclaim(sora::Object* object) { sora::releaseOwned(object); }

}
