#include "WeakReferences.h"

#include "Array.h"
#include "Heap.h"
#include "RootScope.h"

namespace {

void update(sora::Heap& heap) {
    while (auto* reference = heap.weakReferences().take()) {
        if (!reference->target) continue;
        reference->target = heap.survivor(reference->target);
        if (heap.isYoung(reference->target)) heap.retain(reference);
    }
}

}

extern "C" {

extern sora::TypeInfo sora_weak_reference_type;

sora::Object* sora_weak_target(sora::WeakReference* reference) {
    auto* target = reference->target;
    if (sora_marking) sora::heap.keep(target);
    return target;
}

sora::Object* Konan_getWeakReferenceImpl(sora::Object* target) {
    auto* type = target->typeInfo();
    auto createForeign = sora::heap.weakReferences().foreignCreator();
    if (type->isForeign() && !type->isForeignSubclass() && createForeign) {
        if (auto* reference = createForeign(target)) return reference;
    }
    sora::heap.afterMarking(sora::Heap::kWeakReferences, update);
    sora::RootScope scope(&target, 1);
    auto* reference = static_cast<sora::WeakReference*>(sora_allocate(&sora_weak_reference_type, 0));
    reference->target = target;
    return reference;
}

}
