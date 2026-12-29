package gg.sona.sora.interfaces

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val counter = TextStyle(color = Color(0xFFFFC857), fontSize = 14.sp)

@Composable
fun FeedScreen(feed: Feed, list: LazyListState) {
    Row(Modifier.fillMaxSize().background(Color(0xFF10141C))) {
        Column(Modifier.width(220.dp).fillMaxHeight().background(Color(0xFF161B26)).padding(12.dp)) {
            BasicText("Frame ${feed.ticks}", style = counter)
            repeat(12) { Meter(it) }
        }
        LazyColumn(Modifier.fillMaxSize(), list) {
            items(feed.posts, key = Post::id) { post -> PostCard(post, post.id == feed.selected) { feed.selected = post.id } }
        }
    }
}

@Composable
private fun Meter(index: Int) {
    val transition = rememberInfiniteTransition()
    val value by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(700 + index * 90, easing = LinearEasing), RepeatMode.Reverse))
    Canvas(Modifier.fillMaxWidth().height(28.dp).padding(vertical = 6.dp)) {
        drawRoundRect(Color(0xFF252C3B))
        drawRoundRect(Color(0xFF5AA9FF), size = size.copy(width = size.width * value))
        drawCircle(Color.White, radius = size.height / 2, center = Offset(size.width * value, size.height / 2))
    }
}
