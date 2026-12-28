#include "Frame.h"
#include "Platform.h"
#include "RootScope.h"
#include "Thread.h"

extern "C" {

int sora_personality() {
    constexpr int kContinueUnwinding = 8;
    return kContinueUnwinding;
}

[[noreturn]] void sora_unwind(sora::CapturedRegisters* registers, void* exception) {
    sora_thread.exception = static_cast<sora::Object*>(exception);
    sora::Frame frame(*registers);
    do {
        frame.locate();
        if (auto landingPad = frame.landingPad(reinterpret_cast<const void*>(sora_personality))) {
            sora::RootScope::leave(frame.stackPointer());
            frame.resume(landingPad);
        }
    } while (frame.step());
    sora::fail("an exception left the program");
}

}
