#pragma once

#include <cstddef>

#include "CollectionRecord.h"
#include "Mutex.h"

namespace sora {

class CollectionLog {
public:
    void begin(size_t usedBytes);
    void finish(size_t usedBytes, int64_t markedObjects, int64_t objectsBefore);
    void add(const Pause& pause);
    CollectionRecord& current() { return current_; }
    CollectionRecord last();

private:
    Mutex mutex_;
    CollectionRecord current_;
    CollectionRecord last_;
    int64_t epoch_;
    bool isOpen_;
    bool isComplete_;
};

}
