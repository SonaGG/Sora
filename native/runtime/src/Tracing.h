#pragma once

#include "TraceQueue.h"
#include "Tracer.h"

namespace sora {

class Tracing {
public:
    void initialize() { queue_.initialize(); }
    TraceQueue& queue() { return queue_; }
    Tracer& leader() { return tracers_[0]; }
    void begin() { queue_.begin(); }
    void run() { leader().run(queue_.round()); }
    void abandonChunks();
    size_t scannedObjects() const;
    size_t copiedBigBytes() const;
    size_t copiedBytes() const;
    [[gnu::noinline]] void share(const TraceRange& range);
    void shareList(Object** objects, size_t count);

private:
    static constexpr uint32_t kMaxTracers = 8;
    static constexpr size_t kSliceSize = 1024;

    static void help(void* tracing);
    void wakeHelpers();
    void startHelpers();

    TraceQueue queue_;
    Tracer tracers_[kMaxTracers];
    uint32_t helpers_;
    uint32_t started_;
    uint32_t wakes_;
};

}
