#include "Heap.h"
#include "Platform.h"
#include "Thread.h"

extern "C" {

bool Kotlin_native_runtime_Debugging_dumpMemory(int64_t) { return false; }

bool Kotlin_Debugging_isPermanent(sora::Object* object) { return !sora::heap.contains(object); }

bool Kotlin_Debugging_isStack(sora::Object*) { return false; }

bool Kotlin_Debugging_isThreadStateRunnable() { return sora_thread.isRunning(); }

int64_t Kotlin_MemoryUsageInfo_getPeakResidentSetSizeBytes() { return sora::peakResidentBytes(); }

}
