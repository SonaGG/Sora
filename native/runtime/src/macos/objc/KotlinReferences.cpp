#include "ForeignNumbers.h"
#include "ForeignReferences.h"
#include "ForeignStrings.h"
#include "KotlinCollections.h"
#include "Outside.h"
#include "Receiver.h"
#include "WrapperClass.h"

namespace sora {

namespace {

id retained(Object* object) {
    auto foreign = idOf(object);
    if (!foreign || isTagged(foreign)) return foreign;
    if (object->typeInfo()->isForeignSubclass()) return objc_retain(foreign);
    Receiver receiver(object);
    outside([foreign] { objc_retain(foreign); });
    return foreign;
}

WrapperClass& wrapperFor(KotlinKind kind) {
    auto writesLists = sora_list_insert != nullptr;
    auto writesCollections = sora_collection_add != nullptr;
    auto writesMaps = sora_map_set != nullptr;
    switch (kind) {
        case KotlinKind::kMutableList:
        case KotlinKind::kList:
            if (!sora_list_get) return wrappedObjects;
            return kind == KotlinKind::kMutableList && writesLists ? wrappedMutableLists : wrappedLists;
        case KotlinKind::kMutableSet:
        case KotlinKind::kSet:
            if (!sora_set_iterator) return wrappedObjects;
            return kind == KotlinKind::kMutableSet && writesCollections ? wrappedMutableSets : wrappedSets;
        case KotlinKind::kMutableMap:
        case KotlinKind::kMap:
            if (!sora_map_get) return wrappedObjects;
            return kind == KotlinKind::kMutableMap && writesMaps ? wrappedMutableMaps : wrappedMaps;
        default: return wrappedObjects;
    }
}

}

id toForeign(Object* object) {
    if (!object) return nullptr;
    if (object->typeInfo()->isForeign()) return retained(object);
    auto kind = kindOf(object);
    if (kind == KotlinKind::kString) return toForeignString(static_cast<String*>(object));
    if (kind >= KotlinKind::kBoolean && kind <= KotlinKind::kULong) return toForeignNumber(object, kind);
    return wrapperFor(kind).wrap(object);
}

}

extern "C" {

void* sora_objc_retained(sora::Object* object) { return sora::toForeign(object); }

void* sora_objc_id(sora::Object* object) { return object ? sora::idOf(object) : nullptr; }

void* Kotlin_Interop_refToObjC(sora::Object* object) {
    if (!object) return nullptr;
    if (object->typeInfo()->isForeign()) return sora::idOf(object);
    return objc_autorelease(sora::toForeign(object));
}

}
