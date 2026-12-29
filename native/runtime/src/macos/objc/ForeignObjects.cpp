#include "ForeignObjects.h"

#include "ForeignWord.h"
#include "Outside.h"

namespace sora {

ForeignObjects foreignObjects;

void ForeignObjects::add(Object* object, Owned owned) {
    auto isMain = pthread_main_np() != 0;
    auto index = young_.push(reinterpret_cast<uintptr_t>(object) | owned | (isMain ? kMadeOnMain : 0));
    if (!index) heap.afterMarking(Heap::kForeignObjects, update);
    if (index + 1 >= kYoungLimit) heap.crowd();
}

void ForeignObjects::releasePending() {
    if (!fromMain_.isPending() || !pthread_main_np()) return;
    outside([this] { fromMain_.drain(); });
}

void ForeignObjects::settle() {
    outside([] {
        foreignObjects.fromOthers_.settle();
        if (pthread_main_np()) foreignObjects.fromMain_.settle();
    });
}

void ForeignObjects::update(Heap& heap) {
    auto& objects = foreignObjects;
    if (!objects.oldLimit_) {
        objects.oldLimit_ = kMinimumOldLimit;
        objects.old_.initialize();
        heap.releaseForeignWith(settle);
    }
    if (heap.examinesOld()) objects.updateOld(heap);
    objects.updateYoung(heap);
    objects.fromMain_.schedule(&_dispatch_main_q);
    objects.fromOthers_.schedule(dispatch_get_global_queue(0, 0));
}

void ForeignObjects::updateYoung(Heap& heap) {
    size_t kept = 0;
    for (size_t index = 0; index < young_.size(); ++index) {
        auto entry = young_[index];
        auto* object = heap.survivor(objectOf(entry));
        if (!object) collect(entry);
        else if (heap.isYoung(object)) young_[kept++] = moved(entry, object);
        else old_.push(moved(entry, object));
    }
    young_.shrink(kept);
    if (old_.size() > oldLimit_ && !heap.isMarkingPending()) heap.scheduleMarking();
}

void ForeignObjects::updateOld(Heap& heap) {
    size_t count = 0;
    for (size_t index = 0; index < old_.size(); ++index) {
        auto entry = old_[index];
        if (auto* object = heap.survivor(objectOf(entry))) old_[count++] = moved(entry, object);
        else collect(entry);
    }
    old_.shrink(count);
    oldLimit_ = count * 2 > kMinimumOldLimit ? count * 2 : kMinimumOldLimit;
}

void ForeignObjects::collect(uintptr_t entry) {
    auto word = reinterpret_cast<uintptr_t>(foreignWord(objectOf(entry)));
    if (!word) return;
    auto& queue = entry & kMadeOnMain ? fromMain_ : fromOthers_;
    queue.add(entry & kWeakCell ? word | ReleaseQueue::kWeakCell : word);
}

}
