#include "distant.h"

#include <atomic>

#ifdef _WIN32
#include <stdexcept>
#endif

namespace {

std::atomic<int> departed{0};

struct Visitor {
    int calls = 0;
    ~Visitor() { ++departed; }
};

thread_local Visitor visitor;

}

int departures(void) { return departed; }

#ifdef _WIN32
int distant(int value) {
    ++visitor.calls;
    try {
        if (value < 0) throw std::invalid_argument("negative");
        return value * 3 + 1;
    } catch (const std::exception&) {
        return 0;
    }
}
#else
int distant(int value) {
    ++visitor.calls;
    return value < 0 ? 0 : value * 3 + 1;
}
#endif
