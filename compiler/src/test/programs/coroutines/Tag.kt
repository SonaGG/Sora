package coroutines

import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

class Tag(val text: String) : AbstractCoroutineContextElement(Tag) {
    companion object Key : CoroutineContext.Key<Tag>
}
