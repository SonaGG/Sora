#include "ForeignWeakReferences.h"

#include "ForeignObjects.h"
#include "ForeignReferences.h"
#include "ForeignTypes.h"
#include "Outside.h"
#include "Receiver.h"

extern "C" {

void Konan_ObjCInterop_initWeakReference(sora::Object* self, void* object) {
    sora::Receiver receiver(self);
    auto* cell = static_cast<id*>(sora::allocateNative(sizeof(id)));
    if (!cell) sora::fail("out of memory");
    sora::outside([=] { objc_initWeak(cell, static_cast<id>(object)); });
    sora::foreignWord(receiver.object()) = cell;
    sora::foreignObjects.add(receiver.object(), sora::ForeignObjects::kWeakCell);
}

sora::Object* Konan_ObjCInterop_getWeakReference(sora::Object* self) {
    sora::Receiver receiver(self);
    id object;
    sora::outside([&object, cell = static_cast<id*>(sora::foreignWord(self))] { object = objc_loadWeakRetained(cell); });
    return sora::takeForeign(object);
}

}

namespace sora {

Object* createForeignWeakReference(Object* target) {
    if (!&sora_foreign_weak_reference_type) return nullptr;
    Receiver receiver(target);
    Object* reference = heap.allocate(&sora_foreign_weak_reference_type, 0);
    RootScope scope(&reference, 1);
    Konan_ObjCInterop_initWeakReference(reference, receiver.get());
    return reference;
}

}
