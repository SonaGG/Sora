package ownership

import gg.sona.sora.Borrowed
import gg.sona.sora.Exclusive
import gg.sona.sora.Owned

@Owned
interface Stage : AutoCloseable {
    val name: String

    @Exclusive
    fun advance(@Borrowed input: Handle): Int

    fun label(): String = "stage $name"
}
