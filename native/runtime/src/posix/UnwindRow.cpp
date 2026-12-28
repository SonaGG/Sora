#include "UnwindRow.h"

#include "Platform.h"

namespace sora {

namespace {

constexpr uint8_t kOperandMask = 0x3F;
constexpr size_t kMaxRememberedRows = 4;

enum Instruction : uint8_t {
    kNop = 0x00,
    kSetLocation = 0x01,
    kAdvance1 = 0x02,
    kAdvance2 = 0x03,
    kAdvance4 = 0x04,
    kOffsetExtended = 0x05,
    kRestoreExtended = 0x06,
    kUndefinedRegister = 0x07,
    kSameValue = 0x08,
    kInRegister = 0x09,
    kRememberState = 0x0A,
    kRestoreState = 0x0B,
    kDefineFrame = 0x0C,
    kDefineFrameRegister = 0x0D,
    kDefineFrameOffset = 0x0E,
    kDefineFrameExpression = 0x0F,
    kExpression = 0x10,
    kOffsetExtendedSigned = 0x11,
    kDefineFrameSigned = 0x12,
    kDefineFrameOffsetSigned = 0x13,
    kValueOffset = 0x14,
    kValueExpression = 0x16,
    kArgumentsSize = 0x2E,
    kAdvance = 0x40,
    kOffset = 0x80,
    kRestore = 0xC0,
};

class RowBuilder {
public:
    RowBuilder(const CommonDescription& common, UnwindRow& row) : common_(common), row_(row) {}

    void run(const uint8_t* instructions, const uint8_t* end, uintptr_t location, uintptr_t address) {
        ByteReader reader(instructions);
        while (reader.cursor() < end) {
            auto code = reader.take<uint8_t>();
            auto operand = static_cast<uint8_t>(code & kOperandMask);
            switch (code & ~kOperandMask) {
                case kAdvance: location += operand * common_.codeAlignment; break;
                case kOffset: set(operand, UnwindRow::kSaved, scaled(reader.next())); break;
                case kRestore: restore(operand); break;
                default: location += execute(code, reader, location); break;
            }
            if (location > address) return;
        }
    }

    void finishCommon() { initial_ = row_; }

private:
    intptr_t scaled(uint64_t factor) const { return static_cast<intptr_t>(factor) * common_.dataAlignment; }

    void set(uint64_t number, UnwindRow::Kind kind, intptr_t value) {
        auto index = registerIndex(number);
        if (index < kRegisterCount) row_.rules[index] = {kind, value};
    }

    void setExpression(uint64_t number, UnwindRow::Kind kind, ByteReader& reader) {
        set(number, kind, reinterpret_cast<intptr_t>(reader.cursor()));
        reader.skip(reader.next());
    }

    void restore(uint64_t number) {
        auto index = registerIndex(number);
        if (index < kRegisterCount) row_.rules[index] = initial_.rules[index];
    }

    void defineFrame(uint64_t number, intptr_t offset) {
        row_.frameRegister = number;
        row_.frameOffset = offset;
        row_.frameExpression = nullptr;
    }

    uintptr_t execute(uint8_t code, ByteReader& reader, uintptr_t location) {
        uint64_t number;
        switch (code) {
            case kNop: break;
            case kSetLocation: return common_.pointers.read(reader) - location;
            case kAdvance1: return reader.take<uint8_t>() * common_.codeAlignment;
            case kAdvance2: return reader.take<uint16_t>() * common_.codeAlignment;
            case kAdvance4: return reader.take<uint32_t>() * common_.codeAlignment;
            case kOffsetExtended: number = reader.next(); set(number, UnwindRow::kSaved, scaled(reader.next())); break;
            case kOffsetExtendedSigned: number = reader.next(); set(number, UnwindRow::kSaved, scaled(static_cast<uint64_t>(reader.nextSigned()))); break;
            case kRestoreExtended: restore(reader.next()); break;
            case kUndefinedRegister: set(reader.next(), UnwindRow::kUndefined, 0); break;
            case kSameValue: set(reader.next(), UnwindRow::kUnchanged, 0); break;
            case kInRegister: number = reader.next(); set(number, UnwindRow::kRegister, static_cast<intptr_t>(reader.next())); break;
            case kRememberState: remember(); break;
            case kRestoreState: recall(); break;
            case kDefineFrame: number = reader.next(); defineFrame(number, static_cast<intptr_t>(reader.next())); break;
            case kDefineFrameSigned: number = reader.next(); defineFrame(number, scaled(static_cast<uint64_t>(reader.nextSigned()))); break;
            case kDefineFrameRegister: row_.frameRegister = reader.next(); break;
            case kDefineFrameOffset: row_.frameOffset = static_cast<intptr_t>(reader.next()); break;
            case kDefineFrameOffsetSigned: row_.frameOffset = scaled(static_cast<uint64_t>(reader.nextSigned())); break;
            case kDefineFrameExpression: row_.frameExpression = reader.cursor(); reader.skip(reader.next()); break;
            case kExpression: number = reader.next(); setExpression(number, UnwindRow::kSavedAt, reader); break;
            case kValueExpression: number = reader.next(); setExpression(number, UnwindRow::kValueAt, reader); break;
            case kValueOffset: number = reader.next(); set(number, UnwindRow::kValue, scaled(reader.next())); break;
            case kArgumentsSize: row_.argumentsSize = reader.next(); break;
            default: fail("unknown instruction in unwind data");
        }
        return 0;
    }

    void remember() {
        if (rememberedCount_ == kMaxRememberedRows) fail("unwind data remembers too many rows");
        remembered_[rememberedCount_++] = row_;
    }

    void recall() {
        if (!rememberedCount_) fail("unwind data recalls a missing row");
        auto argumentsSize = row_.argumentsSize;
        row_ = remembered_[--rememberedCount_];
        row_.argumentsSize = argumentsSize;
    }

    const CommonDescription& common_;
    UnwindRow& row_;
    size_t rememberedCount_ = 0;
    UnwindRow initial_;
    UnwindRow remembered_[kMaxRememberedRows];
};

}

UnwindRow UnwindRow::at(const CommonDescription& common, const FrameDescription& description, uintptr_t address) {
    UnwindRow row{};
    RowBuilder builder(common, row);
    builder.run(common.instructions, common.end, 0, UINTPTR_MAX);
    builder.finishCommon();
    builder.run(description.instructions, description.end, description.function, address);
    return row;
}

}
