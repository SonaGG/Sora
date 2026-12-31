#include "ImagePlacement.h"

#include "FoundSections.h"
#include "ImageView.h"

extern "C" {

using FindUnwindSections = int (*)(uintptr_t address, dyld_unwind_sections* sections);

__attribute__((weak_import)) int __unw_add_find_dynamic_unwind_sections(FindUnwindSections find);

extern const mach_header_64 __dso_handle;
extern const uint8_t textEnd[] __asm__("segment$end$__TEXT");

}

namespace sora {

namespace {

uintptr_t distance;

template <typename T>
void move(const T*& pointer) {
    if (pointer) pointer = reinterpret_cast<const T*>(reinterpret_cast<uintptr_t>(pointer) + distance);
}

int findUnwindSections(uintptr_t address, dyld_unwind_sections* sections) {
    auto original = address - distance;
    if (original - reinterpret_cast<uintptr_t>(&__dso_handle) >= static_cast<uintptr_t>(textEnd - reinterpret_cast<const uint8_t*>(&__dso_handle))) return 0;
    if (!_dyld_find_unwind_sections(reinterpret_cast<void*>(original), sections)) return 0;
    move(sections->mh);
    move(sections->dwarf_section);
    move(sections->compact_unwind_section);
    return 1;
}

}

uintptr_t placeImage() {
    distance = ImageView(__dso_handle).place();
    if (distance && __unw_add_find_dynamic_unwind_sections) __unw_add_find_dynamic_unwind_sections(findUnwindSections);
    return distance;
}

}
