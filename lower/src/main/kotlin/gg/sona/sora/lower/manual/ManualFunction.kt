package gg.sona.sora.lower.manual

import gg.sona.sora.lower.Representation
import gg.sona.sora.lower.Signature

internal enum class ManualFunction(val description: String, val symbol: String, val signature: Signature) {
    AWAIT_CHANGE("awaitChange", "sora_wait", Signature(listOf(Representation.REFERENCE, Representation.INT), Representation.UNIT)),
    WAKE("wake", "sora_wake", Signature(listOf(Representation.REFERENCE), Representation.UNIT)),
    PRINT_TEXT("printText", "sora_print_text", Signature(listOf(Representation.LONG, Representation.INT), Representation.UNIT)),
    ENCODE_TEXT("encodeText", "sora_encode_text", Signature(listOf(Representation.REFERENCE, Representation.LONG), Representation.INT)),
    FORMAT_DOUBLE("formatDouble", "sora_format_double", Signature(listOf(Representation.DOUBLE, Representation.LONG), Representation.INT)),
    FORMAT_FLOAT("formatFloat", "sora_format_float", Signature(listOf(Representation.FLOAT, Representation.LONG), Representation.INT)),
}
