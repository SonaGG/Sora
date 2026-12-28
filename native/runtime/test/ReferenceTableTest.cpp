#include "../src/Heap.h"
#include "TestSupport.h"

namespace sora::test {

namespace {

void collectYoung() {
    auto target = heap.youngCollections() + 1;
    while (heap.youngCollections() < target) Array::create(sora_int_array_type, 1000);
}

bool isLetter(Object* object) { return matches(static_cast<String*>(object), u"letter"); }

}

void testReferenceTable() {
    auto& references = heap.references();
    auto* strong = references.create(text(u"letter"), 1);
    auto* weak = references.create(strong->object, 0);
    auto* dead = references.create(text(u"dead"), 0);
    collectYoung();
    EXPECT(isLetter(strong->object) && weak->object == strong->object);
    EXPECT(!dead->object);
    references.dispose(dead);
    EXPECT(references.create(strong->object, 1) == dead);
    references.dispose(strong);
    for (int count = 0; count < 5; ++count) collectYoung();
    EXPECT(isLetter(dead->object) && weak->object == dead->object);
    references.dispose(dead);
    references.dispose(weak);
}

}
