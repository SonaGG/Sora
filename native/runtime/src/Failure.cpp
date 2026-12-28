#include "OutputBuffer.h"
#include "Platform.h"
#include "String.h"

extern "C" {

[[noreturn]] void sora_throw(sora::String* name, sora::String* message) {
    {
        sora::OutputBuffer output(sora::writeError);
        output.append("Uncaught Kotlin exception: ");
        output.append(name);
        if (message) {
            output.append(": ");
            output.append(message);
        }
        output.append(uint32_t{'\n'});
    }
    sora::exitProcess(134);
}

[[noreturn]] void sora_cast_failed(sora::Object* object, sora::String* target) {
    {
        sora::OutputBuffer output(sora::writeError);
        if (object) {
            output.append("Uncaught Kotlin exception: kotlin.ClassCastException: class ");
            output.append(reinterpret_cast<sora::String*>(static_cast<uintptr_t>(object->typeInfo()->name)));
            output.append(" cannot be cast to class ");
            output.append(target);
        } else {
            output.append("Uncaught Kotlin exception: kotlin.NullPointerException");
        }
        output.append(uint32_t{'\n'});
    }
    sora::exitProcess(134);
}

}
