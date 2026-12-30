#include "Platform.h"

namespace sora {

namespace {

using Constructor = void (*)();

extern "C" const Constructor __CTOR_LIST__[];

}

void prepareLibrary() {}

void constructForeignObjects() {
    auto* last = __CTOR_LIST__ + 1;
    while (*last) ++last;
    while (--last > __CTOR_LIST__) (*last)();
}

}
