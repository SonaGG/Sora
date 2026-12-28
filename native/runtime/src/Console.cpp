#include "OutputBuffer.h"

extern "C" {

void Kotlin_io_Console_print(sora::String* message) {
    sora::OutputBuffer output(sora::writeOutput);
    output.append(message);
}

void Kotlin_io_Console_println(sora::String* message) {
    sora::OutputBuffer output(sora::writeOutput);
    output.append(message);
    output.append(uint32_t{'\n'});
}

void Kotlin_io_Console_println0() {
    sora::OutputBuffer output(sora::writeOutput);
    output.append(uint32_t{'\n'});
}

void Kotlin_io_Console_printlnToStdErr(sora::String* message) {
    sora::OutputBuffer output(sora::writeError);
    output.append(message);
    output.append(uint32_t{'\n'});
}

}
