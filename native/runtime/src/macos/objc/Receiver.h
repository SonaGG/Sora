#pragma once

#include "ForeignWord.h"
#include "RootScope.h"

namespace sora {

class Receiver {
public:
    explicit Receiver(Object* object) : object_(object), scope_(&object_, 1) {}
    Receiver(const Receiver&) = delete;
    Receiver& operator=(const Receiver&) = delete;

    Object* object() const { return object_; }
    id get() const { return idOf(object_); }

private:
    Object* object_;
    RootScope scope_;
};

}
