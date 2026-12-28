#pragma once

#include "String.h"

extern "C" {

uint8_t* sora_foreign_mark();
void sora_foreign_release(uint8_t* mark);
uint8_t* sora_foreign_allocate(int64_t size);
uint8_t* sora_foreign_string(sora::Object* string);
char16_t* sora_foreign_wide_string(sora::Object* string);

}
