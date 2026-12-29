package gg.sona.sora.interfaces

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

class Feed(size: Int) {
    val posts = mutableStateListOf<Post>().apply { repeat(size) { add(post(it)) } }
    var selected by mutableIntStateOf(0)
    var ticks by mutableIntStateOf(0)

    fun advance(frame: Int) {
        ticks = frame
        if (frame % 15 == 0) selected = frame / 15 % posts.size
        if (frame % 40 == 0) posts[frame % posts.size] = post(frame + posts.size)
        if (frame % 90 == 0) posts.add(0, posts.removeAt(posts.lastIndex))
    }

    private fun post(id: Int): Post {
        val words = List(12 + id % 17) { WORDS[(id * 7 + it * 3) % WORDS.size] }
        val tags = List(1 + id % 4) { "#" + WORDS[(id + it) % WORDS.size] }
        return Post(id, "Author ${id % 50}", words.joinToString(" "), tags, Color(0xFF204060L + id * 0x070B13L % 0x808080L))
    }

    private companion object {
        val WORDS = listOf("render", "frame", "layout", "measure", "compose", "kotlin", "native", "cache", "scroll", "list", "state", "draw", "node")
    }
}
