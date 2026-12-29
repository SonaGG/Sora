#include "WrappedCollections.h"

namespace sora {

namespace {

int32_t indexOf(uint64_t index) { return index > INT32_MAX ? -1 : static_cast<int32_t>(index); }

id objectAtIndex(id self, SEL, uint64_t index) {
    Inside inside;
    Object* element = nullptr;
    complete(sora_list_get(wrappedTarget(self), indexOf(index), &element));
    return objc_autorelease(elementToForeign(element));
}

void insertObject(id self, SEL, id object, uint64_t index) {
    Inside inside;
    auto* element = elementToManaged(object, false);
    complete(sora_list_insert(wrappedTarget(self), indexOf(index), element));
}

void removeObjectAtIndex(id self, SEL, uint64_t index) {
    Inside inside;
    complete(sora_list_remove(wrappedTarget(self), indexOf(index)));
}

void removeLastObject(id self, SEL) {
    Inside inside;
    complete(sora_list_remove_last(wrappedTarget(self)));
}

void replaceObject(id self, SEL, uint64_t index, id object) {
    Inside inside;
    auto* element = elementToManaged(object, false);
    complete(sora_list_set(wrappedTarget(self), indexOf(index), element));
}

const ForeignMethod kReading[] = {
    {"count", "Q@:", reinterpret_cast<IMP>(collectionCount), false},
    {"objectAtIndex:", "@@:Q", reinterpret_cast<IMP>(objectAtIndex), false},
};

const ForeignMethod kWriting[] = {
    {"count", "Q@:", reinterpret_cast<IMP>(collectionCount), false},
    {"objectAtIndex:", "@@:Q", reinterpret_cast<IMP>(objectAtIndex), false},
    {"insertObject:atIndex:", "v@:@Q", reinterpret_cast<IMP>(insertObject), false},
    {"removeObjectAtIndex:", "v@:Q", reinterpret_cast<IMP>(removeObjectAtIndex), false},
    {"addObject:", "v@:@", reinterpret_cast<IMP>(addToCollection), false},
    {"removeLastObject", "v@:", reinterpret_cast<IMP>(removeLastObject), false},
    {"replaceObjectAtIndex:withObject:", "v@:Q@", reinterpret_cast<IMP>(replaceObject), false},
};

}

constinit WrapperClass wrappedLists{"SoraList", &Foundation::array, kReading, "NSCopying"};
constinit WrapperClass wrappedMutableLists{"SoraMutableList", &Foundation::mutableArray, kWriting};

}
