#include <windows.h>

#include "CallSiteTable.h"
#include "Platform.h"
#include "RootScope.h"
#include "Thread.h"

namespace sora {

namespace {

constexpr uint8_t kHasHandler = UNW_FLAG_EHANDLER | UNW_FLAG_UHANDLER;

const uint8_t* handlerData(DWORD64 imageBase, const RUNTIME_FUNCTION* function) {
    auto* info = reinterpret_cast<const uint8_t*>(imageBase + function->UnwindData);
    if (!(info[0] >> 3 & kHasHandler)) return nullptr;
    uint32_t codeCount = (info[2] + 1u) & ~1u;
    return info + 4 + codeCount * 2 + 4;
}

void leaveRootScopes(uintptr_t stackPointer) {
    while (sora_thread.roots && reinterpret_cast<uintptr_t>(sora_thread.roots) < stackPointer) sora_thread.roots = sora_thread.roots->previous;
}

}

}

extern "C" {

EXCEPTION_DISPOSITION sora_ignore_exception(EXCEPTION_RECORD*, void*, CONTEXT*, void*) __asm__("__gxx_personality_seh0");
EXCEPTION_DISPOSITION sora_ignore_exception(EXCEPTION_RECORD*, void*, CONTEXT*, void*) { return ExceptionContinueSearch; }

[[noreturn]] void sora_throw(sora::Object* exception) {
    sora_thread.exception = exception;
    CONTEXT context;
    RtlCaptureContext(&context);
    for (;;) {
        DWORD64 imageBase;
        auto* function = RtlLookupFunctionEntry(context.Rip, &imageBase, nullptr);
        if (!function) {
            context.Rip = *reinterpret_cast<DWORD64*>(context.Rsp);
            context.Rsp += 8;
        } else {
            auto* table = sora::handlerData(imageBase, function);
            if (auto landingPad = table ? sora::findLandingPad(table, imageBase + function->BeginAddress, context.Rip) : 0) {
                sora::leaveRootScopes(context.Rsp);
                context.Rip = landingPad;
                RtlRestoreContext(&context, nullptr);
            }
            void* data;
            DWORD64 frame;
            RtlVirtualUnwind(UNW_FLAG_NHANDLER, imageBase, context.Rip, function, &context, &data, &frame, nullptr);
        }
        if (!context.Rip) sora::fail("an exception left the program");
    }
}

}
