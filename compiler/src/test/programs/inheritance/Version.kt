package inheritance

class Version(val number: Int) : Comparable<Version> {
    override fun compareTo(other: Version) = number - other.number
}
