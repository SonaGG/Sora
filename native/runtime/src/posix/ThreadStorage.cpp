#include <pthread.h>

#include "Platform.h"
#include "World.h"

extern "C" __thread sora::Thread sora_thread = {};

namespace sora {

namespace {

pthread_key_t key;
pthread_once_t once = PTHREAD_ONCE_INIT;

void detach(void*) { world.detach(); }

void createKey() { pthread_key_create(&key, detach); }

}

void detachWhenThreadEnds() {
    pthread_once(&once, createKey);
    pthread_setspecific(key, &sora_thread);
}

}
