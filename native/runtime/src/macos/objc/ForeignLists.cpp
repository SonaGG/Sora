#include "ForeignCollections.h"

namespace sora {

namespace {

id elementAt(const Receiver& list, int32_t index) {
    id element = nullptr;
    auto isInside = false;
    outside([&, array = list.get()] {
        isInside = index >= 0 && static_cast<uint64_t>(index) < send<uint64_t>(array, selectors.count);
        if (isInside) element = objc_retain(send(array, selectors.objectAtIndex, static_cast<uint64_t>(index)));
    });
    if (!isInside) sora_throw_index_out_of_bounds_exception();
    return element;
}

}

}

extern "C" {

int32_t Kotlin_NSArrayAsKList_getSize(sora::Object* self) { return sora::countOf(sora::Receiver(self)); }

sora::Object* Kotlin_NSArrayAsKList_get(sora::Object* self, int32_t index) {
    sora::Receiver receiver(self);
    return sora::elementToManaged(sora::elementAt(receiver, index), true);
}

void Kotlin_NSMutableArrayAsKMutableList_add(sora::Object* self, int32_t index, sora::Object* element) {
    sora::Receiver receiver(self);
    auto added = sora::elementToForeign(element);
    auto isInside = false;
    sora::outside([&, array = receiver.get()] {
        isInside = index >= 0 && static_cast<uint64_t>(index) <= sora::send<uint64_t>(array, sora::selectors.count);
        if (isInside) sora::send<void>(array, sora::selectors.insertObject, added, static_cast<uint64_t>(index));
        objc_release(added);
    });
    if (!isInside) sora_throw_index_out_of_bounds_exception();
}

sora::Object* Kotlin_NSMutableArrayAsKMutableList_removeAt(sora::Object* self, int32_t index) {
    sora::Receiver receiver(self);
    auto removed = sora::elementAt(receiver, index);
    sora::outside([&, array = receiver.get()] { sora::send<void>(array, sora::selectors.removeObjectAtIndex, static_cast<uint64_t>(index)); });
    return sora::elementToManaged(removed, true);
}

sora::Object* Kotlin_NSMutableArrayAsKMutableList_set(sora::Object* self, int32_t index, sora::Object* element) {
    sora::Receiver receiver(self);
    sora::Object* stored = element;
    sora::RootScope scope(&stored, 1);
    auto replaced = sora::elementAt(receiver, index);
    auto added = sora::elementToForeign(stored);
    sora::outside([&, array = receiver.get()] {
        sora::send<void>(array, sora::selectors.replaceObject, static_cast<uint64_t>(index), added);
        objc_release(added);
    });
    return sora::elementToManaged(replaced, true);
}

}
