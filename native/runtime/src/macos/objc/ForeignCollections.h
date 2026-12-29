#pragma once

#include "Exceptions.h"
#include "ForeignReferences.h"
#include "Message.h"
#include "Outside.h"
#include "Receiver.h"
#include "Selectors.h"

extern "C" {

[[noreturn, gnu::weak, gnu::cold]] void Kotlin_ObjCExport_ThrowCollectionTooLarge();
[[noreturn, gnu::weak, gnu::cold]] void Kotlin_ObjCExport_ThrowCollectionConcurrentModification();

}

namespace sora {

int32_t countOf(const Receiver& collection);
Object* iterate(const Receiver& collection, SEL enumerator);

}
