#pragma once

#include "Mutex.h"
#include "ReferenceTable.h"

namespace sora {

struct Cleaner : Object {
    ReferenceSlot* action;
};

class Cleaners {
public:
    void add(Object* cleaner);
    void awaitCompletion();
    void startCollected();

    template <typename Survivor>
    void update(Survivor survivor, bool isFull) {
        if (isFull) update(old_, survivor);
        for (size_t index = 0; index < young_.size(); ++index) {
            if (auto* cleaner = survivor(young_[index])) old_.push(cleaner);
            else collect(young_[index]);
        }
        young_.clear();
    }

private:
    static void run(void* cleaners);
    void collect(Object* cleaner) {
        collected_.push(static_cast<Cleaner*>(cleaner)->action);
        ++fresh_;
    }

    template <typename Survivor>
    void update(ObjectList& cleaners, Survivor survivor) {
        size_t count = 0;
        for (size_t index = 0; index < cleaners.size(); ++index) {
            if (auto* cleaner = survivor(cleaners[index])) cleaners[count++] = cleaner;
            else collect(cleaners[index]);
        }
        cleaners.shrink(count);
    }

    Mutex mutex_;
    ObjectList young_;
    ObjectList old_;
    ReservedList<ReferenceSlot*> collected_;
    uint32_t fresh_;
    uint32_t pending_;
    uint32_t signal_;
    bool isStarted_;
};

}
