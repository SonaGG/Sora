#include "Interruption.h"
#include "Platform.h"
#include "Startup.h"
#include "World.h"

extern "C" {

void sora_enter_callback(sora::Interruption* saved) {
    auto& thread = sora_thread;
    *saved = {thread.anchorStack, thread.anchorAddress, thread.state, thread.frame, thread.interruption};
    thread.interruption = saved;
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
    thread.interruption = saved->previous;
    if (saved->state == sora::Thread::kRunning) return;
    thread.anchorStack = saved->anchorStack;
    thread.anchorAddress = saved->anchorAddress;
    sora::World::leave();
}

}
