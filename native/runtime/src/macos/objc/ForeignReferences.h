#pragma once

#include "Foundation.h"
#include "Object.h"

namespace sora {

Object* wrapForeign(id owned, TypeInfo* type);
Object* toManaged(id object, bool isOwned);
id toForeign(Object* object);

inline Object* takeForeign(id owned) { return toManaged(owned, true); }
inline Object* elementToManaged(id object, bool isOwned) { return object == foundation.null ? nullptr : toManaged(object, isOwned); }
inline id elementToForeign(Object* object) { return object ? toForeign(object) : foundation.null; }

}

extern "C" {

void sora_objc_release(void* object);
void* sora_objc_retained(sora::Object* object);
sora::Object* Kotlin_Interop_refFromObjC(void* object);

}
