package me.htetoowai.latkwat.updater

/**
 * Semantic version representation for `v?MAJOR.MINOR(.PATCH)` release tags.
 * Compares components numerically so `0.10.0 > 0.4.0`.
 */
data class ReleaseVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
) : Comparable<ReleaseVersion> {

    override fun compareTo(other: ReleaseVersion): Int = compareValuesBy(
        this,
        other,
        ReleaseVersion::major,
        ReleaseVersion::minor,
        ReleaseVersion::patch,
    )

    override fun toString(): String = "$major.$minor.$patch"

    fun toTagName(): String = "v$major.$minor.$patch"

    fun isNewerThan(currentVersionName: String): Boolean {
        val current = parse(currentVersionName) ?: return false
        return this > current
    }

    companion object {
        private val SEMVER_REGEX = Regex("^[vV]?(\\d+)\\.(\\d+)(?:\\.(\\d+))?$")

        fun parse(raw: String): ReleaseVersion? {
            val match = SEMVER_REGEX.matchEntire(raw.trim()) ?: return null
            val major = match.groupValues[1].toIntOrNull() ?: return null
            val minor = match.groupValues[2].toIntOrNull() ?: return null
            val patchRaw = match.groupValues[3]
            val patch = if (patchRaw.isEmpty()) 0 else patchRaw.toIntOrNull() ?: return null
            return ReleaseVersion(major = major, minor = minor, patch = patch)
        }
    }
}
