#include "RootScope.h"
#include "WrappedCollections.h"

namespace sora {

namespace {

uint64_t count(id self, SEL) {
    Inside inside;
    int32_t size = 0;
    complete(sora_map_size(wrappedTarget(self), &size));
    return static_cast<uint64_t>(size);
}

id objectForKey(id self, SEL, id object) {
    if (!object) return nullptr;
    Inside inside;
    auto* key = elementToManaged(object, false);
    RootScope scope(&key, 1);
    Object* value = nullptr;
    complete(sora_map_get(wrappedTarget(self), key, &value));
    if (value) return objc_autorelease(toForeign(value));
    bool isContained = false;
    complete(sora_map_contains_key(wrappedTarget(self), key, &isContained));
    return isContained ? foundation.null : nullptr;
}

id keyEnumerator(id self, SEL) {
    Inside inside;
    Object* iterator = nullptr;
    complete(sora_map_key_iterator(wrappedTarget(self), &iterator));
    return objc_autorelease(wrappedIterators.wrap(iterator));
}

void setObject(id self, SEL, id object, id keyObject) {
    Inside inside;
    auto* key = elementToManaged(keyObject, false);
    RootScope scope(&key, 1);
    auto* value = elementToManaged(object, false);
    complete(sora_map_set(wrappedTarget(self), key, value));
}

void removeObject(id self, SEL, id keyObject) {
    Inside inside;
    auto* key = elementToManaged(keyObject, false);
    complete(sora_map_remove(wrappedTarget(self), key));
}

const ForeignMethod kReading[] = {
    {"count", "Q@:", reinterpret_cast<IMP>(count), false},
    {"objectForKey:", "@@:@", reinterpret_cast<IMP>(objectForKey), false},
    {"keyEnumerator", "@@:", reinterpret_cast<IMP>(keyEnumerator), false},
};

const ForeignMethod kWriting[] = {
    {"count", "Q@:", reinterpret_cast<IMP>(count), false},
    {"objectForKey:", "@@:@", reinterpret_cast<IMP>(objectForKey), false},
    {"keyEnumerator", "@@:", reinterpret_cast<IMP>(keyEnumerator), false},
    {"setObject:forKey:", "v@:@@", reinterpret_cast<IMP>(setObject), false},
    {"removeObjectForKey:", "v@:@", reinterpret_cast<IMP>(removeObject), false},
};

}

constinit WrapperClass wrappedMaps{"SoraMap", &Foundation::dictionary, kReading, "NSCopying"};
constinit WrapperClass wrappedMutableMaps{"SoraMutableMap", &Foundation::mutableDictionary, kWriting};

}
