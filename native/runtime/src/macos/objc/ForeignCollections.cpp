#include "ForeignCollections.h"

#include "ForeignTypes.h"

namespace sora {

int32_t countOf(const Receiver& collection) {
    uint64_t count;
    outside([&, foreign = collection.get()] { count = send<uint64_t>(foreign, selectors.count); });
    if (count > INT32_MAX) Kotlin_ObjCExport_ThrowCollectionTooLarge();
    return static_cast<int32_t>(count);
}

Object* iterate(const Receiver& collection, SEL enumerator) {
    id iterator;
    outside([&, foreign = collection.get()] { iterator = objc_retain(send(foreign, enumerator)); });
    return wrapForeign(iterator, &sora_foreign_iterator_type);
}

}
