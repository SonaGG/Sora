#include "ForeignClassTable.h"
#include "ForeignTypes.h"
#include "String.h"

extern "C" {

sora::TypeInfo* Kotlin_ObjCInterop_getTypeInfoForClass(void*) { return nullptr; }

sora::TypeInfo* Kotlin_ObjCInterop_getTypeInfoForProtocol(void*) { return nullptr; }

sora::TypeInfo* Kotlin_ObjCInterop_getTypeInfoForObjCClassPtr(void* cls) {
    auto* entry = sora::foreignClasses.of(static_cast<Class>(cls));
    return entry && entry->type ? entry->type : &sora_foreign_object_type;
}

sora::String* Kotlin_native_internal_reflect_objCNameOrNull(sora::TypeInfo*) { return nullptr; }

}
