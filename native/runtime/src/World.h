#pragma once

#include "Mutex.h"
#include "Thread.h"

namespace sora {

class World {
public:
    void attach();
    void detach();
    bool stop();
    void resume();
    void poll();
    void enter();

    static void leave() { sora_thread.setState(Thread::kOutside); }

    template <typename Visit>
    void visitThreads(Visit visit) {
        for (auto* thread = threads_; thread; thread = thread->next) visit(*thread);
    }

private:
    bool isAlone() const { return threads_ == &sora_thread && !sora_thread.next; }
    void lockWhileRunning();
    void awaitThreads();

    Mutex registry_;
    Thread* threads_;
    uint32_t lastIdentity_;
};

extern World world;

}

extern "C" uint32_t sora_stop_requested;
