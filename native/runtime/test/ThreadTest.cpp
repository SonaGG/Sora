#include "../src/Heap.h"
#include "../src/Outside.h"
#include "../src/Threading.h"
#include "TestSupport.h"

extern "C" sora::TypeInfo sora_int_array_type;

namespace sora::test {

namespace {

constexpr uint32_t kThreads = 4;
constexpr uint32_t kRounds = 300;
constexpr uint32_t kLength = 40;

uint32_t running;
uint32_t faults;
uint32_t total;
uint32_t shared;
Mutex mutex;

void waitUntil(uint32_t& value, uint32_t expected) {
    outside([&] {
        for (uint32_t seen; (seen = __atomic_load_n(&value, __ATOMIC_ACQUIRE)) != expected;) waitWhileEqual(&value, seen, kForever);
    });
}

void finish() {
    world.detach();
    __atomic_sub_fetch(&running, 1, __ATOMIC_RELEASE);
    wakeAll(&running);
}

void check(bool condition) {
    if (!condition) __atomic_add_fetch(&faults, 1, __ATOMIC_RELAXED);
}

void start(void (*routine)(void*)) {
    faults = 0;
    running = kThreads;
    for (uintptr_t index = 0; index < kThreads; ++index) EXPECT(startThread(routine, reinterpret_cast<void*>(index + 1)));
    waitUntil(running, 0);
    EXPECT(faults == 0);
}

void allocateArrays(void* argument) {
    auto identity = static_cast<uint32_t>(reinterpret_cast<uintptr_t>(argument));
    world.attach();
    {
        Handle<Array> holder(Array::create(sora_array_type, kLength));
        for (uint32_t round = 0; round < kRounds; ++round) {
            auto* array = Array::create(sora_int_array_type, 1 + round % 90);
            for (uint32_t index = 0; index < array->count; ++index) array->elements<uint32_t>()[index] = identity * 1000003 + round;
            holder->store(round % kLength, array);
        }
        for (uint32_t slot = 0; slot < kLength; ++slot) {
            auto* array = static_cast<Array*>(decompress<Object>(holder->elements<CompressedReference>()[slot]));
            auto round = array->elements<uint32_t>()[0] - identity * 1000003;
            check(round % kLength == slot && round + kLength >= kRounds && array->count == 1 + round % 90);
            for (uint32_t index = 0; index < array->count; ++index) check(array->elements<uint32_t>()[index] == identity * 1000003 + round);
        }
    }
    finish();
}

void countShared(void*) {
    for (uint32_t round = 0; round < 20000; ++round) {
        MutexGuard guard(mutex);
        total = total + 1;
    }
    finish();
}

void pollUntilStopped(void*) {
    world.attach();
    while (!__atomic_load_n(&shared, __ATOMIC_ACQUIRE)) {
        if (__atomic_load_n(&sora_stop_requested, __ATOMIC_RELAXED)) world.poll();
    }
    finish();
}

void testWaitingWithTimeout() {
    uint32_t value = 7;
    EXPECT(waitWhileEqual(&value, 8, kForever));
    auto start = monotonicNanoseconds();
    while (waitWhileEqual(&value, 7, 2000000)) {}
    EXPECT(monotonicNanoseconds() - start >= 1000000);
}

void testStoppingBusyThreads() {
    shared = 0;
    faults = 0;
    running = kThreads;
    for (uint32_t index = 0; index < kThreads; ++index) EXPECT(startThread(pollUntilStopped, nullptr));
    auto before = heap.youngCollections();
    while (heap.youngCollections() < before + 3) Array::create(sora_int_array_type, 1000);
    __atomic_store_n(&shared, 1, __ATOMIC_RELEASE);
    waitUntil(running, 0);
}

}

void testThreads() {
    testWaitingWithTimeout();
    total = 0;
    start(countShared);
    EXPECT(total == kThreads * 20000);
    start(allocateArrays);
    testStoppingBusyThreads();
}

}
