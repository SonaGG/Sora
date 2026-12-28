#include "Worker.h"

#include "Threading.h"

namespace sora {

void Worker::enqueue(Job* job, bool toFront) {
    if (toFront) {
        job->next = first;
        first = job;
        if (!last) last = job;
        return;
    }
    job->next = nullptr;
    if (last) last->next = job;
    else first = job;
    last = job;
}

void Worker::delay(Job* job) {
    auto** link = &delayed;
    while (*link && (*link)->due <= job->due) link = &(*link)->next;
    job->next = *link;
    *link = job;
}

void Worker::promote(int64_t now) {
    while (delayed && delayed->due <= now) {
        auto* job = delayed;
        delayed = job->next;
        enqueue(job, false);
    }
}

Job* Worker::dequeue() {
    auto* job = first;
    if (!job) return nullptr;
    first = job->next;
    if (!first) last = nullptr;
    return job;
}

void Worker::notify() { __atomic_fetch_add(&signal, 1, __ATOMIC_RELEASE); }

}
