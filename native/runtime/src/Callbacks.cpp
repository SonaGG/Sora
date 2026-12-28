#include "Platform.h"
#include "World.h"

namespace sora {

struct Interruption {
    uintptr_t anchorStack;
    uintptr_t anchorAddress;
    uint64_t state;
};

}

extern "C" {

void sora_enter_callback(sora::Interruption* saved) {
    auto& thread = sora_thread;
    *saved = {thread.anchorStack, thread.anchorAddress, thread.state};
    if (thread.state == sora::Thread::kDetached) {
        sora::detachWhenThreadEnds();
        sora::world.attach();
    } else if (thread.state == sora::Thread::kOutside) {
        sora::world.enter();
    }
}

void sora_leave_callback(const sora::Interruption* saved) {
    if (saved->state == sora::Thread::kRunning) return;
    auto& thread = sora_thread;
    thread.anchorStack = saved->anchorStack;
    thread.anchorAddress = saved->anchorAddress;
    sora::World::leave();
}

}
