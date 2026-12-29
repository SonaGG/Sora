#include "Platform.h"
#include "Startup.h"
#include "World.h"

namespace sora {

struct Interruption {
    uintptr_t anchorStack;
    uintptr_t anchorAddress;
    uint64_t state;
    const Frame* frame;
};

}

extern "C" {

void sora_enter_callback(sora::Interruption* saved) {
    auto& thread = sora_thread;
    *saved = {thread.anchorStack, thread.anchorAddress, thread.state, thread.frame};
    thread.frame = nullptr;
    if (thread.state == sora::Thread::kDetached) {
        sora::detachWhenThreadEnds();
        sora::startLibrary();
        sora::world.attach();
    }
    if (thread.state == sora::Thread::kOutside) sora::world.enter();
}

void sora_leave_callback(const sora::Interruption* saved) {
    auto& thread = sora_thread;
    thread.frame = saved->frame;
    if (saved->state == sora::Thread::kRunning) return;
    thread.anchorStack = saved->anchorStack;
    thread.anchorAddress = saved->anchorAddress;
    sora::World::leave();
}

}
