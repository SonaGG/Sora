#include "Alias.h"
#include "Heap.h"

extern "C" {

void sora_keep(sora::Object* object) { sora::heap.keep(object); }

sora::ReferenceSlot* Kotlin_native_internal_ref_createRetainedExternalRCRef(sora::Object* object) {
    return object ? sora::heap.references().create(object, 1) : nullptr;
}

sora::ReferenceSlot* Kotlin_native_internal_ref_createUnretainedExternalRCRef(sora::Object* object) {
    return object ? sora::heap.references().create(object, 0) : nullptr;
}

void Kotlin_native_internal_ref_disposeExternalRCRef(sora::ReferenceSlot* slot) {
    if (slot) sora::heap.references().dispose(slot);
}

sora::Object* Kotlin_native_internal_ref_dereferenceExternalRCRef(sora::ReferenceSlot* slot) {
    if (!slot) return nullptr;
    if (sora_marking) sora_keep(slot->object);
    return slot->object;
}

SORA_ALIAS(sora::Object*, Kotlin_native_internal_ref_dereferenceExternalRCRefOrNull, (sora::ReferenceSlot* slot), Kotlin_native_internal_ref_dereferenceExternalRCRef);

void Kotlin_native_internal_ref_retainExternalRCRef(sora::ReferenceSlot* slot) {
    if (!slot) return;
    if (sora_marking) sora_keep(slot->object);
    __atomic_fetch_add(&slot->count, 1, __ATOMIC_RELAXED);
}

void Kotlin_native_internal_ref_releaseExternalRCRef(sora::ReferenceSlot* slot) {
    if (slot) __atomic_fetch_sub(&slot->count, 1, __ATOMIC_RELEASE);
}

sora::Object* Kotlin_Interop_pinnable(sora::Object* object) { return sora::heap.pin(object); }

void sora_unpin(sora::Object* pinned) {
    auto& reference = *pinned->field(pinned->typeInfo()->referenceOffsets()[0]);
    if (!reference) return;
    if (pinned->state & sora::Object::kUnlogged) sora::heap.remember(pinned);
    sora::heap.unpin(sora::decompress<sora::Object>(reference));
    reference = 0;
}

}
