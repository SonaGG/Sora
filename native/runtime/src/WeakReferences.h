#pragma once

#include "Object.h"

namespace sora {

struct WeakReference : Object {
    Object* target;
    WeakReference* next;
};

class WeakReferences {
public:
    void add(Object* object) {
        auto* reference = static_cast<WeakReference*>(object);
        reference->next = first_;
        first_ = reference;
    }

    template <typename Survivor, typename Revisit>
    void update(Survivor survivor, Revisit revisit) {
        while (auto* reference = first_) {
            first_ = reference->next;
            if (!reference->target) continue;
            reference->target = survivor(reference->target);
            revisit(reference);
        }
    }

private:
    WeakReference* first_;
};

}
