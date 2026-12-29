#include "WrappedCollections.h"

namespace sora {

uint64_t collectionCount(id self, SEL) {
    Inside inside;
    int32_t size = 0;
    complete(sora_collection_size(wrappedTarget(self), &size));
    return static_cast<uint64_t>(size);
}

void addToCollection(id self, SEL, id object) {
    Inside inside;
    auto* element = elementToManaged(object, false);
    complete(sora_collection_add(wrappedTarget(self), element));
}

}
