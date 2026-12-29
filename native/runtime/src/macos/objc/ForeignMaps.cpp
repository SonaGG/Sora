#include "ForeignCollections.h"

namespace sora {

namespace {

id valueFor(const Receiver& map, Object* key) {
    auto wanted = elementToForeign(key);
    id value;
    outside([&, dictionary = map.get()] {
        value = objc_retain(send(dictionary, selectors.objectForKey, wanted));
        objc_release(wanted);
    });
    return value;
}

}

}

extern "C" {

int32_t Kotlin_NSDictionaryAsKMap_getSize(sora::Object* self) { return sora::countOf(sora::Receiver(self)); }

bool Kotlin_NSDictionaryAsKMap_containsKey(sora::Object* self, sora::Object* key) {
    sora::Receiver receiver(self);
    auto value = sora::valueFor(receiver, key);
    sora_objc_release(value);
    return value;
}

bool Kotlin_NSDictionaryAsKMap_containsValue(sora::Object* self, sora::Object* value) {
    sora::Receiver receiver(self);
    auto wanted = sora::elementToForeign(value);
    uint64_t count;
    sora::outside([&, dictionary = receiver.get()] {
        auto* pool = objc_autoreleasePoolPush();
        count = sora::send<uint64_t>(sora::send(dictionary, sora::selectors.allKeysForObject, wanted), sora::selectors.count);
        objc_autoreleasePoolPop(pool);
        objc_release(wanted);
    });
    return count;
}

sora::Object* Kotlin_NSDictionaryAsKMap_get(sora::Object* self, sora::Object* key) {
    sora::Receiver receiver(self);
    return sora::elementToManaged(sora::valueFor(receiver, key), true);
}

sora::Object* Kotlin_NSDictionaryAsKMap_getOrThrowConcurrentModification(sora::Object* self, sora::Object* key) {
    sora::Receiver receiver(self);
    auto value = sora::valueFor(receiver, key);
    if (!value) Kotlin_ObjCExport_ThrowCollectionConcurrentModification();
    return sora::elementToManaged(value, true);
}

bool Kotlin_NSDictionaryAsKMap_containsEntry(sora::Object* self, sora::Object* key, sora::Object* value) {
    sora::Receiver receiver(self);
    sora::RootScope scope(&value, 1);
    auto found = sora::valueFor(receiver, key);
    if (!found) return false;
    auto wanted = sora::elementToForeign(value);
    BOOL isEqual;
    sora::outside([&] {
        isEqual = sora::send<BOOL>(found, sora::selectors.isEqual, wanted);
        objc_release(wanted);
        objc_release(found);
    });
    return isEqual;
}

sora::Object* Kotlin_NSDictionaryAsKMap_keyIterator(sora::Object* self) {
    return sora::iterate(sora::Receiver(self), sora::selectors.keyEnumerator);
}

sora::Object* Kotlin_NSDictionaryAsKMap_valueIterator(sora::Object* self) {
    return sora::iterate(sora::Receiver(self), sora::selectors.objectEnumerator);
}

}
