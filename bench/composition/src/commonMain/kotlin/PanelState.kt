package composition

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class PanelState(id: Int, size: Int) {
    var accent by mutableIntStateOf(id)
    var cards by mutableStateOf(List(size) { CardState(id * size + it) })
}
