#include "ClassBuilder.h"

#include "Decimal.h"
#include "ForeignClassTable.h"
#include "Platform.h"

namespace sora {

namespace {

constexpr const char* kSlotName = "soraReference";
constexpr uint8_t kSlotAlignment = 3;
constexpr int64_t kMaximumSuffix = 100'000;

[[clang::no_builtin("strlen")]] size_t lengthOf(const char* text) {
    size_t length = 0;
    while (text[length]) ++length;
    return length;
}

Class allocateRenamed(Class superclass, const char* name) {
    auto length = lengthOf(name);
    auto* buffer = static_cast<char*>(allocateNative(length + kMaximumDecimalLength + 1));
    if (!buffer) fail("out of memory");
    __builtin_memcpy(buffer, name, length);
    Class cls = nullptr;
    for (int64_t suffix = 1; !cls && suffix < kMaximumSuffix; ++suffix) {
        uint8_t digits[kMaximumDecimalLength];
        auto* end = digits + sizeof(digits);
        auto* begin = writeDecimal(suffix, end);
        auto count = static_cast<size_t>(end - begin);
        __builtin_memcpy(buffer + length, begin, count);
        buffer[length + count] = 0;
        cls = objc_allocateClassPair(superclass, buffer, 0);
    }
    freeNative(buffer);
    return cls;
}

}

ClassBuilder::ClassBuilder(Class superclass, const char* name) : superclass_(superclass) {
    if (!superclass) fail("an Objective-C superclass is missing");
    cls_ = objc_allocateClassPair(superclass, name, 0);
    if (!cls_) cls_ = allocateRenamed(superclass, name);
    if (!cls_) fail("cannot create an Objective-C class");
}

void ClassBuilder::add(const ForeignMethod& method) {
    auto cls = method.isClassMethod ? object_getClass(reinterpret_cast<id>(cls_)) : cls_;
    class_addMethod(cls, sel_registerName(method.selector), method.implementation, method.encoding);
}

void ClassBuilder::add(const ForeignMethod* methods, size_t count) {
    for (size_t index = 0; index < count; ++index) add(methods[index]);
}

void ClassBuilder::add(objc_protocol* protocol) {
    if (protocol) class_addProtocol(cls_, protocol);
}

void ClassBuilder::addSlot() { class_addIvar(cls_, kSlotName, sizeof(ReferenceSlot*), kSlotAlignment, "^v"); }

Class ClassBuilder::build(ForeignKind kind, TypeInfo* type) {
    auto* parent = foreignClasses.of(superclass_);
    auto superclass = parent && parent->isManaged() ? parent->superclass : superclass_;
    foreignClasses.add({cls_, kind, ivar_getOffset(class_getInstanceVariable(cls_, kSlotName)), superclass, type});
    objc_registerClassPair(cls_);
    return cls_;
}

}
