#pragma once

#include "ForeignReferences.h"
#include "Inside.h"
#include "KotlinCollections.h"
#include "KotlinObjects.h"
#include "WrapperClass.h"

namespace sora {

uint64_t collectionCount(id self, SEL command);
void addToCollection(id self, SEL command, id object);

}
