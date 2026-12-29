#include "ForeignReferences.h"
#include "Message.h"
#include "Outside.h"
#include "Receiver.h"
#include "Selectors.h"

namespace sora {

namespace {

enum class Kinship { kNone, kKind, kUnknown };

Kinship kinshipOf(id object, Class wanted) {
    Class last = nullptr;
    for (auto cls = object_getClass(object); cls; last = cls, cls = class_getSuperclass(cls)) {
        if (cls == wanted) return Kinship::kKind;
    }
    return last == foundation.object ? Kinship::kNone : Kinship::kUnknown;
}

template <typename Argument>
bool ask(Object* object, SEL question, Argument argument) {
    Receiver receiver(object);
    auto isConverted = !object->typeInfo()->isForeign();
    auto foreign = isConverted ? toForeign(object) : receiver.get();
    BOOL answer = false;
    outside([&] {
        answer = send<BOOL>(foreign, question, argument);
        if (isConverted) objc_release(foreign);
    });
    return answer;
}

}

}

extern "C" {

bool sora_objc_is_kind(sora::Object* object, void* cls) {
    if (!object) return false;
    auto wanted = static_cast<Class>(cls);
    if (object->typeInfo()->isForeign()) {
        auto foreign = sora::idOf(object);
        if (!foreign) return false;
        auto kinship = sora::kinshipOf(foreign, wanted);
        if (kinship != sora::Kinship::kUnknown) return kinship == sora::Kinship::kKind;
    }
    return sora::ask(object, sora::selectors.isKindOfClass, wanted);
}

bool sora_objc_conforms(sora::Object* object, void* protocol) {
    return object && sora::ask(object, sora::selectors.conformsToProtocol, static_cast<objc_protocol*>(protocol));
}

}
