#include "Heap.h"
#include "RootScope.h"

extern "C" {

[[gnu::weak]] void Kotlin_Internal_GC_GCInfoBuilder_setEpoch(sora::Object* builder, int64_t value);
[[gnu::weak]] void Kotlin_Internal_GC_GCInfoBuilder_setStartTime(sora::Object* builder, int64_t value);
[[gnu::weak]] void Kotlin_Internal_GC_GCInfoBuilder_setEndTime(sora::Object* builder, int64_t value);
[[gnu::weak]] void Kotlin_Internal_GC_GCInfoBuilder_setFirstPauseRequestTime(sora::Object* builder, int64_t value);
[[gnu::weak]] void Kotlin_Internal_GC_GCInfoBuilder_setFirstPauseStartTime(sora::Object* builder, int64_t value);
[[gnu::weak]] void Kotlin_Internal_GC_GCInfoBuilder_setFirstPauseEndTime(sora::Object* builder, int64_t value);
[[gnu::weak]] void Kotlin_Internal_GC_GCInfoBuilder_setSecondPauseRequestTime(sora::Object* builder, int64_t value);
[[gnu::weak]] void Kotlin_Internal_GC_GCInfoBuilder_setSecondPauseStartTime(sora::Object* builder, int64_t value);
[[gnu::weak]] void Kotlin_Internal_GC_GCInfoBuilder_setSecondPauseEndTime(sora::Object* builder, int64_t value);
[[gnu::weak]] void Kotlin_Internal_GC_GCInfoBuilder_setPostGcCleanupTime(sora::Object* builder, int64_t value);
[[gnu::weak]] void Kotlin_Internal_GC_GCInfoBuilder_setMarkStats(sora::Object* builder, int64_t value);
[[gnu::weak]] void Kotlin_Internal_GC_GCInfoBuilder_setSweepStats(sora::Object* builder, const char* name, int64_t kept, int64_t swept);
[[gnu::weak]] void Kotlin_Internal_GC_GCInfoBuilder_setRootSet(sora::Object* builder, int64_t threadLocals, int64_t stack, int64_t global, int64_t stable);
[[gnu::weak]] void Kotlin_Internal_GC_GCInfoBuilder_setMemoryUsageBefore(sora::Object* builder, const char* name, int64_t bytes);
[[gnu::weak]] void Kotlin_Internal_GC_GCInfoBuilder_setMemoryUsageAfter(sora::Object* builder, const char* name, int64_t bytes);

void Kotlin_Internal_GC_GCInfoBuilder_Fill(sora::Object* builder, int32_t kind) {
    constexpr char kHeap[] = "heap";
    auto record = sora::heap.log().last();
    if (kind || !record.epoch) return;
    sora::RootScope scope(&builder, 1);
    auto& first = record.pauses[0];
    Kotlin_Internal_GC_GCInfoBuilder_setEpoch(builder, record.epoch);
    Kotlin_Internal_GC_GCInfoBuilder_setStartTime(builder, first.requestTime);
    Kotlin_Internal_GC_GCInfoBuilder_setEndTime(builder, record.endTime);
    Kotlin_Internal_GC_GCInfoBuilder_setFirstPauseRequestTime(builder, first.requestTime);
    Kotlin_Internal_GC_GCInfoBuilder_setFirstPauseStartTime(builder, first.startTime);
    Kotlin_Internal_GC_GCInfoBuilder_setFirstPauseEndTime(builder, first.endTime);
    if (record.pauseCount > 1) {
        auto& second = record.pauses[1];
        Kotlin_Internal_GC_GCInfoBuilder_setSecondPauseRequestTime(builder, second.requestTime);
        Kotlin_Internal_GC_GCInfoBuilder_setSecondPauseStartTime(builder, second.startTime);
        Kotlin_Internal_GC_GCInfoBuilder_setSecondPauseEndTime(builder, second.endTime);
    }
    Kotlin_Internal_GC_GCInfoBuilder_setPostGcCleanupTime(builder, record.endTime);
    Kotlin_Internal_GC_GCInfoBuilder_setRootSet(builder, record.threadLocals, record.stackReferences, record.staticObjects, record.retainedReferences);
    Kotlin_Internal_GC_GCInfoBuilder_setMarkStats(builder, record.markedObjects);
    Kotlin_Internal_GC_GCInfoBuilder_setSweepStats(builder, kHeap, record.markedObjects, record.sweptObjects);
    Kotlin_Internal_GC_GCInfoBuilder_setMemoryUsageBefore(builder, kHeap, record.bytesBefore);
    Kotlin_Internal_GC_GCInfoBuilder_setMemoryUsageAfter(builder, kHeap, record.bytesAfter);
}

}
