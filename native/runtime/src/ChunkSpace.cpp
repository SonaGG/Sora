#include "ChunkSpace.h"

#include "Platform.h"

namespace sora {

void ChunkSpace::initialize(uint8_t* base, size_t size) {
    base_ = base;
    unitCount_ = size / Chunk::kUnit;
    if (unitCount_ > kMaxUnits) fail("the heap reservation is too large");
    marks_.initialize(base, size);
}

uint8_t* ChunkSpace::allocate(size_t size) {
    MutexGuard guard(mutex_);
    if (!current_ || size > static_cast<size_t>(current_->end() - current_->top)) {
        current_ = takePooled();
        add(current_);
    }
    auto* result = current_->top;
    current_->top += size;
    __builtin_memset(result, 0, size);
    return result;
}

Object* ChunkSpace::allocateLarge(size_t size) {
    MutexGuard guard(mutex_);
    auto* chunk = acquire((size + Chunk::kHeaderSize + Chunk::kUnit - 1) / Chunk::kUnit, kLarge);
    chunk->next = large_;
    large_ = chunk;
    if (isMarking_) marks_.mark(chunk->begin());
    return reinterpret_cast<Object*>(chunk->begin());
}

Chunk* ChunkSpace::addChunk() {
    MutexGuard guard(mutex_);
    auto* chunk = takePooled();
    add(chunk);
    return chunk;
}

Chunk* ChunkSpace::takePooled() {
    auto* chunk = pool_;
    if (!chunk) return acquire(1, stateOfNew());
    pool_ = chunk->next;
    --pooledUnits_;
    ++usedUnits_;
    states_[unitOf(chunk)] = stateOfNew();
    chunk->top = chunk->begin();
    return chunk;
}

void ChunkSpace::recycle(Chunk* chunk) {
    states_[unitOf(chunk)] = kPooled;
    --usedUnits_;
    ++pooledUnits_;
    chunk->next = pool_;
    pool_ = chunk;
}

void ChunkSpace::trimPool() {
    size_t limit = usedUnits_ > kMinimumPool ? usedUnits_ * 2 : kMinimumPool;
    if (pooledUnits_ <= limit) return;
    auto* chunk = pool_;
    pool_ = chunk->next;
    --pooledUnits_;
    ++usedUnits_;
    release(chunk);
}

Chunk* ChunkSpace::acquire(size_t units, State state) {
    size_t start = findUnits(units);
    auto* chunk = reinterpret_cast<Chunk*>(base_ + start * Chunk::kUnit);
    if (!commit(chunk, units * Chunk::kUnit)) fail("out of memory");
    marks_.cover(chunk, Chunk::kUnit);
    marks_.clear(chunk, Chunk::kUnit);
    for (size_t index = start; index < start + units; ++index) states_[index] = state;
    usedUnits_ += units;
    searchStart_ = start + units;
    chunk->next = nullptr;
    chunk->size = units * Chunk::kUnit;
    chunk->top = chunk->begin();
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

void ChunkSpace::add(Chunk* chunk) {
    chunk->next = first_;
    first_ = chunk;
}

Chunk* ChunkSpace::takeWithHoles() {
    MutexGuard guard(mutex_);
    auto* chunk = withHoles_;
    if (!chunk) return nullptr;
    withHoles_ = chunk->nextWithHoles;
    freeBytes_ -= chunk->freeBytes;
    return chunk;
}

void ChunkSpace::clearMarks() {
    withHoles_ = current_ = nullptr;
    freeBytes_ = 0;
    for (auto* chunk = first_; chunk; chunk = chunk->next) marks_.clear(chunk, Chunk::kUnit);
    for (auto* chunk = large_; chunk; chunk = chunk->next) marks_.clear(chunk, Chunk::kUnit);
}

void ChunkSpace::beginMarking() {
    clearMarks();
    isMarking_ = true;
}

void ChunkSpace::cancelMarking() {
    isMarking_ = false;
    for (auto* chunk = first_; chunk; chunk = chunk->next) states_[unitOf(chunk)] = kUsed;
}

void ChunkSpace::finishMarking() {
    isMarking_ = false;
    sweep();
    sweepLarge();
}

void ChunkSpace::beginFullCollection() {
    clearMarks();
    condemn();
}

void ChunkSpace::condemn() {
    auto* chunk = first_;
    first_ = condemned_ = nullptr;
    while (chunk) {
        auto* next = chunk->next;
        auto& state = states_[unitOf(chunk)];
        if (state == kRetained) {
            add(chunk);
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
        recycle(chunk);
        chunk = next;
    }
    condemned_ = nullptr;
    for (auto* chunk = first_; chunk; chunk = chunk->next) {
        auto& state = states_[unitOf(chunk)];
        state = state == kRetained ? kUsed : kFresh;
    }
    sweep();
    sweepLarge();
}

void ChunkSpace::sweep() {
    for (auto** link = &first_; auto* chunk = *link;) {
        auto& state = states_[unitOf(chunk)];
        size_t usedLines = 0;
        auto* lines = marks_.linesOf(chunk);
        for (size_t line = 0; line < Chunk::kUnit / MarkMap::kLineSize; ++line) usedLines += lines[line];
        if (state == kUsed && !usedLines) {
            *link = chunk->next;
            recycle(chunk);
            continue;
        }
        lines[0] = 1;
        chunk->freeBytes = Chunk::kUnit - usedLines * MarkMap::kLineSize;
        if (state == kUsed && chunk->freeBytes >= kMinimumHoles) {
            chunk->nextWithHoles = withHoles_;
            withHoles_ = chunk;
            freeBytes_ += chunk->freeBytes;
        }
        state = kUsed;
        link = &chunk->next;
    }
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

}
