#include "ForeignReferences.h"
#include "ForeignWord.h"
#include "Outside.h"

extern "C" {

void sora_objc_release(void* object) {
    auto foreign = static_cast<id>(object);
    if (!foreign || sora::isTagged(foreign)) return;
    sora::outside([foreign] { objc_release(foreign); });
}

void* sora_objc_autorelease(void* object) { return objc_autoreleaseReturnValue(static_cast<id>(object)); }

void* sora_objc_protocol(const char* name) { return objc_getProtocol(name); }

void* Kotlin_objc_retain_inNative(void* object) {
    sora::outside([object] { objc_retain(static_cast<id>(object)); });
    return object;
}

void Kotlin_objc_release_inNative(void* object) { sora_objc_release(object); }

void* Kotlin_objc_retainAutoreleaseReturnValue_inNative(void* object) {
    sora::outside([object] { objc_retainAutoreleaseReturnValue(static_cast<id>(object)); });
    return object;
}

void* Kotlin_objc_allocWithZone(void* cls) {
    id object;
    sora::outside([&] { object = objc_allocWithZone(static_cast<Class>(cls)); });
    return object;
}

void Kotlin_objc_detachObjCObject(sora::Object* object) {
    if (object->typeInfo()->isForeignSubclass()) return;
    auto& word = sora::foreignWord(object);
    auto* detached = word;
    word = nullptr;
    sora_objc_release(detached);
}

}
