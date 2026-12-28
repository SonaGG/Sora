package gg.sona.sora.interop

internal class EncodedFile(
    val header: MessageWriter,
    val declarations: MessageWriter,
    val bodies: MessageWriter,
    val types: MessageWriter,
    val signatures: MessageWriter,
    val strings: MessageWriter,
)
