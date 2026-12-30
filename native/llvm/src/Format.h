#pragma once

#include <cstdint>

namespace sora {

constexpr uint32_t kMagic = 0x534F5241;
constexpr uint32_t kFormatVersion = 20;

enum class Type : uint8_t { Void, I1, I8, I16, I32, I64, F32, F64, Ref, Ptr, I64I64, I64F64, F64I64, F64F64, I64x2, F32x2, F32x3, F32x4, F64x2, F64x3, F64x4, Narrow, Vector, Tuple, Count };

enum class Op : uint8_t {
    Param, Const, Null, GlobalAddress, FunctionAddress,
    Add, Sub, Mul, SDiv, UDiv, SRem, URem, And, Or, Xor, Shl, AShr, LShr,
    FAdd, FSub, FMul, FDiv, FRem, FNeg,
    ICmp, FCmp,
    Trunc, ZExt, SExt, SIToFP, FPToSI, FPExt, FPTrunc, BitCast,
    Offset, Index, Load, Store, Decode, Encode, Select, Phi,
    Call, CallIndirect, Br, CondBr, Switch, Ret, Unreachable,
    Thread, AddressBits, TypeWord, ToPointer, Invoke, InvokeIndirect, UIToFP,
    AtomicExchange, AtomicAdd, CompareExchange, ByValue, Pack, Extract, Known,
};

enum FunctionFlag : uint32_t {
    kExported = 1u << 0,
    kManaged = 1u << 1,
    kNoSafepoint = 1u << 2,
    kCold = 1u << 3,
    kNoInline = 1u << 4,
    kAlwaysInline = 1u << 5,
    kNoReturn = 1u << 6,
    kPure = 1u << 7,
    kForeign = 1u << 8,
    kCallback = 1u << 9,
    kShared = 1u << 10,
    kBackward = 1u << 11,
    kAvailable = 1u << 12,
    kContext = 1u << 13,
    kAllocationFree = 1u << 14,
    kConstructor = 1u << 15,
};

enum MemoryFlag : uint32_t {
    kVolatile = 1u << 0,
    kInvariant = 1u << 1,
    kNonNull = 1u << 2,
    kAcquire = 1u << 3,
    kRelaxed = 1u << 4,
    kUndivided = kAcquire | kRelaxed,
};

enum GlobalFlag : uint32_t {
    kConstantData = 1u << 0,
    kExportedData = 1u << 1,
    kObjectData = 1u << 2,
    kImportedData = 1u << 3,
    kAvailableData = 1u << 4,
    kIdentityData = 1u << 5,
};

enum class RelocationKind : uint32_t { Global64, Global32, Function32 };

enum class OutputKind : uint32_t { Object, Assembly, Ir, Bitcode };

enum Stability : uint32_t { kChanging, kConstructed, kInitialized };

constexpr uint32_t kAliasShift = 5;
constexpr uint32_t kFixedCountShift = 1;
constexpr uint32_t kLengthGroup = 4;
constexpr uint32_t kInitializationGroup = 6;
constexpr uint32_t kLengthOffset = 8;
constexpr unsigned kManagedAddressSpace = 1;
constexpr unsigned kNarrowAddressSpace = 270;
constexpr char kDecodeName[] = "sora.decode";
constexpr char kEncodeName[] = "sora.encode";
constexpr char kNewName[] = "sora.new";
constexpr char kEscapedName[] = "sora.escaped";
constexpr char kHoldName[] = "sora.hold";
constexpr char kReclaimName[] = "sora_reclaim";
constexpr char kOwnedName[] = "sora-owned";
constexpr uint64_t kOwnedAllocation = uint64_t{1} << 63;
constexpr char kRememberName[] = "sora_remember";
constexpr char kRememberElementName[] = "sora_remember_element";
constexpr char kEndInitializationName[] = "sora_end_initialization";
constexpr char kStableName[] = "sora.stable";
constexpr char kEmptyName[] = "sora.empty";
constexpr char kThreadName[] = "sora_thread";
constexpr char kCellsName[] = "sora_owned_cells";
constexpr char kForeignName[] = "sora-foreign";
constexpr char kOwnName[] = "sora-own";
constexpr char kCallbackName[] = "sora-callback";
constexpr char kSharedName[] = "sora-shared";
constexpr char kBackwardName[] = "sora-backward";
constexpr char kContextName[] = "sora-context";
constexpr char kAllocationFreeName[] = "sora-allocation-free";
constexpr char kLeafName[] = "gc-leaf-function";
constexpr char kGcName[] = "sora";

}
