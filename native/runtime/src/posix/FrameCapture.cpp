#include "FrameWalk.h"
#include "Platform.h"

namespace sora {

size_t captureFrames(uintptr_t* addresses, size_t capacity) {
    size_t count = 0;
    auto program = UnwindSection::ofProgram();
    Frame::capture([&](Frame& frame) {
        if (!capacity) return;
        walkFrames(sora_thread, frame, [&](const Frame& current) {
            if (program.contains(current.instructionPointer())) addresses[count++] = current.instructionPointer();
            return count < capacity;
        });
    });
    return count;
}

}
