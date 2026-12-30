#include "compiled.h"

static volatile int hundred = 100;
static int offset = hundred;
static int count = 0;

extern "C" int doubled(int value) {
    ++count;
    return offset + value * 2;
}

extern "C" int calls(void) { return count; }
