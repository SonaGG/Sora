package gg.sona.sora.lower

data class SourceFrame(val name: String, val file: String, val line: Int, val column: Int) {
    val position: String get() = if (column > 0) "$file:$line:$column" else "$file:$line"
}
