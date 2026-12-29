#pragma once

#include "Object.h"

namespace sora {

struct WeakReference : Object {
    Object* target;
    WeakReference* next;
};

class WeakReferences {
public:
    using Create = Object* (*)(Object* target);

    void createForeignWith(Create create) { createForeign_ = create; }
    Create foreignCreator() const { return createForeign_; }

    void add(Object* object) {
        auto* reference = static_cast<WeakReference*>(object);
        reference->next = __atomic_load_n(&first_, __ATOMIC_RELAXED);
        while (!__atomic_compare_exchange_n(&first_, &reference->next, reference, true, __ATOMIC_RELEASE, __ATOMIC_RELAXED)) {}
    }

    WeakReference* take() {
        auto* reference = first_;
        if (reference) first_ = reference->next;
        return reference;
    }

private:
    WeakReference* first_;
    Create createForeign_;
};

}
