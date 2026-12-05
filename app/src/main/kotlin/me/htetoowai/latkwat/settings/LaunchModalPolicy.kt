package me.htetoowai.latkwat.settings

import me.htetoowai.latkwat.prefs.ImePreferences

/** Mutually exclusive launch-time modals in [SettingsActivity]. */
enum class LaunchModal {
    NONE,
    ONBOARDING,
    WHATS_NEW,
}

/**
 * Pure policy enforcing strict mutual exclusivity between first-run onboarding and
 * offline version upgrade announcements.
 */
object LaunchModalPolicy {

    fun normalizeVersionKey(versionName: String): String =
        versionName.trim().removePrefix("v").removePrefix("V")

    fun decideOnLaunch(
        currentVersion: String,
        lastSeenVersion: String?,
        imeReady: Boolean,
        hasPriorPrefs: Boolean,
        hasReleaseNotesForCurrent: Boolean = ReleaseNotes.forVersion(currentVersion) != null,
    ): LaunchModal {
        val normalizedCurrent = normalizeVersionKey(currentVersion)
        val normalizedSeen = lastSeenVersion?.let(::normalizeVersionKey)

        if (normalizedSeen == null && !imeReady && !hasPriorPrefs) {
            return LaunchModal.ONBOARDING
        }
        if (normalizedSeen != normalizedCurrent && hasReleaseNotesForCurrent) {
            return LaunchModal.WHATS_NEW
        }
        return LaunchModal.NONE
    }

    fun evaluateAndPersistOnLaunch(
        preferences: ImePreferences,
        currentVersion: String,
        imeReady: Boolean,
        hasReleaseNotesForCurrent: Boolean = ReleaseNotes.forVersion(currentVersion) != null,
    ): LaunchModal {
        val normalizedCurrent = normalizeVersionKey(currentVersion)
        val modal = decideOnLaunch(
            currentVersion = normalizedCurrent,
            lastSeenVersion = preferences.lastSeenVersion,
            imeReady = imeReady,
            hasPriorPrefs = preferences.hasPriorUserPrefs(),
            hasReleaseNotesForCurrent = hasReleaseNotesForCurrent,
        )
        when (modal) {
            LaunchModal.ONBOARDING -> {
                // Record version silently on clean install so What's New does not follow Onboarding.
                preferences.recordVersionSeenIfUnset(normalizedCurrent)
            }
            LaunchModal.WHATS_NEW -> Unit
            LaunchModal.NONE -> {
                val normalizedSeen = preferences.lastSeenVersion?.let(::normalizeVersionKey)
                if (normalizedSeen != normalizedCurrent) {
                    preferences.lastSeenVersion = normalizedCurrent
                }
            }
        }
        return modal
    }

    fun markVersionSeen(
        preferences: ImePreferences,
        currentVersion: String,
    ) {
        val normalizedCurrent = normalizeVersionKey(currentVersion)
        if (normalizedCurrent.isNotEmpty()) {
            preferences.lastSeenVersion = normalizedCurrent
        }
    }
}
