package me.htetoowai.latkwat.core

/** Pluggable candidate/auto-complete provider shared across typing and handwriting modes. */
interface SuggestionProvider {
    fun suggest(prefix: String, limit: Int = DEFAULT_LIMIT): List<String>

    companion object {
        const val DEFAULT_LIMIT: Int = 8
    }
}

/** Empty suggestion provider used when no dictionary or recognizer suggestions exist. */
object NoOpSuggestionProvider : SuggestionProvider {
    override fun suggest(prefix: String, limit: Int): List<String> = emptyList()
}
