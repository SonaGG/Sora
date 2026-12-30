#include "Startup.h"

#include "Heap.h"
#include "Mutex.h"
#include "Platform.h"
#include "StaticObjects.h"
#include "VectorLevel.h"
#include "World.h"

extern "C" void sora_main();

namespace sora {

namespace {

Mutex starting;
bool isReady;

void start() {
#ifdef __x86_64__
    sora_vector_level = static_cast<uint32_t>(ProcessorFeatures::read().level());
#endif
    compressStaticReferences();
    heap.initialize();
    world.attach();
    constructForeignObjects();
    sora_main();
}

}

void startProgram() {
    isReady = true;
    start();
}

void startLibrary() {
    if (__atomic_load_n(&isReady, __ATOMIC_ACQUIRE)) return;
    MutexGuard guard(starting);
    if (isReady) return;
    prepareLibrary();
    start();
    sora_thread.anchorStack = 0;
    World::leave();
    __atomic_store_n(&isReady, true, __ATOMIC_RELEASE);
}

}
