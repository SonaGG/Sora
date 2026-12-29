#include "OutputBuffer.h"
#include "Outside.h"
#include "RootScope.h"

namespace {

void writeOutput(const char* text, size_t length) {
    sora::outside([=] { sora::writeOutput(text, length); });
}

void writeError(const char* text, size_t length) {
    sora::outside([=] { sora::writeError(text, length); });
}

void append(sora::OutputBuffer& output, sora::String* message) {
    sora::Object* root = message;
    sora::RootScope scope(&root, 1);
    output.append([&root] { return static_cast<sora::String*>(root); });
}

}

extern "C" {

void Kotlin_io_Console_print(sora::String* message) {
    sora::OutputBuffer output(writeOutput);
    append(output, message);
}

void Kotlin_io_Console_println(sora::String* message) {
    sora::OutputBuffer output(writeOutput);
    append(output, message);
    output.append(uint32_t{'\n'});
}

void Kotlin_io_Console_println0() {
    sora::OutputBuffer output(writeOutput);
    output.append(uint32_t{'\n'});
}

void Kotlin_io_Console_printlnToStdErr(sora::String* message) {
    sora::OutputBuffer output(writeError);
    append(output, message);
    output.append(uint32_t{'\n'});
}

}
