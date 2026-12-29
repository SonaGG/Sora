#include "WrapperClass.h"

#include "ClassBuilder.h"
#include "ForeignClassTable.h"
#include "ManagedReferences.h"
#include "Message.h"
#include "Outside.h"
#include "Registration.h"
#include "RootScope.h"

namespace sora {

namespace {

void dealloc(id self, SEL command) {
    auto& cls = *foreignClasses.of(self);
    if (auto* slot = cls.slotOf(self)) heap.references().dispose(slot);
    sendSuper<void>(self, cls.superclass, command);
}

id copyWithZone(id self, SEL, void*) { return objc_retain(self); }

const ForeignMethod kDealloc{"dealloc", "v@:", reinterpret_cast<IMP>(dealloc), false};
const ForeignMethod kCopy{"copyWithZone:", "@@:^v", reinterpret_cast<IMP>(copyWithZone), false};

}

const ForeignClass* WrapperClass::prepare() {
    MutexGuard guard(registration);
    if (entry_) return entry_;
    ClassBuilder builder(foundation.*superclass_, name_);
    builder.addSlot();
    builder.add(kDealloc);
    builder.add(methods_, methodCount_);
    if (protocol_) {
        builder.add(kCopy);
        builder.add(objc_getProtocol(protocol_));
    }
    auto* entry = foreignClasses.of(builder.build(ForeignKind::kWrapper, nullptr));
    __atomic_store_n(&entry_, entry, __ATOMIC_RELEASE);
    return entry;
}

id WrapperClass::wrap(Object* object) {
    RootScope scope(&object, 1);
    auto* entry = __atomic_load_n(&entry_, __ATOMIC_ACQUIRE);
    if (!entry) outside([&] { entry = prepare(); });
    auto* wrapper = class_createInstance(entry->cls, 0);
    if (!wrapper) fail("out of memory");
    entry->slotOf(wrapper) = heap.references().create(object, 1);
    return wrapper;
}

Object* wrappedTarget(id wrapper) { return targetOf(foreignClasses.of(wrapper)->slotOf(wrapper)); }

}
