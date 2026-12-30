#pragma once

#include "MarkWorker.h"

namespace sora {

class Marker {
public:
    static void visitRoot(void* marker, uintptr_t* slot);

    void initialize(ChunkSpace& space) { space_ = &space; }
    bool isActive() const { return isActive_; }
    bool isIdle() const { return __atomic_load_n(&idle_, __ATOMIC_RELAXED) == workerCount_; }
    void begin();
    void add(Object* object);
    void addReferences(Object* object);
    void addReferences(Object* array, const CompressedReference* begin, const CompressedReference* end) {
        array->visitElements(begin, end, [this](const CompressedReference& reference) { add(decompress<Object>(reference)); });
    }
    void start() { wake(); }
    bool finish();
    void cancel();
    size_t addedCount() const { return added_.size(); }
    size_t markedObjects() const;
    bool shouldContinue(MarkWorker& worker);

private:
    static constexpr uint32_t kMaxWorkers = 4;
    static constexpr size_t kWakeSize = 256;
    static constexpr size_t kBatch = 1024;
    static constexpr size_t kMinimumDonation = 128;

    static void run(void* worker);
    void startWorkers();
    void awaitWork(MarkWorker& worker);
    void takeBatch(MarkWorker& worker);
    void donate(MarkWorker& worker);
    void end();
    void wake();
    bool hasWork() const { return !isCancelled_ && (added_.size() || shared_.size()); }

    Mutex mutex_;
    ChunkSpace* space_;
    ObjectList added_;
    ReservedList<uint64_t> shared_;
    MarkWorker workers_[kMaxWorkers];
    uint32_t workerCount_;
    uint32_t idle_;
    uint32_t signal_;
    bool isActive_;
    bool isCancelled_;
    bool isFinishing_;
};

}

extern "C" uint32_t sora_marking;
