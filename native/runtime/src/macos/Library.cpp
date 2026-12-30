#include "ImagePlacement.h"

extern "C" __attribute__((constructor)) void sora_load() { sora::placeImage(); }
