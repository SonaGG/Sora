#pragma once

#include "ObjectiveApi.h"

namespace sora {

struct Foundation {
    Class object;
    Class string;
    Class number;
    Class array;
    Class mutableArray;
    Class set;
    Class mutableSet;
    Class dictionary;
    Class mutableDictionary;
    Class enumerator;
    Class exception;
    id null;

    void load();
};

extern Foundation foundation;

}
