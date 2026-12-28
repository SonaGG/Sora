#include "PinTable.h"

namespace sora {

void PinTable::add(Object* object) {
    if (object->state & Object::kPinned) {
        ++find(object).count;
        return;
    }
    object->setBits(Object::kPinned);
    pins_.push({object, 1});
}

void PinTable::remove(Object* object) {
    auto& pin = find(object);
    if (--pin.count) return;
    object->clearBits(Object::kPinned);
    pin = pins_.pop();
}

PinTable::Pin& PinTable::find(Object* object) {
    size_t index = pins_.size();
    while (pins_[--index].object != object) {}
    return pins_[index];
}

}
