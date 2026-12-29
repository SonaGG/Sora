#pragma once

#include "ObjectiveApi.h"
#include "String.h"

namespace sora {

String* readString(id string);
id createForeignString(String* string);
id toForeignString(String* string);

}
