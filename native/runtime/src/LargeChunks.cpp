#include "ChunkSpace.h"
#include "Object.h"

namespace sora {

Object* ChunkSpace::allocateLarge(size_t size) {
    MutexGuard guard(mutex_);
    size_t units = unitsOfLarge(size);
    auto* chunk = reuseLarge(units);
    if (chunk) __builtin_memset(chunk->begin(), 0, size);
    else chunk = acquire(units, kYoungLarge);
    chunk->next = youngLarge_;
    chunk->dirtyLines = 0;
    youngLarge_ = chunk;
    youngLargeBytes_ += chunk->size;
    return reinterpret_cast<Object*>(chunk->begin());
}

Chunk* ChunkSpace::reuseLarge(size_t units) {
    for (auto** link = &spareLarge_; auto* chunk = *link; link = &chunk->next) {
        if (chunk->size != units * Chunk::kUnit) continue;
        *link = chunk->next;
        setState(chunk, kYoungLarge);
        usedUnits_ += units;
        return chunk;
    }
    return nullptr;
}

size_t ChunkSpace::settleLarge() {
    size_t kept = 0;
    releaseSpareLarge();
    for (auto* chunk = youngLarge_; chunk;) {
        auto* next = chunk->next;
        auto* object = reinterpret_cast<Object*>(chunk->begin());
        if (object->state & Object::kMarked) {
            object->state &= ~Object::kMarked;
            if (isMarking_) marks_.mark(object);
            kept += object->size();
            keepLarge(chunk);
        } else {
            setState(chunk, kPooled);
            usedUnits_ -= chunk->size / Chunk::kUnit;
            chunk->next = spareLarge_;
            spareLarge_ = chunk;
        }
        chunk = next;
    }
    youngLarge_ = nullptr;
    youngLargeBytes_ = 0;
    return kept;
}

void ChunkSpace::keepAllLarge() {
    releaseSpareLarge();
    for (auto* chunk = youngLarge_; chunk;) {
        auto* next = chunk->next;
        keepLarge(chunk);
        chunk = next;
    }
    youngLarge_ = nullptr;
    youngLargeBytes_ = 0;
}

void ChunkSpace::keepLarge(Chunk* chunk) {
    setState(chunk, kLarge);
    chunk->next = large_;
    large_ = chunk;
}

void ChunkSpace::releaseSpareLarge() {
    for (auto* chunk = spareLarge_; chunk;) {
        auto* next = chunk->next;
        usedUnits_ += chunk->size / Chunk::kUnit;
        release(chunk);
        chunk = next;
    }
    spareLarge_ = nullptr;
}

void ChunkSpace::sweepLarge() {
    for (auto** link = &large_; auto* chunk = *link;) {
        if (marks_.isMarked(chunk->begin())) {
            link = &chunk->next;
        } else {
            *link = chunk->next;
            release(chunk);
        }
    }
}

void ChunkSpace::setState(Chunk* chunk, State state) {
    size_t start = unitOf(chunk);
    for (size_t index = start; index < start + chunk->size / Chunk::kUnit; ++index) states_[index] = state;
}

}
