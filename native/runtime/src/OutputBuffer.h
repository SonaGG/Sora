#pragma once

#include "Platform.h"
#include "String.h"

namespace sora {

class OutputBuffer {
public:
    using Write = void (*)(const char* text, size_t length);

    explicit OutputBuffer(Write write) : write_(write) {}
    OutputBuffer(const OutputBuffer&) = delete;
    OutputBuffer& operator=(const OutputBuffer&) = delete;
    ~OutputBuffer() { flush(); }

    void append(const char* text) {
        while (*text) append(static_cast<uint32_t>(*text++));
    }

    void append(String* string) {
        append([string] { return string; });
    }

    template <typename Text>
    auto append(Text text) -> decltype(text()->length(), void()) {
        size_t length = text()->length();
        for (size_t index = 0; index < length; ++index) {
            uint32_t unit = text()->at(index);
            if (isHighSurrogate(unit) && index + 1 < length && isLowSurrogate(text()->at(index + 1))) {
                unit = 0x10000 + ((unit - 0xD800) << 10) + (text()->at(++index) - 0xDC00u);
            } else if (isHighSurrogate(unit) || isLowSurrogate(unit)) {
                unit = 0xFFFD;
            }
            append(unit);
        }
    }

    void append(uint32_t codePoint) {
        if (size_ + 4 > sizeof(bytes_)) flush();
        if (kExpandsNewlines && codePoint == '\n') put('\r');
        if (codePoint < 0x80) return put(codePoint);
        if (codePoint < 0x800) {
            put(0xC0 | codePoint >> 6);
        } else {
            if (codePoint < 0x10000) {
                put(0xE0 | codePoint >> 12);
            } else {
                put(0xF0 | codePoint >> 18);
                put(0x80 | (codePoint >> 12 & 0x3F));
            }
            put(0x80 | (codePoint >> 6 & 0x3F));
        }
        put(0x80 | (codePoint & 0x3F));
    }

private:
    static bool isHighSurrogate(uint32_t unit) { return (unit & 0xFC00) == 0xD800; }
    static bool isLowSurrogate(uint32_t unit) { return (unit & 0xFC00) == 0xDC00; }
    void put(uint32_t byte) { bytes_[size_++] = static_cast<char>(byte); }
    void flush() {
        if (size_) write_(bytes_, size_);
        size_ = 0;
    }

    Write write_;
    size_t size_ = 0;
    char bytes_[2048];
};

}
