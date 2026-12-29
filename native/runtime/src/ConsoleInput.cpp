#include "Exceptions.h"
#include "Outside.h"
#include "Platform.h"
#include "Utf8.h"

namespace sora {

namespace {

constexpr size_t kInitialCapacity = 4096;
constexpr size_t kMinimumRead = 1024;

class LineReader {
public:
    String* next() {
        if (!lock_.tryLock()) outside([this] { lock_.lock(); });
        auto* line = read();
        lock_.unlock();
        return line;
    }

private:
    String* read() {
        size_t scanned = begin_;
        for (;;) {
            while (scanned < end_ && bytes_[scanned] != '\n') ++scanned;
            if (scanned < end_) return take(scanned, scanned + 1);
            scanned -= begin_;
            reserve();
            ptrdiff_t count;
            outside([&] { count = readInput(bytes_ + end_, capacity_ - end_); });
            if (count < 0) {
                lock_.unlock();
                sora_throw_illegal_state_exception();
            }
            if (!count) return begin_ == end_ ? nullptr : decode(end_, end_);
            end_ += static_cast<size_t>(count);
        }
    }

    String* take(size_t lineEnd, size_t next) {
        if (lineEnd > begin_ && bytes_[lineEnd - 1] == '\r') --lineEnd;
        return decode(lineEnd, next);
    }

    String* decode(size_t lineEnd, size_t next) {
        auto* line = bytes_ + begin_;
        size_t count = lineEnd - begin_;
        begin_ = next;
        return decodeUtf8(nullptr, line, count, false);
    }

    void reserve() {
        if (begin_) {
            __builtin_memmove(bytes_, bytes_ + begin_, end_ - begin_);
            end_ -= begin_;
            begin_ = 0;
        }
        if (capacity_ - end_ >= kMinimumRead) return;
        size_t capacity = capacity_ ? capacity_ * 2 : kInitialCapacity;
        auto* bytes = static_cast<uint8_t*>(resizeNative(bytes_, capacity));
        if (!bytes) {
            lock_.unlock();
            sora_throw_out_of_memory_error();
        }
        bytes_ = bytes;
        capacity_ = capacity;
    }

    Mutex lock_;
    uint8_t* bytes_;
    size_t capacity_;
    size_t begin_;
    size_t end_;
};

LineReader input;

}

}

extern "C" {

sora::String* Kotlin_io_Console_readlnOrNull() { return sora::input.next(); }

sora::String* Kotlin_io_Console_readLine() { return sora::input.next(); }

}
