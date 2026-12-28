#include <link.h>

#include "Platform.h"
#include "UnwindSection.h"

extern "C" {

extern const ElfW(Ehdr) __ehdr_start;
extern const uint8_t _end[];

}

namespace sora {

namespace {

UnwindSection sectionOf(uintptr_t base, const ElfW(Phdr)* headers, size_t count) {
    UnwindSection section{UINTPTR_MAX, 0, nullptr};
    for (size_t index = 0; index < count; ++index) {
        auto& header = headers[index];
        auto begin = base + header.p_vaddr;
        auto end = begin + header.p_memsz;
        if (header.p_type == PT_GNU_EH_FRAME) section.index = reinterpret_cast<const uint8_t*>(begin);
        if (header.p_type != PT_LOAD) continue;
        if (begin < section.begin) section.begin = begin;
        if (end > section.end) section.end = end;
    }
    return section;
}

struct Search {
    uintptr_t address;
    UnwindSection found;
};

int visitLibrary(dl_phdr_info* library, size_t, void* context) {
    auto* search = static_cast<Search*>(context);
    auto section = sectionOf(library->dlpi_addr, library->dlpi_phdr, library->dlpi_phnum);
    if (!section.contains(search->address)) return 0;
    search->found = section;
    return 1;
}

}

UnwindSection UnwindSection::ofProgram() {
    auto* header = &__ehdr_start;
    auto base = header->e_type == ET_EXEC ? 0 : reinterpret_cast<uintptr_t>(header);
    return sectionOf(base, reinterpret_cast<const ElfW(Phdr)*>(reinterpret_cast<const uint8_t*>(header) + header->e_phoff), header->e_phnum);
}

UnwindSection UnwindSection::ofLibrary(uintptr_t address) {
    Search search{address, {}};
    dl_iterate_phdr(visitLibrary, &search);
    return search.found;
}

uintptr_t imageEnd() { return reinterpret_cast<uintptr_t>(_end); }

}
