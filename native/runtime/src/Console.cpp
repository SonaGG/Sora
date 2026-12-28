#include "Platform.h"
#include "String.h"

namespace sora {

namespace {

class OutputBuffer {
public:
    ~OutputBuffer() { flush(); }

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
    void put(uint32_t byte) { bytes_[size_++] = static_cast<char>(byte); }
    void flush() {
        if (size_) writeOutput(bytes_, size_);
        size_ = 0;
    }

    size_t size_ = 0;
    char bytes_[2048];
};

bool isHighSurrogate(uint32_t unit) { return (unit & 0xFC00) == 0xD800; }

bool isLowSurrogate(uint32_t unit) { return (unit & 0xFC00) == 0xDC00; }

void encode(String* string, OutputBuffer& output) {
    size_t length = string->length();
    for (size_t index = 0; index < length; ++index) {
        uint32_t unit = string->at(index);
        if (isHighSurrogate(unit) && index + 1 < length && isLowSurrogate(string->at(index + 1))) {
            unit = 0x10000 + ((unit - 0xD800) << 10) + (string->at(++index) - 0xDC00u);
        } else if (isHighSurrogate(unit) || isLowSurrogate(unit)) {
            unit = 0xFFFD;
        }
        output.append(unit);
    }
}

}

}

extern "C" {

void Kotlin_io_Console_print(sora::String* message) {
    sora::OutputBuffer output;
    sora::encode(message, output);
}

void Kotlin_io_Console_println(sora::String* message) {
    sora::OutputBuffer output;
    sora::encode(message, output);
    output.append('\n');
}

void Kotlin_io_Console_println0() {
    sora::OutputBuffer output;
    output.append('\n');
}

}
