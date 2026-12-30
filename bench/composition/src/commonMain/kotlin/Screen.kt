package composition

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ComposeNode
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember

private val LocalAccent = compositionLocalOf { 0 }

@Composable
fun Screen(panels: List<PanelState>) {
    for (panel in panels) key(panel) { Panel(panel) }
}

@Composable
private fun Panel(panel: PanelState) {
    CompositionLocalProvider(LocalAccent provides panel.accent) {
        Box(panel.accent, "panel") {
            for (card in panel.cards) key(card.id) { Card(card) }
        }
    }
}

@Composable
private fun Card(card: CardState) {
    val accent = LocalAccent.current
    val title = remember(card.id) { "card ${card.id}" }
    Box(accent, title) {
        Box(accent + 1, "likes ${card.likes}")
        if (card.isOpen) {
            Box(accent + 2, "details") { repeat(3) { Box(accent + it, "row") } }
        } else {
            Box(accent + 3, "closed")
        }
    }
}

@Composable
private fun Box(color: Int, label: String, content: @Composable () -> Unit = {}) {
    ComposeNode<Element, ElementApplier>(
        factory = ::Element,
        update = {
            set(color) { this.color = it }
            set(label) { this.label = it }
        },
        content = content,
    )
}
