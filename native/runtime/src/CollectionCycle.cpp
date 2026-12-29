#include "Heap.h"
#include "RootScope.h"
#include "StackWalker.h"
#include "StaticObjects.h"
#include "World.h"

namespace sora {

bool Heap::shouldCompact() const {
    if (fullRequested_ || (stress_ && youngCollections_ % 8 == 7)) return true;
    size_t used = old_.usedBytes() - old_.youngLargeBytes();
    return used > limit() && (marker_.isActive() || used < kConcurrentMinimum);
}

void Heap::collectStopped() {
    full_ = shouldCompact();
    if (full_) prepareFull();
    if (!stackMaps_.isLoaded()) stackMaps_.load(stackMapSection());
    tracing_.begin();
    pins_.visit([this](Object* object) { if (!isYoung(object)) tracing_.leader().forward(object); });
    visitRoots();
    tracing_.run();
    examine();
    collectNursery();
    ++youngCollections_;
    if (full_) finishFull();
    else advanceMarking();
}

void Heap::examine() {
    references_.updateWeak([this](Object* object) { return survivor(object); });
    for (auto* step : afterMarking_) {
        if (step) step(*this);
    }
}

void Heap::prepareFull() {
    if (marker_.isActive()) {
        marker_.cancel();
        old_.cancelMarking();
        markedWeak_.clear();
    }
    log_.begin(old_.usedBytes());
    pins_.visit([this](Object* object) { old_.retain(object); });
    old_.beginFullCollection();
    tracing_.abandonChunks();
}

void Heap::finishFull() {
    fullRequested_ = false;
    old_.finishFullCollection();
    resetThreshold();
    ++fullCollections_;
    log_.finish(old_.usedBytes(), tracing_.scannedObjects());
    __atomic_fetch_add(&compactions_, 1, __ATOMIC_RELAXED);
}

void Heap::resetThreshold() {
    auto doubled = old_.usedBytes() * 2;
    fullThreshold_ = doubled > kMinimumFullThreshold ? doubled : kMinimumFullThreshold;
}

void Heap::collectNursery() {
    releasePins();
    remembered_.clear();
    old_.settleLarge();
    size_t allocating = 0;
    world.visitThreads([&](Thread& thread) {
        allocating += thread.bufferEnd != nullptr;
        thread.resetBuffers();
    });
    while (auto* object = retained_.pop()) remembered_.add(object);
    if (stress_) nursery_.poison();
    if (allocating) nursery_.resize(allocating);
    nursery_.clear();
    old_.trimPool();
}

void Heap::advanceMarking() {
    if (marker_.isActive()) {
        if (marker_.finish()) finishMarking();
    } else if (old_.usedBytes() > fullThreshold_ || (stress_ && youngCollections_ % 8 == 1)) {
        startMarking();
    }
}

void Heap::startMarking() {
    log_.begin(old_.usedBytes());
    auto& record = log_.current();
    old_.beginMarking();
    tracing_.abandonChunks();
    marker_.begin();
    world.visitThreads([&](Thread& thread) {
        walkStack(stackMaps_, thread, Marker::visitRoot, &marker_);
        marker_.add(thread.locals);
        record.threadLocals += thread.locals != nullptr;
        for (auto* scope = thread.roots; scope; scope = scope->previous) scope->visit(Marker::visitRoot, &marker_);
    });
    references_.visitStrong([&](Object* object) {
        marker_.add(object);
        ++record.retainedReferences;
        return object;
    });
    record.stackReferences = static_cast<int64_t>(marker_.addedCount());
    visitStaticObjects([&](Object* object) {
        marker_.addReferences(object);
        ++record.staticObjects;
    });
    remembered_.visit([this](Object* object) { marker_.addReferences(object); });
    pins_.visit([this](Object* object) {
        if (isYoung(object)) marker_.addReferences(object);
        else marker_.add(object);
    });
    marker_.start();
}

void Heap::finishMarking() {
    sweeping_ = true;
    while (auto* object = markedWeak_.pop()) weakReferences_.add(object);
    examine();
    sweeping_ = false;
    remembered_.retain([this](Object* object) { return old_.isLive(object); });
    old_.finishMarking();
    resetThreshold();
    ++fullCollections_;
    log_.finish(old_.usedBytes(), marker_.markedObjects());
    if (old_.reservedBytes() > old_.usedBytes() * 4 + kMinimumFullThreshold) fullRequested_ = true;
}

}
