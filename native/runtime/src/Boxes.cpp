#include "Object.h"

extern "C" {

void sora_fill_boxes(uint8_t* boxes, const sora::TypeInfo* type, int32_t first) {
    for (int32_t index = 0; index < 256; ++index, boxes += 16) {
        reinterpret_cast<sora::Object*>(boxes)->setTypeInfo(type);
        *reinterpret_cast<int64_t*>(boxes + sizeof(sora::Object)) = first + index;
    }
}

}
