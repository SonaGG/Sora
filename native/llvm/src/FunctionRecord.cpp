#include "FunctionRecord.h"

namespace sora {

FunctionRecord FunctionRecord::read(Reader& reader) {
    FunctionRecord record;
    record.name = reader.string();
    record.flags = reader.word();
    record.returnType = static_cast<Type>(reader.word());
    uint32_t parameterCount = reader.word();
    uint32_t copyCount = reader.word();
    uint32_t resultCount = reader.word();
    uint32_t instructionCount = reader.word();
    uint32_t blockCount = reader.word();
    uint32_t extraCount = reader.word();
    record.parameterTypes = reader.words(parameterCount);
    record.copies = reader.words(copyCount * 3);
    record.results = reader.words(resultCount);
    record.heads = reader.words(instructionCount);
    record.first = reader.words(instructionCount);
    record.second = reader.words(instructionCount);
    record.third = reader.words(instructionCount);
    record.blockStarts = reader.words(blockCount);
    record.extra = reader.words(extraCount);
    if (uint32_t scopeWords = reader.word()) {
        uint32_t positionWords = reader.word();
        record.scopes = reader.words(scopeWords);
        record.positions = reader.words(positionWords);
        record.locations = reader.words(instructionCount);
    }
    return record;
}

}
