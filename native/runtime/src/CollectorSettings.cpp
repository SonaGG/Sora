#include "Heap.h"
#include "HeapGrowth.h"

extern "C" {

void Kotlin_native_internal_GC_collect() {
    sora::heap.collectFully();
    sora::heap.cleaners().awaitCompletion();
    sora::heap.releaseForeign();
}

}

namespace {

struct Settings {
    bool pausesOnOverflow = false;
    int64_t interval = 10'000'000;
    int64_t taskTime = 5'000;
    int64_t taskPause = 10'000;
    uint64_t batchSize = 100;
};

Settings settings;
sora::HeapGrowth growth{true, 0.5, 1.0, sora::Heap::kMinimumFullThreshold, INT64_MAX, 0};
bool isGrowthUsed;

size_t grow(size_t usedBytes) { return growth.limitAfter(usedBytes); }

void applyGrowth() {
    if (!isGrowthUsed && !growth.targetBytes) growth.targetBytes = static_cast<int64_t>(sora::heap.fullThreshold());
    isGrowthUsed = true;
    sora::heap.setGrowth(grow, growth.limit(sora::heap.usedOldBytes()));
}


}

extern "C" {

bool Kotlin_native_internal_GC_getTuneThreshold() { return growth.isTuned; }

void Kotlin_native_internal_GC_setTuneThreshold(sora::Object*, bool value) {
    growth.isTuned = value;
    applyGrowth();
}

int64_t Kotlin_native_internal_GC_getRegularGCIntervalMicroseconds() { return settings.interval; }

void Kotlin_native_internal_GC_setRegularGCIntervalMicroseconds(sora::Object*, int64_t value) { settings.interval = value; }

double Kotlin_native_internal_GC_getTargetHeapUtilization() { return growth.utilization; }

void Kotlin_native_internal_GC_setTargetHeapUtilization(sora::Object*, double value) {
    growth.utilization = value;
    applyGrowth();
}

int64_t Kotlin_native_internal_GC_getMinHeapBytes() { return growth.minimumBytes; }

void Kotlin_native_internal_GC_setMinHeapBytes(sora::Object*, int64_t value) {
    growth.minimumBytes = value;
    applyGrowth();
}

int64_t Kotlin_native_internal_GC_getMaxHeapBytes() { return growth.maximumBytes; }

void Kotlin_native_internal_GC_setMaxHeapBytes(sora::Object*, int64_t value) {
    growth.maximumBytes = value;
    applyGrowth();
}

double Kotlin_native_internal_GC_getHeapTriggerCoefficient() { return growth.coefficient; }

void Kotlin_native_internal_GC_setHeapTriggerCoefficient(sora::Object*, double value) {
    growth.coefficient = value;
    applyGrowth();
}

bool Kotlin_native_internal_GC_getPauseOnTargetHeapOverflow() { return settings.pausesOnOverflow; }

void Kotlin_native_internal_GC_setPauseOnTargetHeapOverflow(sora::Object*, bool value) {
    settings.pausesOnOverflow = value;
    sora::heap.setStopsAtLimit(value);
}

int64_t Kotlin_native_runtime_GC_MainThreadFinalizerProcessor_getMaxTimeInTask() { return settings.taskTime; }

void Kotlin_native_runtime_GC_MainThreadFinalizerProcessor_setMaxTimeInTask(sora::Object*, int64_t value) { settings.taskTime = value; }

int64_t Kotlin_native_runtime_GC_MainThreadFinalizerProcessor_getMinTimeBetweenTasks() { return settings.taskPause; }

void Kotlin_native_runtime_GC_MainThreadFinalizerProcessor_setMinTimeBetweenTasks(sora::Object*, int64_t value) { settings.taskPause = value; }

uint64_t Kotlin_native_runtime_GC_MainThreadFinalizerProcessor_getBatchSize() { return settings.batchSize; }

void Kotlin_native_runtime_GC_MainThreadFinalizerProcessor_setBatchSize(sora::Object*, uint64_t value) { settings.batchSize = value; }

int64_t Kotlin_native_internal_GC_getTargetHeapBytes() {
    return isGrowthUsed ? growth.targetBytes : static_cast<int64_t>(sora::heap.fullThreshold());
}

void Kotlin_native_internal_GC_setTargetHeapBytes(sora::Object*, int64_t value) {
    growth.targetBytes = value;
    isGrowthUsed = true;
    applyGrowth();
}

bool Kotlin_native_runtime_GC_MainThreadFinalizerProcessor_isAvailable() { return false; }

}
