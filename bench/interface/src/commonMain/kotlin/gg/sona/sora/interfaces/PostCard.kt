package gg.sona.sora.interfaces

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val shape = RoundedCornerShape(12.dp)
private val title = TextStyle(color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
private val body = TextStyle(color = Color(0xFFD0D4DC), fontSize = 13.sp)
private val label = TextStyle(color = Color(0xFF9AD0FF), fontSize = 11.sp)

@Composable
fun PostCard(post: Post, isSelected: Boolean, onSelect: () -> Unit) {
    val scale by animateFloatAsState(if (isSelected) 1f else 0.96f)
    val background = Brush.horizontalGradient(listOf(Color(0xFF1C2230), post.color.copy(alpha = 0.5f)))
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape).background(background).border(1.dp, if (isSelected) Color.White else Color(0x30FFFFFF), shape)
            .clickable(onClick = onSelect).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(post.color))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            BasicText(post.author, style = title)
            BasicText(post.text, style = body)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { post.tags.forEach { Tag(it) } }
        }
    }
}

@Composable
private fun Tag(text: String) {
    Box(Modifier.clip(CircleShape).background(Color(0x309AD0FF)).padding(horizontal = 8.dp, vertical = 2.dp)) { BasicText(text, style = label) }
}
