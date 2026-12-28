#pragma once

#include <cstddef>

namespace sora {

class CommandLine {
public:
    explicit CommandLine(const char16_t* text) : cursor_(text) {}

    void skipProgram() {
        bool isQuoted = false;
        while (*cursor_ && (isQuoted || !isBlank(*cursor_))) isQuoted ^= *cursor_++ == '"';
    }

    bool hasNext() {
        while (isBlank(*cursor_)) ++cursor_;
        return *cursor_;
    }

    template <typename Emit>
    void next(Emit emit) {
        bool isQuoted = false;
        while (*cursor_ && (isQuoted || !isBlank(*cursor_))) {
            size_t slashes = 0;
            while (cursor_[slashes] == '\\') ++slashes;
            cursor_ += slashes;
            bool isBeforeQuote = *cursor_ == '"';
            for (size_t count = isBeforeQuote ? slashes / 2 : slashes; count; --count) emit(u'\\');
            if (!isBeforeQuote) {
                if (*cursor_ && (isQuoted || !isBlank(*cursor_))) emit(*cursor_++);
            } else if (slashes % 2 || (isQuoted && cursor_[1] == '"')) {
                cursor_ += slashes % 2 ? 1 : 2;
                emit(u'"');
            } else {
                isQuoted = !isQuoted;
                ++cursor_;
            }
        }
    }

private:
    static bool isBlank(char16_t unit) { return unit == ' ' || unit == '\t'; }

    const char16_t* cursor_;
};

}
