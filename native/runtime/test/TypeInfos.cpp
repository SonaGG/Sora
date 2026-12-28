#include "../src/Object.h"

extern "C" {

sora::TypeInfo sora_string_type = {1, 16, 1, 0, 0, 0, 0, {}};
sora::TypeInfo sora_array_type = {2, 12, 4, 1, 0, 0, 0, {}};
sora::TypeInfo sora_boolean_array_type = {3, 12, 1, 0, 0, 0, 0, {}};
sora::TypeInfo sora_byte_array_type = {4, 12, 1, 0, 0, 0, 0, {}};
sora::TypeInfo sora_char_array_type = {5, 12, 2, 0, 0, 0, 0, {}};
sora::TypeInfo sora_short_array_type = {6, 12, 2, 0, 0, 0, 0, {}};
sora::TypeInfo sora_int_array_type = {7, 12, 4, 0, 0, 0, 0, {}};
sora::TypeInfo sora_long_array_type = {8, 16, 8, 0, 0, 0, 0, {}};
sora::TypeInfo sora_float_array_type = {9, 12, 4, 0, 0, 0, 0, {}};
sora::TypeInfo sora_double_array_type = {10, 16, 8, 0, 0, 0, 0, {}};

}
