package com.salyvn.omnicraft.core

data class SemVer(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val preRelease: String? = null
) : Comparable<SemVer> {
    override fun compareTo(other: SemVer): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)
        if (preRelease == null && other.preRelease == null) return 0
        if (preRelease == null) return 1
        if (other.preRelease == null) return -1
        return comparePreRelease(preRelease, other.preRelease)
    }

    private fun comparePreRelease(left: String, right: String): Int {
        val leftParts = left.split('.')
        val rightParts = right.split('.')
        val count = maxOf(leftParts.size, rightParts.size)
        for (i in 0 until count) {
            val l = leftParts.getOrNull(i) ?: return -1
            val r = rightParts.getOrNull(i) ?: return 1
            val lNum = l.toIntOrNull()
            val rNum = r.toIntOrNull()
            val cmp = when {
                lNum != null && rNum != null -> lNum.compareTo(rNum)
                lNum != null -> -1
                rNum != null -> 1
                else -> l.compareTo(r)
            }
            if (cmp != 0) return cmp
        }
        return 0
    }

    companion object {
        private val PATTERN = Regex("""^[vV]?(\d+)(?:\.(\d+))?(?:\.(\d+))?(?:-([0-9A-Za-z.-]+))?(?:\+[0-9A-Za-z.-]+)?$""")

        fun parse(raw: String?): SemVer? {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return null
            val match = PATTERN.matchEntire(trimmed) ?: return null
            val major = match.groupValues[1].toIntOrNull() ?: return null
            val minor = match.groupValues[2].toIntOrNull() ?: 0
            val patch = match.groupValues[3].toIntOrNull() ?: 0
            val pre = match.groupValues[4].takeIf { it.isNotEmpty() }
            return SemVer(major, minor, patch, pre)
        }

        fun isNewer(candidate: String?, current: String?): Boolean {
            val candidateVer = parse(candidate) ?: return false
            val currentVer = parse(current) ?: return false
            return candidateVer > currentVer
        }
    }
}
