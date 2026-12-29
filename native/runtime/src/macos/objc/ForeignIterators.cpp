#include "ForeignCollections.h"

extern "C" {

[[gnu::weak]] void Kotlin_NSEnumeratorAsKIterator_done(sora::Object* iterator);
[[gnu::weak]] void Kotlin_NSEnumeratorAsKIterator_setNext(sora::Object* iterator, sora::Object* value);

void Kotlin_NSEnumeratorAsKIterator_computeNext(sora::Object* self) {
    sora::Receiver receiver(self);
    id next;
    sora::outside([&, iterator = receiver.get()] { next = objc_retain(sora::send(iterator, sora::selectors.nextObject)); });
    if (!next) return Kotlin_NSEnumeratorAsKIterator_done(receiver.object());
    auto* element = sora::elementToManaged(next, true);
    Kotlin_NSEnumeratorAsKIterator_setNext(receiver.object(), element);
}

}
