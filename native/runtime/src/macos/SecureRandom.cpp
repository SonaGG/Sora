#include <stdlib.h>

#include "Platform.h"

namespace sora {

bool fillRandom(uint8_t* bytes, size_t count) {
    arc4random_buf(bytes, count);
    return true;
}

}
