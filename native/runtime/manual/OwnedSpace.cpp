#include "OwnedSpace.h"

#include "ManualSpace.h"

extern "C" __thread uint64_t sora_owned_cells[96];
alignas(64) __thread uint64_t sora_owned_cells[96];

namespace sora {

namespace {

constexpr size_t kUnit = 16;
constexpr size_t kSmallClasses = 64;
constexpr size_t kLargestSmall = kUnit * kSmallClasses;
constexpr size_t kClasses = kSmallClasses + 32;
constexpr size_t kBuffer = size_t{16} << 10;
constexpr uint32_t kBatch = 64;
constexpr uint32_t kOwned = Object::kPinned;

struct [[gnu::may_alias]] Cells {
    CompressedReference first;
    uint32_t count;
};

struct Region {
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
__thread Region region;

Cells& cellsOf(size_t index) { return reinterpret_cast<Cells&>(sora_owned_cells[index]); }

Cells& remaining(Object* object) { return *reinterpret_cast<Cells*>(object + 1); }

void setHeader(Object* object, const TypeInfo* type) {
    object->setTypeInfo(type);
    object->state = kOwned;
}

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
    if (batch) source.batches = decompress<Object>(remaining(batch).count);
    return batch;
}

__attribute__((noinline)) void giveBatch(size_t index) {
    auto& cells = cellsOf(index);
    auto* batch = decompress<Object>(cells.first);
    if (!batch) return;
    cells = {};
    auto& target = shared[index];
    MutexGuard guard(target.mutex);
    remaining(batch).count = compress(target.batches);
    target.batches = batch;
}

__attribute__((noinline)) Object* carve(size_t size) {
    if (size > kBuffer / 4) return reinterpret_cast<Object*>(space.take(size));
    auto& own = region;
    if (size > static_cast<size_t>(own.end - own.top)) {
        own.top = space.take(kBuffer);
        own.end = own.top + kBuffer;
    }
    auto* result = own.top;
    own.top += size;
    return reinterpret_cast<Object*>(result);
}

__attribute__((noinline)) Object* refill(size_t index, TypeInfo* type, size_t size) {
    auto* object = takeBatch(index);
    if (object) {
        auto next = remaining(object).first;
        cellsOf(index) = {next, next ? kBatch - 1 : 0};
        clear(object, size);
    } else {
        object = carve(sizeOfClass(index));
    }
    setHeader(object, type);
    return object;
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
    auto& cells = cellsOf(index);
    auto* object = decompress<Object>(cells.first);
    if (!object) return refill(index, type, size);
    cells = remaining(object);
    clear(object, size);
    setHeader(object, type);
    return object;
}

void releaseOwned(Object* object) {
    auto* address = reinterpret_cast<uint8_t*>(object);
    if (address < spaceBegin || address >= spaceEnd) return;
    if (object->state != kOwned) fail("An owned object was closed twice");
    auto index = classOf(alignedSize(object->typeInfo()));
    auto& cells = cellsOf(index);
    if (cells.count >= kBatch) giveBatch(index);
    object->state = 0;
    remaining(object) = cells;
    cells = {compress(object), cells.count + 1};
}

void returnOwned() {
    for (size_t index = 0; index < kClasses; ++index) giveBatch(index);
}

}

extern "C" {

sora::Object* sora_own(sora::TypeInfo* type) { return sora::allocateOwned(type); }

void sora_reclaim(sora::Object* object, uint32_t) { sora::releaseOwned(object); }

}
