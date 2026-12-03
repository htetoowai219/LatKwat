package me.htetoowai.latkwat.core

import java.util.Locale

/** Ordered registry of available [InputEngine] implementations. */
class EngineRegistry(engines: List<InputEngine>) {
    private val orderedEngines: List<InputEngine> = engines.toList()
    private val enginesById: Map<String, InputEngine> = orderedEngines.associateBy { it.id }

    init {
        require(orderedEngines.isNotEmpty()) { "EngineRegistry requires at least one InputEngine" }
        require(enginesById.size == orderedEngines.size) { "Duplicate InputEngine IDs are not allowed" }
    }

    /** Returns the engine matching [id], or falls back to the first registered engine. */
    fun activeEngine(id: String): InputEngine = enginesById[id] ?: orderedEngines.first()

    /** Returns the engine matching [id], or null if not registered. */
    fun get(id: String): InputEngine? = enginesById[id]

    /** Returns the next engine ID in registration order, wrapping to the first. */
    fun nextEngineId(currentId: String): String {
        val currentIndex = orderedEngines.indexOfFirst { it.id == currentId }
        if (currentIndex < 0) return orderedEngines.first().id
        return orderedEngines[(currentIndex + 1) % orderedEngines.size].id
    }

    /** Returns the engine matching [locale] by exact normalized tag or language prefix. */
    fun engineForLocale(locale: String): InputEngine? {
        val normalized = normalizeLocale(locale)
        if (normalized.isEmpty()) return null
        orderedEngines.firstOrNull { normalizeLocale(it.localeTag) == normalized }?.let { return it }
        val langPrefix = normalized.substringBefore('_')
        return orderedEngines.firstOrNull {
            normalizeLocale(it.localeTag).substringBefore('_') == langPrefix
        }
    }

    /** Returns all registered engines in order. */
    fun all(): List<InputEngine> = orderedEngines

    private fun normalizeLocale(locale: String): String =
        locale.trim().replace('-', '_').lowercase(Locale.ROOT)
}
