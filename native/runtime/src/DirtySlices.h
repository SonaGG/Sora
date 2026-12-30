#pragma once

#include "ChunkSpace.h"
#include "ReservedList.h"

namespace sora {

class DirtySlices {
public:
    void initialize(ChunkSpace& space) {
        space_ = &space;
        arrays_.initialize();
    }

    bool contains(const CompressedReference* slot) const { return __atomic_load_n(space_->marks().linesOf(slot), __ATOMIC_RELAXED); }

    template <typename Log>
    bool add(Object* array, const CompressedReference* begin, const CompressedReference* end, Log log) {
        size_t added = 0;
        auto* slice = sliceOf(begin);
        for (auto* line = lineOf(begin); line <= lineOf(end - 1); ++line, slice += kSliceLength) {
            if (__atomic_load_n(line, __ATOMIC_RELAXED)) continue;
            log(clampBegin(array, slice), clampEnd(array, slice));
            added += !__atomic_exchange_n(line, 1, __ATOMIC_RELAXED);
        }
        return !added || record(array, added);
    }

    template <typename Visit>
    void take(Visit visit) {
        while (auto* array = arrays_.pop()) {
            auto* chunk = chunkOf(array);
            if (array->state & Object::kUnlogged) visitDirty(array, chunk, visit);
            __builtin_memset(space_->marks().linesOf(chunk), 0, chunk->size / MarkMap::kLineSize);
            chunk->dirtyLines = 0;
        }
    }

private:
    static constexpr size_t kSliceLength = MarkMap::kLineSize / sizeof(CompressedReference);
    static constexpr size_t kDenseDivisor = 4;

    static Chunk* chunkOf(Object* array) { return reinterpret_cast<Chunk*>(reinterpret_cast<uint8_t*>(array) - Chunk::kHeaderSize); }

    static CompressedReference* sliceOf(const CompressedReference* slot) {
        return reinterpret_cast<CompressedReference*>(reinterpret_cast<uintptr_t>(slot) & ~(MarkMap::kLineSize - 1));
    }

    static CompressedReference* clampBegin(Object* array, CompressedReference* slice) {
        auto* begin = array->elementReferences();
        return slice < begin ? begin : slice;
    }

    static CompressedReference* clampEnd(Object* array, CompressedReference* slice) {
        auto* end = array->elementReferences() + array->elementCount();
        return slice + kSliceLength > end ? end : slice + kSliceLength;
    }

    uint8_t* lineOf(const CompressedReference* slot) { return space_->marks().linesOf(slot); }

    bool record(Object* array, size_t added) {
        auto* chunk = chunkOf(array);
        auto before = __atomic_fetch_add(&chunk->dirtyLines, added, __ATOMIC_RELAXED);
        if (!before) {
            MutexGuard guard(mutex_);
            arrays_.push(array);
        }
        return before + added < chunk->size / MarkMap::kLineSize / kDenseDivisor;
    }

    template <typename Visit>
    void visitDirty(Object* array, Chunk* chunk, Visit visit) {
        auto* lines = space_->marks().linesOf(chunk);
        auto* slices = reinterpret_cast<CompressedReference*>(chunk);
        for (size_t line = 0; line < chunk->size / MarkMap::kLineSize; ++line) {
            if (!lines[line]) continue;
            auto* slice = slices + line * kSliceLength;
            visit(array, clampBegin(array, slice), clampEnd(array, slice));
        }
    }

    ChunkSpace* space_;
    Mutex mutex_;
    ObjectList arrays_;
};

}
