#include "ChunkSpace.h"

#include "Platform.h"

namespace sora {

void ChunkSpace::initialize(uint8_t* base, size_t size) {
    base_ = base;
    unitCount_ = size / Chunk::kUnit;
    if (unitCount_ > kMaxUnits) fail("the heap reservation is too large");
}

uint8_t* ChunkSpace::allocate(size_t size) {
    if (!last_ || size > static_cast<size_t>(last_->end() - last_->top)) addChunk();
    auto* result = last_->top;
    last_->top += size;
    return result;
}

Object* ChunkSpace::allocateLarge(size_t size) {
    auto* chunk = acquire((size + Chunk::kHeaderSize + Chunk::kUnit - 1) / Chunk::kUnit, kLarge);
    chunk->next = large_;
    chunk->top += size;
    large_ = chunk;
    return reinterpret_cast<Object*>(chunk->begin());
}

void ChunkSpace::addChunk() { append(acquire(1, kUsed)); }

Chunk* ChunkSpace::acquire(size_t units, State state) {
    size_t start = findUnits(units);
    auto* chunk = reinterpret_cast<Chunk*>(base_ + start * Chunk::kUnit);
    if (!commit(chunk, units * Chunk::kUnit)) fail("out of memory");
    for (size_t index = start; index < start + units; ++index) states_[index] = state;
    usedUnits_ += units;
    searchStart_ = start + units;
    chunk->next = nullptr;
    chunk->size = units * Chunk::kUnit;
    chunk->top = chunk->scan = chunk->begin();
    return chunk;
}

size_t ChunkSpace::findUnits(size_t units) {
    for (size_t attempt = 0; attempt < 2; ++attempt) {
        size_t run = 0;
        for (size_t index = attempt ? 0 : searchStart_; index < unitCount_; ++index) {
            run = states_[index] == kFree ? run + 1 : 0;
            if (run == units) return index + 1 - units;
        }
    }
    fail("out of memory");
}

void ChunkSpace::release(Chunk* chunk) {
    size_t start = unitOf(chunk);
    size_t units = chunk->size / Chunk::kUnit;
    for (size_t index = start; index < start + units; ++index) states_[index] = kFree;
    usedUnits_ -= units;
    decommit(chunk, units * Chunk::kUnit);
}

void ChunkSpace::retain(const void* address) {
    if (stateOf(address) == kUsed) states_[unitOf(address)] = kRetained;
}

void ChunkSpace::append(Chunk* chunk) {
    chunk->next = nullptr;
    if (last_) last_->next = chunk;
    else first_ = chunk;
    last_ = chunk;
    if (!scanning_) scanning_ = chunk;
}

void ChunkSpace::beginFullCollection() {
    auto* chunk = first_;
    first_ = last_ = scanning_ = condemned_ = nullptr;
    while (chunk) {
        auto* next = chunk->next;
        auto& state = states_[unitOf(chunk)];
        if (state == kRetained) {
            state = kUsed;
            chunk->scan = chunk->begin();
            append(chunk);
        } else {
            state = kCondemned;
            chunk->next = condemned_;
            condemned_ = chunk;
        }
        chunk = next;
    }
}

void ChunkSpace::finishFullCollection() {
    for (auto* chunk = condemned_; chunk;) {
        auto* next = chunk->next;
        release(chunk);
        chunk = next;
    }
    condemned_ = nullptr;
    auto** link = &large_;
    while (auto* chunk = *link) {
        auto* object = reinterpret_cast<Object*>(chunk->begin());
        if (object->state & Object::kMarked) {
            object->state &= ~Object::kMarked;
            link = &chunk->next;
        } else {
            *link = chunk->next;
            release(chunk);
        }
    }
}

Object* ChunkSpace::takeUnscanned() {
    while (scanning_) {
        if (scanning_->scan < scanning_->top) {
            auto* object = reinterpret_cast<Object*>(scanning_->scan);
            scanning_->scan += object->size();
            return object;
        }
        if (!scanning_->next) return nullptr;
        scanning_ = scanning_->next;
    }
    return nullptr;
}

}
