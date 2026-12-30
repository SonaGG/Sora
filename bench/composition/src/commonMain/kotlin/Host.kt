package composition

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class Host(content: @Composable () -> Unit) {
    val root = Element()
    private val clock = BroadcastFrameClock()
    private val job = Job()
    private val scope = CoroutineScope(Dispatchers.Unconfined + clock + job)
    private val recomposer = Recomposer(scope.coroutineContext)
    private val composition = Composition(ElementApplier(root), recomposer)

    init {
        scope.launch { recomposer.runRecomposeAndApplyChanges() }
        composition.setContent(content)
    }

    fun update(change: () -> Unit) {
        change()
        Snapshot.sendApplyNotifications()
        clock.sendFrame(0)
    }

    fun close() {
        composition.dispose()
        recomposer.cancel()
        job.cancel()
    }
}
