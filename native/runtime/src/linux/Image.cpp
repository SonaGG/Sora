#include "Platform.h"
#include "ProgramArguments.h"

extern "C" {

using Constructor = void (*)(int count, char** arguments, char** environment);

extern const Constructor __init_array_start[];
extern const Constructor __init_array_end[];
extern __attribute__((weak)) const uint8_t __start_gcmaps[];
extern __attribute__((weak)) const uint8_t __stop_gcmaps[];
extern __attribute__((weak)) const uint8_t __start_traces[];
extern __attribute__((weak)) const uint8_t __stop_traces[];

[[noreturn]] void sora_start();

int sora_enter(int count, char** arguments) {
    sora::programArguments = {count, arguments};
    sora_start();
}

}

namespace sora {

ByteRange stackMapSection() { return {__start_gcmaps, __stop_gcmaps}; }

ByteRange traceSection() { return {__start_traces, __stop_traces}; }

void prepareLibrary() {}

void constructForeignObjects() {
    if (!programArguments.values) return;
    auto* environment = programArguments.values + programArguments.count + 1;
    for (auto* constructor = __init_array_start; constructor < __init_array_end; ++constructor) {
        (*constructor)(programArguments.count, programArguments.values, environment);
    }
}

}
