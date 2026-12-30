#include "Tracing.h"

#include "Threading.h"

namespace sora {

void Tracing::abandonChunks() {
    for (uint32_t index = 0; index <= helpers_; ++index) tracers_[index].abandonChunk();
}

size_t Tracing::scannedObjects() const {
    size_t count = 0;
    for (uint32_t index = 0; index <= helpers_; ++index) count += tracers_[index].scanned();
    return count;
}

size_t Tracing::copiedBigBytes() const {
    size_t bytes = 0;
    for (uint32_t index = 0; index <= helpers_; ++index) bytes += tracers_[index].copiedBigBytes();
    return bytes;
}

size_t Tracing::copiedBytes() const {
    size_t bytes = 0;
    for (uint32_t index = 0; index <= helpers_; ++index) bytes += tracers_[index].copiedBytes();
    return bytes;
}

void Tracing::share(const TraceRange& range) {
    if (queue_.share(range)) wakeHelpers();
}

void Tracing::shareList(Object** objects, size_t count) {
    for (size_t start = 0; start < count; start += kSliceSize) {
        auto end = start + kSliceSize < count ? start + kSliceSize : count;
        share({reinterpret_cast<uint8_t*>(objects + start), reinterpret_cast<uint8_t*>(objects + end), TraceRange::kList});
    }
}

void Tracing::wakeHelpers() {
    if (!helpers_) startHelpers();
    __atomic_fetch_add(&wakes_, 1, __ATOMIC_RELEASE);
    wakeAll(&wakes_);
}

void Tracing::startHelpers() {
    auto processors = static_cast<uint32_t>(processorCount());
    auto wanted = processors < kMaxTracers ? processors - 1 : kMaxTracers - 1;
    while (helpers_ < wanted && startThread(help, this)) ++helpers_;
}

void Tracing::help(void* argument) {
    auto& tracing = *static_cast<Tracing*>(argument);
    auto& tracer = tracing.tracers_[__atomic_add_fetch(&tracing.started_, 1, __ATOMIC_RELAXED)];
    for (uint32_t seen = 0;;) {
        waitWhileEqual(&tracing.wakes_, seen, kForever);
        seen = __atomic_load_n(&tracing.wakes_, __ATOMIC_ACQUIRE);
        uint32_t round;
        if (tracing.queue_.join(round)) tracer.run(round);
    }
}

}
