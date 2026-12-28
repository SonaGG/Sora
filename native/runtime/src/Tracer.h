#pragma once

#include "ChunkSpace.h"
#include "TraceRange.h"

namespace sora {

class TraceQueue;

class alignas(64) Tracer {
public:
    static void visitRoot(void* tracer, uintptr_t* slot);

    Object* forward(Object* object);
    void scan(Object* object);
    void run(uint32_t round);
    void close();
    void abandonChunk() { chunk_ = nullptr; }

private:
    static constexpr size_t kPrefetchDistance = 256;

    Object* evacuate(Object* object);
    void mark(Object* object);
    void drain();
    void scan(const TraceRange& range);
    void share();
    void replaceChunk();
    TraceRange takeOpen();

    uint8_t* top_;
    uint8_t* limit_;
    uint8_t* open_;
    Chunk* chunk_;
    bool sawPinned_;
};

}
