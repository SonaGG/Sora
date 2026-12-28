#include "WeakReferences.h"

#include "RootScope.h"

extern "C" {

extern sora::TypeInfo sora_weak_reference_type;
sora::Object* sora_allocate(sora::TypeInfo* type, uint32_t elementCount);

sora::Object* Konan_getWeakReferenceImpl(sora::Object* target) {
    sora::RootScope scope(&target, 1);
    auto* reference = static_cast<sora::WeakReference*>(sora_allocate(&sora_weak_reference_type, 0));
    reference->target = target;
    return reference;
}

}
