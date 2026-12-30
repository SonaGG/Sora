package gg.sona.sora.link

import java.nio.file.Path

internal class LinkRequest(
    val output: Path,
    val directory: Path,
    val inputs: List<Path>,
    val options: List<String>,
    val keepsSymbols: Boolean,
    val objectCount: Int,
)
