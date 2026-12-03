package me.htetoowai.latkwat.core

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

    /** Returns all registered engines in order. */
    fun all(): List<InputEngine> = orderedEngines
}
