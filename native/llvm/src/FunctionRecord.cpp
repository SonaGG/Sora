#include "FunctionRecord.h"

namespace flint {

FunctionRecord FunctionRecord::read(Reader& reader) {
    FunctionRecord record;
    record.name = reader.string();
    record.flags = reader.word();
    record.returnType = static_cast<Type>(reader.word());
    uint32_t parameterCount = reader.word();
    uint32_t instructionCount = reader.word();
    uint32_t blockCount = reader.word();
    uint32_t extraCount = reader.word();
    record.parameterTypes = reader.words(parameterCount);
    record.heads = reader.words(instructionCount);
    record.first = reader.words(instructionCount);
    record.second = reader.words(instructionCount);
    record.third = reader.words(instructionCount);
    record.blockStarts = reader.words(blockCount);
    record.extra = reader.words(extraCount);
    return record;
}

}
