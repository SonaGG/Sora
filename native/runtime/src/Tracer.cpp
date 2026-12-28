#include "Tracer.h"

#include "Heap.h"
#include "Vector.h"

namespace sora {

namespace {

constexpr size_t kInlineCopy = 256;

[[gnu::always_inline, clang::no_builtin("memcpy")]] inline void copyWords(uint8_t* target, const uint8_t* source, size_t size) {
    if (size > kInlineCopy) {
        __builtin_memcpy(target, source, size);
        return;
    }
    for (; size >= sizeof(Words); size -= sizeof(Words), target += sizeof(Words), source += sizeof(Words)) store(target, load<Words>(source));
    if (size) store(target, load<uint64_t>(source));
}

}

void Tracer::visitRoot(void* tracer, uintptr_t* slot) {
    *slot = reinterpret_cast<uintptr_t>(static_cast<Tracer*>(tracer)->forward(reinterpret_cast<Object*>(*slot)));
}

Object* Tracer::forward(Object* object) {
    if (heap.isYoung(object)) return evacuate(object);
    if (!heap.isFull()) return object;
    if (heap.oldSpace().isCondemned(object)) return evacuate(object);
    if (heap.oldSpace().isLarge(object)) mark(object);
    return object;
}

Object* Tracer::evacuate(Object* object) {
    auto header = object->header();
    if (header.isForwarded()) return header.forwardee();
    if (header.state & Object::kPinned && heap.isYoung(object)) {
        sawPinned_ = true;
        mark(object);
        return object;
    }
    size_t size = object->size(header.typeInfo());
    if (size > static_cast<size_t>(limit_ - top_)) replaceChunk();
    auto* copy = reinterpret_cast<Object*>(top_);
    copyWords(top_, reinterpret_cast<const uint8_t*>(object), size);
    copy->setHeader(header);
    if (!heap.tracing().queue().isShared()) object->setHeader(ObjectHeader::forwarding(copy));
    else if (!object->replaceHeader(header, ObjectHeader::forwarding(copy))) return header.forwardee();
    top_ += size;
    return copy;
}

void Tracer::mark(Object* object) {
    if (object->state & Object::kMarked || object->setBits(Object::kMarked) & Object::kMarked) return;
    auto* begin = reinterpret_cast<uint8_t*>(object);
    heap.tracing().queue().push({begin, begin + object->size(), TraceRange::kObjects});
}

void Tracer::scan(Object* object) {
    sawPinned_ = false;
    object->visitReferences([this](CompressedReference& reference) {
        if (reference) reference = compress(forward(decompress<Object>(reference)));
    });
    if (object->typeInfo()->isWeak()) heap.weakReferences().add(object);
    if (heap.isYoung(object)) return;
    object->state |= Object::kUnlogged;
    if (sawPinned_) heap.retain(object);
}

void Tracer::run(uint32_t round) {
    drain();
    for (TraceRange range; heap.tracing().queue().take(range, round);) {
        scan(range);
        drain();
    }
}

void Tracer::drain() {
    while (open_ != top_) scan(takeOpen());
}

void Tracer::scan(const TraceRange& range) {
    if (range.kind == TraceRange::kList) {
        for (auto** entry = reinterpret_cast<Object**>(range.begin); entry < reinterpret_cast<Object**>(range.end); ++entry) {
            if (!*entry) continue;
            scan(*entry);
            share();
        }
        return;
    }
    for (auto* next = range.begin; next < range.end;) {
        auto* object = reinterpret_cast<Object*>(next);
        next += object->size();
        scan(object);
        share();
    }
}

void Tracer::share() {
    if (static_cast<size_t>(top_ - open_) >= heap.tracing().queue().shareSize()) heap.tracing().share(takeOpen());
}

TraceRange Tracer::takeOpen() {
    TraceRange range{open_, top_, TraceRange::kObjects};
    open_ = top_;
    return range;
}

void Tracer::replaceChunk() {
    close();
    if (open_ != top_) heap.tracing().queue().push(takeOpen());
    chunk_ = heap.oldSpace().addChunk();
    top_ = open_ = chunk_->begin();
    limit_ = chunk_->end();
}

void Tracer::close() {
    if (chunk_) chunk_->top = top_;
    else top_ = open_ = limit_ = nullptr;
}

}
