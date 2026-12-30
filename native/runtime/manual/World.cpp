#include "World.h"

#include "OwnedSpace.h"

uint32_t sora_stop_requested;

namespace sora {

World world;

void World::attach() {
    auto& self = sora_thread;
    if (self.state != Thread::kDetached) return;
    self.identity = __atomic_add_fetch(&lastIdentity_, 4, __ATOMIC_RELAXED);
    self.setState(Thread::kRunning);
}

void World::detach() {
    auto& self = sora_thread;
    if (self.state == Thread::kDetached) return;
    if (self.beforeDetach) self.beforeDetach();
    self.beforeDetach = nullptr;
    self.locals = nullptr;
    returnOwned();
    self.resetBuffers();
    self.setState(Thread::kDetached);
}

bool World::stop() { return false; }

void World::resume() {}

void World::poll() {}

void World::enter() { sora_thread.setState(Thread::kRunning); }

}
