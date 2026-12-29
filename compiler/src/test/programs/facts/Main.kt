package facts

fun fixed(speaker: Speaker): Int = speaker.voice.sound()

fun chosen(speaker: Speaker): Int = speaker.last.sound()

fun open(voices: List<Voice>): Int = voices.sumOf { it.sound() }

fun known(speaker: Speaker): Boolean = speaker.voice is Loud

fun unknown(speaker: Speaker): Boolean = speaker.last is Loud

fun present(speaker: Speaker): Boolean = speaker.spare != null

fun absent(speaker: Speaker): Boolean = speaker.late != null

fun stable(speaker: Speaker): Int = speaker.size

fun changing(speaker: Speaker): Int = speaker.changing

fun louder(): Int {
    val voices = mutableListOf<Voice>(Loud(6))
    voices.add(Loud(7))
    return voices[1].sound()
}

fun quieter(): Int {
    val voices = mutableListOf<Voice>(Quiet(6))
    voices.add(Quiet(7))
    return voices[1].sound()
}

fun main() {
    val speaker = Speaker(Loud(4), Loud(5), "6".toInt())
    println("${fixed(speaker)} ${chosen(speaker)} ${known(speaker)} ${unknown(speaker)} ${present(speaker)} ${absent(speaker)}")
    speaker.last = Quiet(8)
    speaker.late = Silent
    speaker.changing++
    println("${chosen(speaker)} ${unknown(speaker)} ${absent(speaker)} ${stable(speaker)} ${changing(speaker)}")
    println(open(listOf(Loud(1), Quiet(4), Silent, Echo(Loud(3)))))
    println("${louder()} ${quieter()}")
}
