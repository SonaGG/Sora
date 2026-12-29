#pragma once

#include "Heap.h"

namespace sora {

inline Object* targetOf(ReferenceSlot* slot) {
    if (!slot) return nullptr;
    auto* object = slot->object;
    if (sora_marking) heap.keep(object);
    return object;
}

}
