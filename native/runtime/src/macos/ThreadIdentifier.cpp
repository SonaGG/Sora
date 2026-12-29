#include <pthread.h>

#include "Platform.h"

namespace sora {

uint64_t threadIdentifier() {
    uint64_t identifier = 0;
    pthread_threadid_np(nullptr, &identifier);
    return identifier;
}

}
