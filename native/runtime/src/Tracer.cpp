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

void Tracer::visitRoot(void* context, uintptr_t* slot) {
    auto& tracer = *static_cast<Tracer*>(context);
    ++tracer.visitedRoots_;
    *slot = reinterpret_cast<uintptr_t>(tracer.forward(reinterpret_cast<Object*>(*slot)));
}

Object* Tracer::forward(Object* object) {
    if (heap.isYoung(object)) return evacuate(object);
    if (!heap.isFull()) {
        if (heap.oldSpace().isYoungLarge(object)) mark(object);
        return object;
    }
    if (heap.oldSpace().isCondemned(object)) return evacuate(object);
    if (heap.oldSpace().staysInPlace(object)) markInPlace(object);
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
    if (size >= kBigSize) return evacuateBig(object, header, size);
    if (size > static_cast<size_t>(limit_ - top_)) refill(size);
    auto* copy = reinterpret_cast<Object*>(top_);
    copyWords(top_, reinterpret_cast<const uint8_t*>(object), size);
    copy->setHeader(header);
    if (!replace(object, header, copy)) return header.forwardee();
    top_ += size;
    return copy;
}

Object* Tracer::evacuateBig(Object* object, ObjectHeader header, size_t size) {
    auto* begin = heap.oldSpace().allocate(size);
    auto* copy = reinterpret_cast<Object*>(begin);
    __builtin_memcpy(begin, object, size);
    copy->setHeader(header);
    copiedBigBytes_ += size;
    if (!replace(object, header, copy)) return header.forwardee();
    copiedBytes_ += size;
    heap.tracing().queue().push({begin, begin + size, TraceRange::kObjects});
    return copy;
}

bool Tracer::replace(Object* object, ObjectHeader& header, Object* copy) {
    if (heap.tracing().queue().isShared()) return object->replaceHeader(header, ObjectHeader::forwarding(copy));
    object->setHeader(ObjectHeader::forwarding(copy));
    return true;
}

void Tracer::markInPlace(Object* object) {
    auto& marks = heap.oldSpace().marks();
    if (!marks.mark(object)) return;
    auto* begin = reinterpret_cast<uint8_t*>(object);
    size_t size = object->size();
    if (!heap.oldSpace().isLarge(object)) marks.markLines(object, size);
    heap.tracing().queue().push({begin, begin + size, TraceRange::kObjects});
}

void Tracer::mark(Object* object) {
    if (object->state & Object::kMarked || object->setBits(Object::kMarked) & Object::kMarked) return;
    auto* begin = reinterpret_cast<uint8_t*>(object);
    heap.tracing().queue().push({begin, begin + object->size(), TraceRange::kObjects});
}

void Tracer::scan(Object* object) {
    sawPinned_ = false;
    ++scanned_;
    object->visitReferences([this](CompressedReference& reference) {
        if (reference) reference = compress(forward(decompress<Object>(reference)));
    });
    if (object->typeInfo()->isWeak()) heap.weakReferences().add(object);
    if (heap.isYoung(object)) return;
    object->state |= Object::kUnlogged;
    if (sawPinned_) heap.retain(object);
}

void Tracer::scan(Object* array, CompressedReference* begin, CompressedReference* end) {
    sawPinned_ = false;
    array->visitElements(begin, end, [this](CompressedReference& reference) {
        if (reference) reference = compress(forward(decompress<Object>(reference)));
    });
    if (sawPinned_ && array->state & Object::kUnlogged) heap.retain(array);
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
    copiedBytes_ += static_cast<size_t>(top_ - open_);
    open_ = top_;
    return range;
}

void Tracer::refill(size_t size) {
    if (open_ != top_) heap.tracing().queue().push(takeOpen());
    while (holed_ || (holed_ = heap.oldSpace().takeWithHoles())) {
        if (enterHole(size)) return;
        holed_ = nullptr;
        line_ = 0;
    }
    auto* chunk = heap.oldSpace().addChunk();
    use(chunk->begin(), chunk->end());
}

bool Tracer::enterHole(size_t size) {
    constexpr size_t kLines = Chunk::kUnit / MarkMap::kLineSize;
    auto* lines = heap.oldSpace().marks().linesOf(holed_);
    auto* base = reinterpret_cast<uint8_t*>(holed_);
    while (line_ < kLines) {
        while (line_ < kLines && lines[line_]) ++line_;
        auto start = line_;
        while (line_ < kLines && !lines[line_]) ++line_;
        if ((line_ - start) * MarkMap::kLineSize < size) continue;
        use(base + start * MarkMap::kLineSize, base + line_ * MarkMap::kLineSize);
        return true;
    }
    return false;
}

void Tracer::use(uint8_t* begin, uint8_t* end) {
    top_ = open_ = begin;
    limit_ = end;
}

void Tracer::abandonChunk() {
    holed_ = nullptr;
    line_ = 0;
    use(nullptr, nullptr);
    scanned_ = 0;
    copiedBigBytes_ = 0;
}

}
