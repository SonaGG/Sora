#include <mach-o/loader.h>

#include "ImagePlacement.h"
#include "Platform.h"
#include "ProgramArguments.h"
#include "ProgramUnwinding.h"
#include "StackBottom.h"

extern "C" {

extern const mach_header_64 __dso_handle;
extern const uint8_t stackMapsBegin[] __asm__("section$start$__DATA_CONST$__gcmaps");
extern const uint8_t stackMapsEnd[] __asm__("section$end$__DATA_CONST$__gcmaps");
extern const uint8_t tracesBegin[] __asm__("section$start$__DATA_CONST$__traces");
extern const uint8_t tracesEnd[] __asm__("section$end$__DATA_CONST$__traces");
extern const int32_t addressesBegin[] __asm__("section$start$__DATA$__addresses");
extern const int32_t addressesEnd[] __asm__("section$end$__DATA$__addresses");
extern const uint8_t imageLast[] __asm__("segment$end$__DATA");

[[noreturn]] void sora_start();

}

namespace {

uint32_t wordOf(const void* address) { return static_cast<uint32_t>(reinterpret_cast<uintptr_t>(address)); }

#ifdef __aarch64__

void relocate(uintptr_t address) { *reinterpret_cast<uint32_t*>(address) += wordOf(&__dso_handle); }

#else

constexpr uintptr_t kIndirectMark = 1;

void relocate(uintptr_t address) {
    auto* word = reinterpret_cast<int32_t*>(address & ~kIndirectMark);
    auto* target = reinterpret_cast<const uint8_t*>(word) + *word;
    *word = static_cast<int32_t>(wordOf(address & kIndirectMark ? *reinterpret_cast<const void* const*>(target) : target));
}

#endif

void relocateAddresses() {
    for (auto* entry = addressesBegin; entry < addressesEnd; ++entry) relocate(reinterpret_cast<uintptr_t>(entry) + static_cast<uintptr_t>(intptr_t{*entry}));
}

}

namespace {

[[noreturn]] void begin() {
    relocateAddresses();
    sora::prepareUnwinding();
    sora_run_first([](void*) { sora_start(); }, nullptr);
    __builtin_unreachable();
}

}

int main(int count, char** arguments) {
    sora::programArguments = {count, arguments};
    auto address = reinterpret_cast<uintptr_t>(&begin) + sora::placeImage();
    reinterpret_cast<void (*)()>(address)();
}

namespace sora {

ByteRange stackMapSection() { return {stackMapsBegin, stackMapsEnd}; }

ByteRange traceSection() { return {tracesBegin, tracesEnd}; }

uintptr_t imageEnd() { return reinterpret_cast<uintptr_t>(imageLast); }

void constructForeignObjects() {}

void prepareLibrary() {
    relocateAddresses();
    prepareUnwinding();
}

}
