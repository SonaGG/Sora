package associations

@Handler(Image.Companion::class)
interface Image {
    companion object {
        override fun toString(): String = "Image.Companion"
    }
}
