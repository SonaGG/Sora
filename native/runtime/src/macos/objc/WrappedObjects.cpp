#include "ForeignReferences.h"
#include "ForeignStrings.h"
#include "Inside.h"
#include "KotlinObjects.h"
#include "WrapperClass.h"

namespace sora {

namespace {

BOOL isEqual(id self, SEL, id other) {
    if (self == other) return true;
    if (!other) return false;
    Inside inside;
    auto* right = toManaged(other, false);
    bool result = false;
    if (right) complete(sora_equals(wrappedTarget(self), right, &result));
    return result;
}

uint64_t hash(id self, SEL) {
    Inside inside;
    int32_t result = 0;
    complete(sora_hash_code(wrappedTarget(self), &result));
    return static_cast<uint32_t>(result);
}

id description(id self, SEL) {
    Inside inside;
    Object* result = nullptr;
    complete(sora_to_string(wrappedTarget(self), &result));
    return objc_autorelease(toForeignString(static_cast<String*>(result)));
}

const ForeignMethod kMethods[] = {
    {"isEqual:", SORA_BOOL_ENCODING "@:@", reinterpret_cast<IMP>(isEqual), false},
    {"hash", "Q@:", reinterpret_cast<IMP>(hash), false},
    {"description", "@@:", reinterpret_cast<IMP>(description), false},
};

}

constinit WrapperClass wrappedObjects{"SoraObject", &Foundation::object, kMethods, "NSCopying"};

}

extern "C" {

void* Kotlin_Interop_createKotlinObjectHolder(sora::Object* object) {
    return object ? objc_autorelease(sora::wrappedObjects.wrap(object)) : nullptr;
}

sora::Object* Kotlin_Interop_unwrapKotlinObjectHolder(void* holder) { return sora::wrappedTarget(static_cast<id>(holder)); }

}
