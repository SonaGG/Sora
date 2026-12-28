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

    WeakReference* take() {
        auto* reference = first_;
        if (reference) first_ = reference->next;
        return reference;
    }

private:
    WeakReference* first_;
};

}
