#include "Heap.h"

#include "ManualSpace.h"
#include "OwnedSpace.h"
#include "Thread.h"

uint32_t sora_marking;

namespace sora {

Heap heap;

namespace {

constexpr size_t kBuffer = size_t{64} << 10;

ManualSpace permanent;

uint8_t* takePermanent(size_t size) {
    auto& thread = sora_thread;
    if (size > static_cast<size_t>(thread.bufferEnd - thread.top)) {
        if (size > kBuffer / 4) return permanent.take(size);
        thread.top = permanent.take(kBuffer);
        thread.limit = thread.bufferEnd = thread.top + kBuffer;
    }
    auto* result = thread.top;
    thread.top += size;
    return result;
}

}

void Heap::initialize() {
    if constexpr (kReferenceBase == 0) {
        if (imageEnd() > kImageLimit) fail("the executable is loaded above 4 GB");
    }
    uint8_t* memory = nullptr;
    for (reservation_ = kReservation; reservation_ >= kMinimumReservation; reservation_ /= 2) {
        memory = static_cast<uint8_t*>(reserveLow(reservation_, kAddressLimit));
        if (memory) break;
    }
    if (!memory) fail("cannot reserve the heap");
    base_ = memory;
    auto* middle = memory + reservation_ / 2;
    permanent.initialize(memory, middle);
    initializeOwned(middle, memory + reservation_);
    references_.initialize();
    fullThreshold_ = kMinimumFullThreshold;
}

Object* Heap::allocate(TypeInfo* type, uint32_t elementCount) {
    size_t size = type->instanceSize + static_cast<size_t>(type->elementSize) * elementCount;
    size = (size + kObjectAlignment - 1) & ~(kObjectAlignment - 1);
    auto* object = reinterpret_cast<Object*>(takePermanent(size));
    object->setTypeInfo(type);
    if (type->elementSize) object->elementCount() = elementCount;
    return object;
}

void Marker::add(Object*) {}

void Heap::setStress(bool) {}

void Heap::remember(Object*) {}

void Heap::remember(Object*, const CompressedReference*, size_t) {}

Object* Heap::pin(Object* object) { return object; }

void Heap::unpin(Object*) {}

void Heap::collect() {}

void Heap::collectFully() {}

void Heap::requestMarking() {}

Object* Heap::survivor(Object* object) { return object; }

void Heap::retain(Object*) {}

uint32_t Heap::identityHash(Object* object) { return static_cast<uint32_t>(reinterpret_cast<uintptr_t>(object) >> kReferenceShift) * 0x9E3779B1u; }

}
