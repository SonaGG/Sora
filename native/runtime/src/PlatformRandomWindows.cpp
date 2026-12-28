#include <windows.h>

#include <bcrypt.h>

#include "Platform.h"

__asm__(".section .drectve,\"yni\"\n.ascii \" -defaultlib:bcrypt\"\n.text\n");

namespace sora {

bool fillRandom(uint8_t* bytes, size_t count) {
    return BCryptGenRandom(nullptr, bytes, static_cast<ULONG>(count), BCRYPT_USE_SYSTEM_PREFERRED_RNG) >= 0;
}

}
