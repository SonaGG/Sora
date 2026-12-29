package gg.sona.sora.interfaces

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
data class Post(val id: Int, val author: String, val text: String, val tags: List<String>, val color: Color)
