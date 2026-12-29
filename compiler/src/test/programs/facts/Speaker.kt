package facts

class Speaker(val voice: Voice, val spare: Voice?, val size: Int) {
    var last: Voice = voice
    var late: Voice? = null
    var changing = size
}
