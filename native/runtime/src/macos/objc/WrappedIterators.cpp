#include "WrappedCollections.h"

namespace sora {

namespace {

id nextObject(id self, SEL) {
    Inside inside;
    bool hasNext = false;
    complete(sora_iterator_has_next(wrappedTarget(self), &hasNext));
    if (!hasNext) return nullptr;
    Object* element = nullptr;
    complete(sora_iterator_next(wrappedTarget(self), &element));
    return objc_autorelease(elementToForeign(element));
}

const ForeignMethod kMethods[] = {{"nextObject", "@@:", reinterpret_cast<IMP>(nextObject), false}};

}

constinit WrapperClass wrappedIterators{"SoraIterator", &Foundation::enumerator, kMethods};

}
