package gg.sona.sora.fuzz

import gg.sona.sora.fuzz.generate.Choices
import gg.sona.sora.fuzz.generate.ProgramWriter

class Candidate(val name: String, choices: Choices) {
    val source: String = ProgramWriter(choices, name).write()
    val values: IntArray = choices.values
}
