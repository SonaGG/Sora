package rejected.borrows

import gg.sona.sora.Borrowed

class KeepsView(@Borrowed view: View) {
    private val view = view
}
