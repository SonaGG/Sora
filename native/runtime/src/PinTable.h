#pragma once

#include "ReservedList.h"

namespace sora {

class PinTable {
public:
    void initialize() { pins_.initialize(); }
    void add(Object* object);
    void remove(Object* object);

    template <typename Visit>
    void visit(Visit visit) {
        for (size_t index = 0; index < pins_.size(); ++index) visit(pins_[index].object);
    }

    template <typename Keep>
    void retain(Keep keep) {
        size_t count = 0;
        for (size_t index = 0; index < pins_.size(); ++index) {
            if (keep(pins_[index].object)) pins_[count++] = pins_[index];
        }
        pins_.shrink(count);
    }

private:
    struct Pin {
        Object* object;
        size_t count;
    };

    Pin& find(Object* object);

    ReservedList<Pin> pins_;
};

}
