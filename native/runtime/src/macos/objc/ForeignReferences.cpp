#include "ForeignReferences.h"

#include "ForeignClassTable.h"
#include "ForeignNumbers.h"
#include "ForeignObjects.h"
#include "ForeignStrings.h"
#include "ForeignTypes.h"
#include "ForeignWord.h"
#include "ManagedReferences.h"
#include "Outside.h"
#include "RootScope.h"

namespace sora {

namespace {

Object* wrap(id object, bool isOwned, TypeInfo* type) {
    if (!isOwned && !isTagged(object)) outside([object] { objc_retain(object); });
    return wrapForeign(object, type);
}

Object* wrapCollection(id object, bool isOwned, TypeInfo* type) { return wrap(object, isOwned, type ? type : &sora_foreign_object_type); }

Object* releasing(id object, bool isOwned, Object* result) {
    if (!isOwned || isTagged(object)) return result;
    RootScope scope(&result, 1);
    objc_release(object);
    return result;
}

}

Object* wrapForeign(id owned, TypeInfo* type) {
    if (!owned) return nullptr;
    foreignObjects.releasePending();
    auto* result = heap.allocate(type, 0);
    foreignWord(result) = owned;
    if (!isTagged(owned)) foreignObjects.add(result, ForeignObjects::kObject);
    return result;
}

Object* toManaged(id object, bool isOwned) {
    if (!object) return nullptr;
    auto* entry = foreignClasses.of(object);
    switch (entry ? entry->kind : ForeignKind::kObject) {
        case ForeignKind::kObject: return wrap(object, isOwned, &sora_foreign_object_type);
        case ForeignKind::kString: return releasing(object, isOwned, readString(object));
        case ForeignKind::kNumber: return releasing(object, isOwned, readNumber(object));
        case ForeignKind::kBoolean: return releasing(object, isOwned, readBoolean(object));
        case ForeignKind::kList: return wrapCollection(object, isOwned, &sora_foreign_list_type);
        case ForeignKind::kMutableList: return wrapCollection(object, isOwned, &sora_foreign_mutable_list_type);
        case ForeignKind::kSet: return wrapCollection(object, isOwned, &sora_foreign_set_type);
        case ForeignKind::kMap: return wrapCollection(object, isOwned, &sora_foreign_map_type);
        case ForeignKind::kInstance:
        case ForeignKind::kWrapper: return releasing(object, isOwned, targetOf(entry->slotOf(object)));
    }
    __builtin_unreachable();
}

}

extern "C" {

sora::Object* Kotlin_Interop_refFromObjC(void* object) { return sora::toManaged(static_cast<id>(object), false); }

sora::Object* sora_objc_adopt(void* owned) { return sora::takeForeign(static_cast<id>(owned)); }

sora::Object* sora_objc_wrap(void* owned, sora::TypeInfo* type) { return sora::wrapForeign(static_cast<id>(owned), type); }

sora::Object* Kotlin_Interop_CreateObjCObjectHolder(void* object) {
    auto* foreign = static_cast<id>(object);
    return foreign ? sora::wrap(foreign, false, &sora_foreign_object_type) : nullptr;
}

}
