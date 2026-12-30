#include "Heap.h"
#include "RootScope.h"
#include "StackWalker.h"
#include "StaticObjects.h"
#include "World.h"

extern "C" [[gnu::weak]] void Kotlin_Internal_GC_GCInfoBuilder_setSweepStats(sora::Object* builder, const char* name, int64_t kept, int64_t swept);

namespace sora {

namespace {

bool countsObjects() { return &Kotlin_Internal_GC_GCInfoBuilder_setSweepStats != nullptr; }

}

bool Heap::shouldCompact() const {
    if (fullRequested_ || (stress_ && youngCollections_ - lastCompaction_ >= stressInterval_ - 1)) return true;
    size_t used = old_.usedBytes() - old_.youngLargeBytes();
    return used > limit() && (marker_.isActive() || used < kConcurrentMinimum);
}

void Heap::collectStopped() {
    auto start = monotonicNanoseconds();
    full_ = shouldCompact();
    if (full_) prepareFull();
    if (!stackMaps_.isLoaded()) stackMaps_.load(stackMapSection());
    auto scannedBefore = countsObjects() ? tracing_.scannedObjects() : 0;
    auto rescanned = remembered_.size();
    auto copiedBefore = tracing_.copiedBytes();
    tracing_.begin();
    pins_.visit([this](Object* object) { if (!isYoung(object)) tracing_.leader().forward(object); });
    visitRoots();
    tracing_.run();
    auto copied = tracing_.copiedBytes() - copiedBefore;
    if (!full_) youngLog_.addSurviving(copied);
    if (countsObjects() && !full_) countSurvivors(scannedBefore, rescanned);
    examine();
    isCrowded_ = false;
    if (!full_ && !stress_) nursery_.adapt(copied, monotonicNanoseconds() - start);
    collectNursery();
    ++youngCollections_;
    if (full_) finishFull();
    else advanceMarking();
}

void Heap::countSurvivors(size_t scannedBefore, size_t rescanned) {
    auto scanned = tracing_.scannedObjects() - scannedBefore;
    if (scanned > rescanned) oldObjects_ += static_cast<int64_t>(scanned - rescanned);
}

void Heap::examine() {
    auto survivor = [this](Object* object) { return this->survivor(object); };
    if (examinesOld()) references_.updateWeak(survivor);
    else references_.updateFreshWeak(survivor);
    references_.retainFresh([this](Object* object) { return isYoung(object); });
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
    lastCompaction_ = youngCollections_;
    old_.finishFullCollection();
    resetThreshold();
    ++fullCollections_;
    auto marked = static_cast<int64_t>(tracing_.scannedObjects()) - log_.current().staticObjects;
    log_.finish(old_.usedBytes(), marked, oldObjects_);
    stressInterval_ = stressInterval(marked);
    oldObjects_ = marked;
    __atomic_fetch_add(&compactions_, 1, __ATOMIC_RELAXED);
}

int64_t Heap::stressInterval(int64_t objects) const {
    auto interval = objects / kStressedObjects + static_cast<int64_t>(tracing_.copiedBigBytes()) / kStressedBytes;
    return interval > kMinimumStressInterval ? interval : kMinimumStressInterval;
}

void Heap::resetThreshold() {
    if (growth_) {
        fullThreshold_ = growth_(old_.usedBytes());
        return;
    }
    auto doubled = old_.usedBytes() * 2;
    fullThreshold_ = doubled > kMinimumFullThreshold ? doubled : kMinimumFullThreshold;
}

void Heap::collectNursery() {
    releasePins();
    remembered_.clear();
    auto kept = old_.settleLarge();
    if (!full_) youngLog_.addSurviving(kept);
    size_t allocating = 0;
    world.visitThreads([&](Thread& thread) {
        allocating += thread.bufferEnd != nullptr;
        youngLog_.addAllocated(thread.takeUncounted());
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
    } else if (old_.usedBytes() > fullThreshold_ || markingRequested_ || (stress_ && youngCollections_ - lastCompaction_ == 1)) {
        startMarking();
    }
}

void Heap::startMarking() {
    markingRequested_ = false;
    log_.begin(old_.usedBytes());
    auto& record = log_.current();
    record.objectsBefore = oldObjects_;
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
    log_.finish(old_.usedBytes(), static_cast<int64_t>(marker_.markedObjects()), log_.current().objectsBefore);
    oldObjects_ -= log_.current().sweptObjects;
    if (old_.reservedBytes() > old_.usedBytes() * 4 + kMinimumFullThreshold) fullRequested_ = true;
}

}
