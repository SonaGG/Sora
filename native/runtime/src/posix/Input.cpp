#include <errno.h>
#include <unistd.h>

#include "Platform.h"

namespace sora {

ptrdiff_t readInput(uint8_t* buffer, size_t capacity) {
    for (;;) {
        auto count = read(STDIN_FILENO, buffer, capacity);
        if (count >= 0) return count;
        if (errno != EINTR) return kReadFailed;
    }
}

}
