#pragma once

#include <cstdint>

namespace sora {

struct CompactTable {
    static constexpr uint32_t kRegularPage = 2;
    static constexpr uint32_t kCompressedPage = 3;

    struct Header {
        uint32_t version;
        uint32_t encodings;
        uint32_t encodingCount;
        uint32_t personalities;
        uint32_t personalityCount;
        uint32_t pages;
        uint32_t pageCount;
    };

    struct Page {
        uint32_t function;
        uint32_t entries;
        uint32_t tables;
    };

    struct PageHeader {
        uint32_t kind;
        uint16_t entries;
        uint16_t entryCount;
        uint16_t encodings;
        uint16_t encodingCount;
    };

    struct Entry {
        uint32_t function;
        uint32_t encoding;
    };
};

}
