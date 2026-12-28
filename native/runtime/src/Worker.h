#pragma once

#include "Heap.h"

namespace sora {

struct Future {
    enum State : uint32_t { kInvalid, kScheduled, kComputed, kCancelled, kThrown };

    int32_t id = {};
    uint32_t state = {};
    uint32_t waiters = {};
    ReferenceSlot* result = {};
    Future* next = {};
};

struct Job {
    enum Kind : uint32_t { kNone, kTerminate, kRegular, kDelayed };

    Kind kind = kNone;
    bool awaitsDelayed = {};
    int64_t due = {};
    void* function = {};
    ReferenceSlot* argument = {};
    Future* future = {};
    Job* next = {};
};

struct Worker {
    int32_t id = {};
    uint32_t signal = {};
    bool reportsFailures = {};
    bool isTerminated = {};
    uint64_t threadId = {};
    ReferenceSlot* name = {};
    Job* first = {};
    Job* last = {};
    Job* delayed = {};
    Worker* next = {};

    void enqueue(Job* job, bool toFront);
    void delay(Job* job);
    void promote(int64_t now);
    Job* dequeue();
    void notify();
};

template <typename T>
T* createNative(const T& value) {
    auto* memory = static_cast<T*>(allocateNative(sizeof(T)));
    if (!memory) fail("out of memory");
    *memory = value;
    return memory;
}

}
