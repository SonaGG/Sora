#include "WrappedCollections.h"

namespace sora {

namespace {

id memberOf(id self, SEL, id object) {
    if (!object) return nullptr;
    Inside inside;
    auto* element = elementToManaged(object, false);
    if (!element) {
        bool isContained = false;
        complete(sora_set_contains(wrappedTarget(self), nullptr, &isContained));
        return isContained ? foundation.null : nullptr;
    }
    Object* found = nullptr;
    complete(sora_set_element(wrappedTarget(self), element, &found));
    return found ? objc_autorelease(toForeign(found)) : nullptr;
}

id objectEnumerator(id self, SEL) {
    Inside inside;
    Object* iterator = nullptr;
    complete(sora_set_iterator(wrappedTarget(self), &iterator));
    return objc_autorelease(wrappedIterators.wrap(iterator));
}

void removeObject(id self, SEL, id object) {
    Inside inside;
    auto* element = elementToManaged(object, false);
    complete(sora_collection_remove(wrappedTarget(self), element));
}

const ForeignMethod kReading[] = {
    {"count", "Q@:", reinterpret_cast<IMP>(collectionCount), false},
    {"member:", "@@:@", reinterpret_cast<IMP>(memberOf), false},
    {"objectEnumerator", "@@:", reinterpret_cast<IMP>(objectEnumerator), false},
};

const ForeignMethod kWriting[] = {
    {"count", "Q@:", reinterpret_cast<IMP>(collectionCount), false},
    {"member:", "@@:@", reinterpret_cast<IMP>(memberOf), false},
    {"objectEnumerator", "@@:", reinterpret_cast<IMP>(objectEnumerator), false},
    {"addObject:", "v@:@", reinterpret_cast<IMP>(addToCollection), false},
    {"removeObject:", "v@:@", reinterpret_cast<IMP>(removeObject), false},
};

}

constinit WrapperClass wrappedSets{"SoraSet", &Foundation::set, kReading, "NSCopying"};
constinit WrapperClass wrappedMutableSets{"SoraMutableSet", &Foundation::mutableSet, kWriting};

}
