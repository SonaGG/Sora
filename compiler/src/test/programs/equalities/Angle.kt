package equalities

@Suppress("RESERVED_MEMBER_INSIDE_VALUE_CLASS")
value class Angle(val degrees: Int) {
    override fun equals(other: Any?) = other is Angle && degrees % 360 == other.degrees % 360

    override fun hashCode() = degrees % 360
}
