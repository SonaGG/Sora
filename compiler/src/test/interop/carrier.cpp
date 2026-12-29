#include "distant.h"

#ifdef _WIN32
#include <stdexcept>

int distant(int value) {
    try {
        if (value < 0) throw std::invalid_argument("negative");
        return value * 3 + 1;
    } catch (const std::exception&) {
        return 0;
    }
}
#else
int distant(int value) { return value < 0 ? 0 : value * 3 + 1; }
#endif
