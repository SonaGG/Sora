#include "OutputBuffer.h"
#include "Platform.h"
#include "RootScope.h"
#include "String.h"

extern "C" {

sora::String* Kotlin_String_plusImpl(sora::String* left, sora::String* right);

}

namespace sora {

namespace {

String* nameOf(Object* object) { return reinterpret_cast<String*>(static_cast<uintptr_t>(object->typeInfo()->name)); }

template <size_t N>
String* literal(const char (&text)[N]) {
    return String::fromBytes(reinterpret_cast<const uint8_t*>(text), N - 1);
}

String* join(String* prefix, String* suffix, String* (*separator)()) {
    Object* roots[] = {suffix, prefix};
    RootScope scope(roots, 2);
    auto* middle = separator();
    roots[1] = Kotlin_String_plusImpl(static_cast<String*>(roots[1]), middle);
    return Kotlin_String_plusImpl(static_cast<String*>(roots[1]), static_cast<String*>(roots[0]));
}

}

}

extern "C" {

sora::String* sora_describe(sora::Object* object, sora::String* message) {
    auto* name = sora::nameOf(object);
    if (!name->byteCount) name = nullptr;
    if (!name) {
        sora::Object* roots[] = {message};
        sora::RootScope scope(roots, 1);
        name = sora::literal("Throwable");
        message = static_cast<sora::String*>(roots[0]);
    }
    return message ? sora::join(name, message, [] { return sora::literal(": "); }) : name;
}

sora::String* sora_cast_message(sora::Object* object, sora::String* target) {
    sora::Object* roots[] = {object, target, nullptr};
    sora::RootScope scope(roots, 3);
    roots[2] = sora::literal("class ");
    roots[2] = Kotlin_String_plusImpl(static_cast<sora::String*>(roots[2]), sora::nameOf(roots[0]));
    return sora::join(static_cast<sora::String*>(roots[2]), static_cast<sora::String*>(roots[1]), [] {
        return sora::literal(" cannot be cast to class ");
    });
}

[[noreturn]] void sora_report_uncaught(sora::String* description) {
    {
        sora::OutputBuffer output(sora::writeError);
        output.append("Uncaught Kotlin exception: ");
        output.append(description);
        output.append(uint32_t{'\n'});
    }
    sora::exitProcess(134);
}

}
