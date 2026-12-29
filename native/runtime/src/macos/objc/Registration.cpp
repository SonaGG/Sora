#include "Registration.h"

#include "ClassBuilder.h"
#include "ForeignClassTable.h"
#include "KotlinInstance.h"
#include "ObjectiveClass.h"
#include "Outside.h"
#include "Utf8.h"

namespace sora {

Mutex registration;

namespace {

char* nameOf(const TypeInfo* type) {
    if (!type->name) return nullptr;
    auto* name = inImage<String>(type->name);
    auto* text = static_cast<char*>(allocateNative(encodedUtf8Size(name) + 1));
    if (text) writeUtf8(name, reinterpret_cast<uint8_t*>(text));
    return text;
}

ClassBuilder builderFor(const ObjectiveClass& definition, Class superclass) {
    if (definition.name) return {superclass, inImage<const char>(definition.name)};
    auto* name = nameOf(inImage<TypeInfo>(definition.type));
    ClassBuilder builder(superclass, name ? name : "SoraClass");
    freeNative(name);
    return builder;
}

void registerClass(ObjectiveClass& definition, Class superclass, objc_protocol* const* protocols) {
    MutexGuard guard(registration);
    if (definition.cls) return;
    auto builder = builderFor(definition, superclass);
    auto* parent = foreignClasses.of(superclass);
    if (!parent || !parent->isManaged()) {
        builder.addSlot();
        addInstanceMethods(builder);
    }
    for (uint32_t index = 0; index < definition.methodCount; ++index) builder.add(definition.methods[index].resolve());
    for (uint32_t index = 0; index < definition.protocolCount; ++index) builder.add(protocols[index]);
    __atomic_store_n(&definition.cls, builder.build(ForeignKind::kInstance, inImage<TypeInfo>(definition.type)), __ATOMIC_RELEASE);
}

}

}

extern "C" void* sora_objc_class(sora::ObjectiveClass* definition, void* superclass, void* const* protocols) {
    if (auto cls = __atomic_load_n(&definition->cls, __ATOMIC_ACQUIRE)) return cls;
    sora::outside([=] { sora::registerClass(*definition, static_cast<Class>(superclass), reinterpret_cast<objc_protocol* const*>(protocols)); });
    return definition->cls;
}
