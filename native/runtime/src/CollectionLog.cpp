#include "CollectionLog.h"

namespace sora {

void CollectionLog::begin(size_t usedBytes) {
    current_ = {};
    current_.epoch = ++epoch_;
    current_.bytesBefore = static_cast<int64_t>(usedBytes);
    isOpen_ = true;
}

void CollectionLog::finish(size_t usedBytes, int64_t markedObjects, int64_t objectsBefore) {
    current_.bytesAfter = static_cast<int64_t>(usedBytes);
    current_.markedObjects = markedObjects;
    current_.sweptObjects = objectsBefore > markedObjects ? objectsBefore - markedObjects : 0;
    isComplete_ = true;
}

void CollectionLog::add(const Pause& pause) {
    if (!isOpen_ || (current_.pauseCount && !isComplete_)) return;
    current_.pauses[current_.pauseCount++] = pause;
    if (!isComplete_) return;
    current_.endTime = pause.endTime;
    isOpen_ = isComplete_ = false;
    MutexGuard guard(mutex_);
    last_ = current_;
}

CollectionRecord CollectionLog::last() {
    MutexGuard guard(mutex_);
    return last_;
}

}
