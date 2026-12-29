#include "Threading.h"

#include <pthread.h>
#include <sched.h>

#include "Platform.h"
#include "StackBottom.h"

namespace sora {

namespace {

struct Start {
    void (*routine)(void*);
    void* argument;
};

void* run(void* parameter) {
    auto start = *static_cast<Start*>(parameter);
    freeNative(parameter);
    sora_run_first(start.routine, start.argument);
    return nullptr;
}

}

void yieldProcessor() { sched_yield(); }

bool startThread(void (*routine)(void*), void* argument) {
    prepareSynchronization();
    auto* start = static_cast<Start*>(allocateNative(sizeof(Start)));
    *start = {routine, argument};
    pthread_t thread;
    if (pthread_create(&thread, nullptr, run, start)) {
        freeNative(start);
        return false;
    }
    pthread_detach(thread);
    return true;
}

}
