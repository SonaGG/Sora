#pragma once

#include "Mutex.h"
#include "ReservedList.h"
#include "Thread.h"

namespace sora {

class RememberedSet {
public:
    void initialize() { objects_.initialize(); }

    void add(Object* object) {
        auto& thread = sora_thread;
        if (thread.loggedNext == thread.loggedEnd) claim(thread);
        *thread.loggedNext++ = object;
    }

    template <typename Visit>
    void visit(Visit visit) {
        for (size_t index = 0; index < objects_.size(); ++index) {
            if (auto* object = objects_[index]) visit(object);
        }
    }

    template <typename Keep>
    void retain(Keep keep) {
        for (size_t index = 0; index < objects_.size(); ++index) {
            if (objects_[index] && !keep(objects_[index])) objects_[index] = nullptr;
        }
    }

    Object** entries() { return &objects_[0]; }
    size_t size() const { return objects_.size(); }
    void clear() { objects_.clear(); }

private:
    static constexpr size_t kSegment = 64;

    void claim(Thread& thread) {
        MutexGuard guard(mutex_);
        thread.loggedNext = objects_.append(kSegment);
        thread.loggedEnd = thread.loggedNext + kSegment;
    }

    Mutex mutex_;
    ObjectList objects_;
};

}
