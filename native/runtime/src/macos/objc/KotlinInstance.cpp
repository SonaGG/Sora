#include "KotlinInstance.h"

#include "ForeignClassTable.h"
#include "ForeignObjects.h"
#include "ForeignWord.h"
#include "Inside.h"
#include "Message.h"
#include "Outside.h"
#include "Selectors.h"

namespace sora {

namespace {

bool retainDormant(ReferenceSlot* slot) {
    Inside inside;
    if (!slot->object) return false;
    if (sora_marking) heap.keep(slot->object);
    __atomic_fetch_add(&slot->count, 1, __ATOMIC_RELAXED);
    return true;
}

bool tryRetainSlot(ReferenceSlot* slot) {
    auto count = __atomic_load_n(&slot->count, __ATOMIC_RELAXED);
    while (count) {
        if (__atomic_compare_exchange_n(&slot->count, &count, count + 1, true, __ATOMIC_RELAXED, __ATOMIC_RELAXED)) return true;
    }
    return retainDormant(slot);
}

bool releaseSlot(ReferenceSlot* slot) {
    auto count = __atomic_load_n(&slot->count, __ATOMIC_RELAXED);
    while (count) {
        if (__atomic_compare_exchange_n(&slot->count, &count, count - 1, true, __ATOMIC_RELEASE, __ATOMIC_RELAXED)) return true;
    }
    return false;
}

id retain(id self, SEL command) {
    auto& cls = *foreignClasses.of(self);
    auto* slot = cls.slotOf(self);
    if (slot && tryRetainSlot(slot)) return self;
    return sendSuper(self, cls.superclass, command);
}

void release(id self, SEL command) {
    auto& cls = *foreignClasses.of(self);
    auto* slot = cls.slotOf(self);
    if (!slot || !releaseSlot(slot)) sendSuper<void>(self, cls.superclass, command);
}

BOOL tryRetain(id self, SEL command) {
    auto& cls = *foreignClasses.of(self);
    auto* slot = cls.slotOf(self);
    return slot ? tryRetainSlot(slot) : sendSuper<BOOL>(self, cls.superclass, command);
}

BOOL allowsWeakReference(id self, SEL command) {
    auto& cls = *foreignClasses.of(self);
    auto* slot = cls.slotOf(self);
    return slot ? __atomic_load_n(&slot->object, __ATOMIC_RELAXED) != nullptr : sendSuper<BOOL>(self, cls.superclass, command);
}

void dealloc(id self, SEL command) {
    auto& cls = *foreignClasses.of(self);
    auto* slot = cls.slotOf(self);
    sendSuper<void>(self, cls.superclass, command);
    if (slot) heap.references().dispose(slot);
}

id allocWithZone(Class self, SEL, void*) {
    Inside inside;
    auto* object = instantiate(self);
    return object ? idOf(object) : nullptr;
}

const ForeignMethod kMethods[] = {
    {"retain", "@@:", reinterpret_cast<IMP>(retain), false},
    {"release", "v@:", reinterpret_cast<IMP>(release), false},
    {"_tryRetain", SORA_BOOL_ENCODING "@:", reinterpret_cast<IMP>(tryRetain), false},
    {"retainWeakReference", SORA_BOOL_ENCODING "@:", reinterpret_cast<IMP>(tryRetain), false},
    {"allowsWeakReference", SORA_BOOL_ENCODING "@:", reinterpret_cast<IMP>(allowsWeakReference), false},
    {"dealloc", "v@:", reinterpret_cast<IMP>(dealloc), false},
    {"allocWithZone:", "@@:^v", reinterpret_cast<IMP>(allocWithZone), true},
};

}

void addInstanceMethods(ClassBuilder& builder) { builder.add(kMethods, sizeof(kMethods) / sizeof(*kMethods)); }

Object* instantiate(Class cls) {
    auto& entry = *foreignClasses.of(cls);
    id created;
    outside([&] {
        auto metaclass = object_getClass(asObject(entry.superclass));
        created = sendSuper(asObject(cls), metaclass, selectors.allocWithZone, static_cast<void*>(nullptr));
    });
    if (!created) return nullptr;
    auto* object = heap.allocate(entry.type, 0);
    foreignWord(object) = created;
    entry.slotOf(created) = heap.references().create(object, 1);
    foreignObjects.add(object, ForeignObjects::kObject);
    return object;
}

}
