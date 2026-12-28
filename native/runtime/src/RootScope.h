#pragma once

#include "StackWalker.h"
#include "Thread.h"

namespace sora {

struct RootScope {
    RootScope* previous;
    Object** objects;
    size_t count;

    RootScope(Object** objects, size_t count) : previous(sora_thread.roots), objects(objects), count(count) { sora_thread.roots = this; }
    ~RootScope() { sora_thread.roots = previous; }
    RootScope(const RootScope&) = delete;
    RootScope& operator=(const RootScope&) = delete;

    void visit(RootVisitor visitor, void* context) {
        for (size_t index = 0; index < count; ++index) visitor(context, reinterpret_cast<uintptr_t*>(&objects[index]));
    }

    static void leave(uintptr_t stackPointer) {
        while (sora_thread.roots && reinterpret_cast<uintptr_t>(sora_thread.roots) < stackPointer) sora_thread.roots = sora_thread.roots->previous;
    }
};

}
