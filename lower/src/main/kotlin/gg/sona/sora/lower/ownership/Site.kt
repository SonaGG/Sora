package gg.sona.sora.lower.ownership

internal data class Site(val file: String, val line: Int, val column: Int, val function: String, val caller: Site? = null, val isForeign: Boolean = false, val isTrusted: Boolean = false) {
    val visible: Site get() = generateSequence(this, Site::caller).first { !it.isTrusted || it.caller == null }
    val position: String get() = "$file:$line:$column"
    val shortPosition: String get() = "${file.substringAfterLast('/').substringAfterLast('\\')}:$line:$column"
}
