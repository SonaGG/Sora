#include "OutputBuffer.h"
#include "Platform.h"
#include "String.h"

extern "C" {

[[noreturn]] void sora_fail(sora::String* name, sora::String* message) {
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
    sora::exitProcess(sora::kFailureCode);
}

}
