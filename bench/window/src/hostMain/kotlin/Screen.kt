package window

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import platform.AppKit.NSApp

private val text = TextStyle(color = Color.White, fontSize = 16.sp)
private val panel = Color(0xFF2A2D3A)
private val accent = Color(0xFF5B7CFA)

@Composable
fun Screen(seconds: Int?) {
    val counter = remember { FrameCounter() }
    LaunchedEffect(Unit) {
        counter.run(seconds)
        println("frames ${counter.total}")
        NSApp?.terminate(null)
    }
    Column(Modifier.fillMaxSize().background(Color(0xFF181A22)).padding(24.dp), Arrangement.spacedBy(16.dp)) {
        BasicText("${counter.rate} frames per second", style = text)
        MovingDot()
        CountButton()
        NameField()
        LazyColumn(Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).background(panel).padding(12.dp)) {
            items(10_000) { index -> BasicText("Row $index", Modifier.padding(6.dp), text) }
        }
    }
}

@Composable
private fun MovingDot() {
    val position by rememberInfiniteTransition().animateFloat(0f, 600f, infiniteRepeatable(tween(1500), RepeatMode.Reverse))
    Box(Modifier.offset(position.dp).size(32.dp).clip(CircleShape).background(accent))
}

@Composable
private fun CountButton() {
    var clicks by remember { mutableIntStateOf(0) }
    val interactions = remember { MutableInteractionSource() }
    val isHovered by interactions.collectIsHoveredAsState()
    val color = if (isHovered) accent else panel
    Box(Modifier.clip(RoundedCornerShape(8.dp)).hoverable(interactions).background(color).clickable { clicks++ }.padding(16.dp, 10.dp)) {
        BasicText("Clicked $clicks times", style = text)
    }
}

@Composable
private fun NameField() {
    var name by remember { mutableStateOf("Type here") }
    BasicTextField(name, { name = it }, Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(panel).padding(12.dp), textStyle = text)
}
