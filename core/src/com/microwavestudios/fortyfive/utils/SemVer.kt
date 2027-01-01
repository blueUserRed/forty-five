package com.microwavestudios.fortyfive.utils

import onj.value.OnjObject

class SemVer(
    val major: Int,
    val minor: Int,
    val patch: Int
) : Comparable<SemVer> {

    init {
        require(major >= 0) { "major version must not be negative" }
        require(minor >= 0) { "minor version must not be negative" }
        require(patch >= 0) { "patch version must not be negative" }
    }

    override fun toString(): String = "$major.$minor.$patch"

    override fun equals(other: Any?): Boolean = other is SemVer &&
            other.major == major &&
            other.minor == minor &&
            other.patch == patch

    override fun hashCode(): Int {
        var result = major
        result = 31 * result + minor
        result = 31 * result + patch
        return result
    }

    override operator fun compareTo(other: SemVer): Int {
        if (major != other.major) return major - other.major
        if (minor != other.minor) return minor - other.minor
        if (patch != other.patch) return patch - other.patch
        return 0
    }

    operator fun rangeUntil(other: SemVer): OpenEndRange<SemVer> = object : OpenEndRange<SemVer> {
        override val start: SemVer = this@SemVer
        override val endExclusive: SemVer = other
    }

    operator fun rangeTo(other: SemVer): ClosedRange<SemVer> = object : ClosedRange<SemVer> {
        override val start: SemVer = this@SemVer
        override val endInclusive: SemVer = other
    }

    fun copy(
        major: Int = this.major,
        minor: Int = this.minor,
        patch: Int = this.patch
    ) = SemVer(
        major, minor, patch
    )

    companion object {

        fun fromString(string: String): SemVer {
            val parts = string.split('.')
            require(parts.size == 3) { "SemVer must have three numbers" }
            val numbers = parts.map { it.toInt() }
            return SemVer(numbers[0], numbers[1], numbers[2])
        }

        fun fromOnj(obj: OnjObject): SemVer = SemVer(
            obj.get<Long>("major").toInt(),
            obj.get<Long>("minor").toInt(),
            obj.get<Long>("patch").toInt(),
        )

    }
}

data class GameVersion(val semVer: SemVer, val build: String) {

    override fun toString(): String = "$semVer ($build)"

    companion object {

        fun fromOnj(onj: OnjObject): GameVersion = GameVersion(
            SemVer.fromOnj(onj.get<OnjObject>("semVer")),
            onj.get<String>("build")
        )
    }
}
