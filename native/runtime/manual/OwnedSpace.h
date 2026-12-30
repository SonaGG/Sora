#pragma once

#include "Object.h"

namespace sora {

void initializeOwned(uint8_t* begin, uint8_t* end);
Object* allocateOwned(TypeInfo* type);
void releaseOwned(Object* object);
void returnOwned();

}
