package composition

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class CardState(val id: Int) {
    var likes by mutableIntStateOf(id)
    var isOpen by mutableStateOf(id % 2 == 0)
}
