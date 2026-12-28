#include "KotlinCalls.h"
#include "Platform.h"
#include "Threading.h"
#include "World.h"

namespace {

void run(void* routine) {
    sora::world.attach();
    if (auto* failure = sora_run_operation(static_cast<sora::ReferenceSlot*>(routine))) Kotlin_processUnhandledException(failure);
    sora::world.detach();
}

}

extern "C" void Kotlin_native_concurrent_startThreadImpl(sora::ReferenceSlot* routine) {
    if (!sora::startThread(run, routine)) sora::fail("cannot start a thread");
}
