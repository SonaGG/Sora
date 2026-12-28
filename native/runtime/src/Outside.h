#pragma once

#include "Frame.h"
#include "World.h"

namespace sora {

template <typename Action>
void outside(Action action) {
    Frame::capture([&](Frame& frame) {
        sora_thread.frame = &frame;
        World::leave();
        action();
        world.enter();
        sora_thread.frame = nullptr;
    });
}

}
