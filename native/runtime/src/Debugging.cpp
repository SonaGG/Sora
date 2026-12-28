#include "Array.h"
#include "Heap.h"
#include "Platform.h"
#include "Thread.h"

extern "C" {

bool Kotlin_Debugging_isPermanent(sora::Object* object) { return !sora::heap.contains(object); }

bool Kotlin_Debugging_isStack(sora::Object*) { return false; }

bool Kotlin_Debugging_isThreadStateRunnable() { return sora_thread.isRunning(); }

int64_t Kotlin_MemoryUsageInfo_getPeakResidentSetSizeBytes() { return sora::peakResidentBytes(); }

int32_t Kotlin_IntArray_get_without_BoundCheck(sora::Array* array, int32_t index) { return array->elements<int32_t>()[index]; }

void Kotlin_IntArray_set_without_BoundCheck(sora::Array* array, int32_t index, int32_t value) { array->elements<int32_t>()[index] = value; }

int64_t Kotlin_LongArray_get_without_BoundCheck(sora::Array* array, int32_t index) { return array->elements<int64_t>()[index]; }

void Kotlin_LongArray_set_without_BoundCheck(sora::Array* array, int32_t index, int64_t value) { array->elements<int64_t>()[index] = value; }

double Kotlin_DoubleArray_get_without_BoundCheck(sora::Array* array, int32_t index) { return array->elements<double>()[index]; }

void Kotlin_DoubleArray_set_without_BoundCheck(sora::Array* array, int32_t index, double value) { array->elements<double>()[index] = value; }

}
