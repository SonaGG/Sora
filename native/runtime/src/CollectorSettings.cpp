#include "Heap.h"

extern "C" {

void Kotlin_native_internal_GC_collect() {
    sora::heap.collectFully();
    sora::heap.cleaners().awaitCompletion();
}

void Kotlin_native_internal_GC_schedule() { sora::heap.collectFully(); }

}

namespace {

struct Settings {
    bool tunesThreshold = true;
    bool pausesOnOverflow = false;
    int64_t interval = 10'000'000;
    double utilization = 0.5;
    double coefficient = 0.9;
    int64_t minimumBytes = 5 << 20;
    int64_t maximumBytes = INT64_MAX;
    int64_t taskTime = 5'000;
    int64_t taskPause = 10'000;
    uint64_t batchSize = 100;
};

Settings settings;

}

extern "C" {

bool Kotlin_native_internal_GC_getTuneThreshold() { return settings.tunesThreshold; }

void Kotlin_native_internal_GC_setTuneThreshold(bool value) { settings.tunesThreshold = value; }

int64_t Kotlin_native_internal_GC_getRegularGCIntervalMicroseconds() { return settings.interval; }

void Kotlin_native_internal_GC_setRegularGCIntervalMicroseconds(int64_t value) { settings.interval = value; }

double Kotlin_native_internal_GC_getTargetHeapUtilization() { return settings.utilization; }

void Kotlin_native_internal_GC_setTargetHeapUtilization(double value) { settings.utilization = value; }

int64_t Kotlin_native_internal_GC_getMinHeapBytes() { return settings.minimumBytes; }

void Kotlin_native_internal_GC_setMinHeapBytes(int64_t value) { settings.minimumBytes = value; }

int64_t Kotlin_native_internal_GC_getMaxHeapBytes() { return settings.maximumBytes; }

void Kotlin_native_internal_GC_setMaxHeapBytes(int64_t value) { settings.maximumBytes = value; }

double Kotlin_native_internal_GC_getHeapTriggerCoefficient() { return settings.coefficient; }

void Kotlin_native_internal_GC_setHeapTriggerCoefficient(double value) { settings.coefficient = value; }

bool Kotlin_native_internal_GC_getPauseOnTargetHeapOverflow() { return settings.pausesOnOverflow; }

void Kotlin_native_internal_GC_setPauseOnTargetHeapOverflow(bool value) { settings.pausesOnOverflow = value; }

int64_t Kotlin_native_runtime_GC_MainThreadFinalizerProcessor_getMaxTimeInTask() { return settings.taskTime; }

void Kotlin_native_runtime_GC_MainThreadFinalizerProcessor_setMaxTimeInTask(int64_t value) { settings.taskTime = value; }

int64_t Kotlin_native_runtime_GC_MainThreadFinalizerProcessor_getMinTimeBetweenTasks() { return settings.taskPause; }

void Kotlin_native_runtime_GC_MainThreadFinalizerProcessor_setMinTimeBetweenTasks(int64_t value) { settings.taskPause = value; }

uint64_t Kotlin_native_runtime_GC_MainThreadFinalizerProcessor_getBatchSize() { return settings.batchSize; }

void Kotlin_native_runtime_GC_MainThreadFinalizerProcessor_setBatchSize(uint64_t value) { settings.batchSize = value; }

int64_t Kotlin_native_internal_GC_getTargetHeapBytes() { return static_cast<int64_t>(sora::heap.fullThreshold()); }

void Kotlin_native_internal_GC_setTargetHeapBytes(int64_t value) { sora::heap.setFullThreshold(static_cast<size_t>(value)); }

bool Kotlin_native_runtime_GC_MainThreadFinalizerProcessor_isAvailable() { return false; }

void Kotlin_Internal_GC_GCInfoBuilder_Fill(sora::Object*, int32_t) {}

}
