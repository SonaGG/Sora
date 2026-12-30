#pragma once

#include "ChunkSpace.h"
#include "TraceRange.h"

namespace sora {

class TraceQueue;

class alignas(64) Tracer {
public:
    static void visitRoot(void* tracer, uintptr_t* slot);

    Object* forward(Object* object);
    [[gnu::noinline]] void scan(Object* object);
    void scan(Object* array, CompressedReference* begin, CompressedReference* end);
    void run(uint32_t round);
    void abandonChunk();
    size_t visitedRoots() const { return visitedRoots_; }
    size_t scanned() const { return scanned_; }
    size_t copiedBigBytes() const { return copiedBigBytes_; }
    size_t copiedBytes() const { return copiedBytes_; }

private:
    static constexpr size_t kBigSize = size_t{8} << 10;

    [[gnu::noinline]] Object* evacuate(Object* object);
    [[gnu::noinline]] void markInPlace(Object* object);
    [[gnu::noinline]] void mark(Object* object);
    void drain();
    void scan(const TraceRange& range);
    [[gnu::always_inline]] void share();
    [[gnu::noinline]] void refill(size_t size);
    bool enterHole(size_t size);
    void use(uint8_t* begin, uint8_t* end);
    [[gnu::noinline]] Object* evacuateBig(Object* object, ObjectHeader header, size_t size);
    bool replace(Object* object, ObjectHeader& header, Object* copy);
    TraceRange takeOpen();

    uint8_t* top_;
    uint8_t* limit_;
    uint8_t* open_;
    Chunk* holed_;
    size_t line_;
    size_t visitedRoots_;
    size_t scanned_;
    size_t copiedBigBytes_;
    size_t copiedBytes_;
    bool sawPinned_;
};

}
