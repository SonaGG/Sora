#pragma once

#include "Mutex.h"
#include "ReferenceTable.h"

namespace sora {

class Heap;
struct Thread;

struct Cleaner : Object {
    ReferenceSlot* action;
};

class Cleaners {
public:
    void add(Object* cleaner);
    void awaitCompletion();
    bool isCrowded() const { return young_.size() >= kYoungLimit; }

private:
    static constexpr size_t kYoungLimit = 1024;

    static void run(void* cleaners);
    void collect(Object* cleaner) {
        collected_.push(static_cast<Cleaner*>(cleaner)->action);
        ++fresh_;
    }

    static void update(Heap& heap);
    void updateYoung(Heap& heap);
    void updateOld(Heap& heap);
    void startCollected();

    Mutex mutex_;
    ObjectList young_;
    ObjectList old_;
    ReservedList<ReferenceSlot*> collected_;
    uint32_t fresh_;
    uint32_t pending_;
    uint32_t signal_;
    const Thread* runner_;
    bool isStarted_;
};

}
