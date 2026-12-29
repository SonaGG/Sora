#include "ForeignCollections.h"

extern "C" {

int32_t Kotlin_NSSetAsKSet_getSize(sora::Object* self) { return sora::countOf(sora::Receiver(self)); }

bool Kotlin_NSSetAsKSet_contains(sora::Object* self, sora::Object* element) {
    sora::Receiver receiver(self);
    auto wanted = sora::elementToForeign(element);
    BOOL isContained;
    sora::outside([&, set = receiver.get()] {
        isContained = sora::send<BOOL>(set, sora::selectors.containsObject, wanted);
        objc_release(wanted);
    });
    return isContained;
}

sora::Object* Kotlin_NSSetAsKSet_getElement(sora::Object* self, sora::Object* element) {
    sora::Receiver receiver(self);
    auto wanted = sora::elementToForeign(element);
    id found;
    sora::outside([&, set = receiver.get()] {
        found = objc_retain(sora::send(set, sora::selectors.member, wanted));
        objc_release(wanted);
    });
    return sora::elementToManaged(found, true);
}

sora::Object* Kotlin_NSSetAsKSet_iterator(sora::Object* self) {
    return sora::iterate(sora::Receiver(self), sora::selectors.objectEnumerator);
}

}
