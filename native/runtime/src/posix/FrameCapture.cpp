#include "Frame.h"
#include "Platform.h"

namespace sora {

size_t captureFrames(uintptr_t* addresses, size_t capacity) {
    size_t count = 0;
    auto program = UnwindSection::ofProgram();
    Frame::capture([&](Frame& frame) {
        while (count < capacity && frame.unwind()) {
            if (program.contains(frame.instructionPointer())) addresses[count++] = frame.instructionPointer();
        }
    });
    return count;
}

}
