#pragma once

#include "Pause.h"

namespace sora {

struct CollectionRecord {
    int64_t epoch;
    int64_t endTime;
    Pause pauses[2];
    int32_t pauseCount;
    int64_t bytesBefore;
    int64_t bytesAfter;
    int64_t markedObjects;
    int64_t sweptObjects;
    int64_t objectsBefore;
    int64_t threadLocals;
    int64_t stackReferences;
    int64_t staticObjects;
    int64_t retainedReferences;
};

}
