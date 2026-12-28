#include "Array.h"
#include "Platform.h"
#include "RootScope.h"
#include "String.h"
#include "TraceTable.h"

extern "C" __attribute__((weak)) sora::TypeInfo sora_native_ptr_array_type;

namespace sora {

namespace {

constexpr size_t kMaximumFrames = 1024;

class Description {
public:
    void append(const char* text) {
        while (*text && size_ < sizeof(bytes_)) bytes_[size_++] = static_cast<uint8_t>(*text++);
    }

    void append(uint32_t number) {
        char digits[11];
        auto* cursor = digits + sizeof(digits);
        *--cursor = 0;
        do *--cursor = static_cast<char>('0' + number % 10);
        while (number /= 10);
        append(cursor);
    }

    String* string() const { return String::fromBytes(bytes_, size_); }

private:
    size_t size_ = 0;
    uint8_t bytes_[1024];
};

String* describe(const TraceFrame& frame) {
    Description description;
    if (*frame.owner) {
        description.append(frame.owner);
        description.append(".");
    }
    description.append(frame.name);
    description.append("(");
    description.append(frame.file);
    if (frame.line) {
        description.append(":");
        description.append(frame.line);
    }
    description.append(")");
    return description.string();
}

size_t countFrames(Array* addresses, uint32_t first) {
    size_t count = 0;
    for (uint32_t index = first; index < addresses->count; ++index) count += TraceFrames(addresses->elements<uintptr_t>()[index]).count();
    return count;
}

bool isSame(const TraceFrame& left, const TraceFrame& right) {
    return left.line == right.line && !__builtin_strcmp(left.name, right.name) && !__builtin_strcmp(left.owner, right.owner) &&
           !__builtin_strcmp(left.file, right.file);
}

size_t countCommonCallers(uintptr_t left, uintptr_t right) {
    TraceFrames frames[] = {TraceFrames(left), TraceFrames(right)};
    size_t counts[] = {frames[0].count(), frames[1].count()};
    if (!counts[0] || !counts[1]) return 0;
    size_t compared = (counts[0] < counts[1] ? counts[0] : counts[1]) - 1;
    TraceFrame current[2];
    for (size_t side = 0; side < 2; ++side) {
        for (size_t skipped = compared; skipped < counts[side]; ++skipped) frames[side].next(current[side]);
    }
    size_t common = 0;
    for (size_t index = 0; index < compared; ++index) {
        frames[0].next(current[0]);
        frames[1].next(current[1]);
        common = isSame(current[0], current[1]) ? common + 1 : 0;
    }
    return common;
}

}

}

extern "C" {

sora::Array* Kotlin_getCurrentStackTrace() {
    uintptr_t addresses[sora::kMaximumFrames];
    auto count = sora::captureFrames(addresses, sora::kMaximumFrames);
    auto* result = sora::Array::create(sora_native_ptr_array_type, static_cast<uint32_t>(count));
    __builtin_memcpy(result->elements<uintptr_t>(), addresses, count * sizeof(uintptr_t));
    return result;
}

sora::Array* Kotlin_getStackTraceStrings(sora::Array* addresses) {
    sora::Object* roots[] = {addresses, nullptr};
    sora::RootScope scope(roots, 2);
    roots[1] = sora::Array::create(sora_array_type, static_cast<uint32_t>(sora::countFrames(addresses, 0)));
    uint32_t position = 0;
    for (uint32_t index = 0; index < static_cast<sora::Array*>(roots[0])->count; ++index) {
        sora::TraceFrames frames(static_cast<sora::Array*>(roots[0])->elements<uintptr_t>()[index]);
        for (sora::TraceFrame frame; frames.next(frame);) {
            auto* text = sora::describe(frame);
            static_cast<sora::Array*>(roots[1])->store(position++, text);
        }
    }
    return static_cast<sora::Array*>(roots[1]);
}

int32_t sora_common_frames(sora::Array* top, sora::Array* other) {
    if (top == other) return 0;
    uint32_t common = 0;
    while (common < top->count && common < other->count &&
           top->elements<uintptr_t>()[top->count - 1 - common] == other->elements<uintptr_t>()[other->count - 1 - common]) {
        ++common;
    }
    auto count = sora::countFrames(other, other->count - common);
    if (common < top->count && common < other->count) {
        count += sora::countCommonCallers(top->elements<uintptr_t>()[top->count - 1 - common],
                                          other->elements<uintptr_t>()[other->count - 1 - common]);
    }
    return static_cast<int32_t>(count);
}

}
