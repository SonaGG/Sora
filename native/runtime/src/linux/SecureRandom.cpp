#include <errno.h>
#include <sys/syscall.h>
#include <unistd.h>

#include "Platform.h"

namespace sora {

bool fillRandom(uint8_t* bytes, size_t count) {
    while (count) {
        auto filled = syscall(SYS_getrandom, bytes, count, 0);
        if (filled < 0) {
            if (errno == EINTR) continue;
            return false;
        }
        bytes += filled;
        count -= static_cast<size_t>(filled);
    }
    return true;
}

}
