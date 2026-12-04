package me.htetoowai.latkwat.languages

import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import java.io.Closeable
import java.io.File
import java.io.IOException
import me.htetoowai.latkwat.engine.ja.KanjiDictionaryEntry
import me.htetoowai.latkwat.engine.ja.KanjiDictionaryStore

/** Validates SQLite magic header and required Mozc `entries` table before installing or opening. */
internal object SqliteIntegrityVerifier {
    private val SQLITE_MAGIC = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)

    fun hasSqliteHeader(file: File): Boolean {
        if (!file.isFile || file.length() < SQLITE_MAGIC.size) return false
        return runCatching {
            val header = ByteArray(SQLITE_MAGIC.size)
            file.inputStream().use { input ->
                var offset = 0
                while (offset < header.size) {
                    val read = input.read(header, offset, header.size - offset)
                    if (read <= 0) return@runCatching false
                    offset += read
                }
            }
            header.contentEquals(SQLITE_MAGIC)
        }.getOrDefault(false)
    }

    fun verify(file: File): Result<Unit> {
        if (!hasSqliteHeader(file)) {
            return Result.failure(IOException("Invalid SQLite dictionary file"))
        }
        return try {
            // Note: on JVM unit tests with isReturnDefaultValues=true, openDatabase returns null;
            // on Android runtime it returns a non-null database or throws SQLiteException.
            val db = SQLiteDatabase.openDatabase(
                file.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY,
            )
            if (db != null) {
                db.use { sqlite ->
                    sqlite.rawQuery(
                        "SELECT 1 FROM sqlite_master WHERE type='table' AND name='entries' LIMIT 1",
                        null,
                    ).use { cursor ->
                        if (!cursor.moveToFirst()) {
                            return Result.failure(
                                IOException("Dictionary database missing entries table"),
                            )
                        }
                    }
                }
            }
            Result.success(Unit)
        } catch (se: SQLiteException) {
            Result.failure(IOException("Corrupt SQLite dictionary database", se))
        } catch (t: Throwable) {
            Result.failure(IOException("Unable to validate dictionary database", t))
        }
    }
}

internal interface ReadOnlySqliteConnection : Closeable {
    val isOpen: Boolean
    fun queryEntries(sql: String, selectionArgs: Array<String>): List<KanjiDictionaryEntry>
}

private class AndroidReadOnlySqliteConnection(
    private val db: SQLiteDatabase,
) : ReadOnlySqliteConnection {

    override val isOpen: Boolean
        get() = db.isOpen

    override fun queryEntries(sql: String, selectionArgs: Array<String>): List<KanjiDictionaryEntry> =
        db.rawQuery(sql, selectionArgs).use { cursor ->
            val entries = ArrayList<KanjiDictionaryEntry>(cursor.count.coerceAtLeast(0))
            while (cursor.moveToNext()) {
                val r = cursor.getString(0) ?: continue
                val s = cursor.getString(1) ?: continue
                val c = cursor.getInt(2)
                entries.add(KanjiDictionaryEntry(reading = r, surface = s, cost = c))
            }
            entries
        }

    override fun close() {
        db.close()
    }

    companion object {
        fun open(file: File): ReadOnlySqliteConnection? {
            val db = try {
                SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            } catch (_: SQLiteException) {
                return null
            } ?: return null
            if (!db.isOpen) {
                runCatching { db.close() }
                return null
            }
            return AndroidReadOnlySqliteConnection(db)
        }
    }
}

/**
 * Thread-safe Android `SQLiteDatabase` (`OPEN_READONLY`) implementation of [KanjiDictionaryStore].
 *
 * Opens the installed `"ja"` dictionary lazily, closes/reloads cleanly when pack status changes,
 * and falls back cleanly (returning `isAvailable() == false` and empty lists) if missing or corrupt.
 */
class SqliteKanjiDictionaryStore internal constructor(
    private val dbFileProvider: () -> File?,
    private val connectionOpener: (File) -> ReadOnlySqliteConnection? = { file ->
        AndroidReadOnlySqliteConnection.open(file)
    },
) : KanjiDictionaryStore, Closeable {

    constructor(dbFileProvider: () -> File?) : this(
        dbFileProvider = dbFileProvider,
        connectionOpener = { file -> AndroidReadOnlySqliteConnection.open(file) },
    )

    constructor(
        storage: LanguagePackStorage,
        packId: String = DEFAULT_PACK_ID,
    ) : this({ storage.packPayloadFile(packId) })

    private val lock = Any()
    @Volatile
    private var storeEpoch: Long = 0L
    private var connection: ReadOnlySqliteConnection? = null
    private var openedFile: File? = null
    private var openedPath: String? = null
    private var openedLastModified: Long = -1L
    private var failedPath: String? = null
    private var failedLastModified: Long = -1L

    fun reload() {
        synchronized(lock) {
            closeLocked()
            failedPath = null
            failedLastModified = -1L
            ensureOpenLocked()
        }
    }

    override fun close() {
        synchronized(lock) {
            closeLocked()
            failedPath = null
            failedLastModified = -1L
        }
    }

    override fun cacheEpoch(): Long = storeEpoch

    override fun isAvailable(): Boolean = synchronized(lock) {
        ensureOpenLocked() != null
    }

    override fun lookupExact(reading: String, limit: Int): List<KanjiDictionaryEntry> {
        if (reading.isEmpty() || limit <= 0) return emptyList()
        return synchronized(lock) {
            val conn = ensureOpenLocked() ?: return emptyList()
            try {
                conn.queryEntries(
                    EXACT_QUERY,
                    arrayOf(reading, limit.toString()),
                )
            } catch (_: SQLiteException) {
                closeLocked()
                emptyList()
            } catch (_: IOException) {
                closeLocked()
                emptyList()
            }
        }
    }

    override fun lookupPrefix(prefix: String, limit: Int): List<KanjiDictionaryEntry> {
        if (prefix.isEmpty() || limit <= 0) return emptyList()
        val upper = KanjiDictionaryStore.prefixUpperBound(prefix) ?: return emptyList()
        return synchronized(lock) {
            val conn = ensureOpenLocked() ?: return emptyList()
            val maxReadingLength = (prefix.length + MAX_PREFIX_COMPLETION_SPAN).toString()
            try {
                conn.queryEntries(
                    PREFIX_QUERY,
                    arrayOf(prefix, upper, maxReadingLength, limit.toString()),
                )
            } catch (_: SQLiteException) {
                closeLocked()
                emptyList()
            } catch (_: IOException) {
                closeLocked()
                emptyList()
            }
        }
    }

    private fun ensureOpenLocked(): ReadOnlySqliteConnection? {
        val existing = connection
        val cachedFile = openedFile
        if (existing != null &&
            existing.isOpen &&
            cachedFile != null &&
            cachedFile.isFile &&
            cachedFile.lastModified() == openedLastModified
        ) {
            return existing
        }

        val file = dbFileProvider()?.takeIf { it.isFile }
        if (file == null) {
            if (existing != null) closeLocked()
            return null
        }

        val currentPath = file.absolutePath
        val currentModified = file.lastModified()
        if (existing != null &&
            existing.isOpen &&
            openedPath == currentPath &&
            openedLastModified == currentModified
        ) {
            openedFile = file
            return existing
        }

        if (existing != null) {
            closeLocked()
        }

        if (failedPath == currentPath && failedLastModified == currentModified) {
            return null
        }

        if (!SqliteIntegrityVerifier.hasSqliteHeader(file)) {
            failedPath = currentPath
            failedLastModified = currentModified
            return null
        }

        val opened = try {
            connectionOpener(file)
        } catch (_: SQLiteException) {
            null
        } catch (_: IOException) {
            null
        }

        if (opened == null || !opened.isOpen) {
            runCatching { opened?.close() }
            failedPath = currentPath
            failedLastModified = currentModified
            return null
        }

        connection = opened
        openedFile = file
        openedPath = currentPath
        openedLastModified = currentModified
        failedPath = null
        failedLastModified = -1L
        storeEpoch += 1L
        return opened
    }

    private fun closeLocked() {
        val existing = connection
        connection = null
        openedFile = null
        openedPath = null
        openedLastModified = -1L
        storeEpoch += 1L
        if (existing != null) {
            runCatching { existing.close() }
        }
    }

    companion object {
        const val DEFAULT_PACK_ID = "ja"
        const val MAX_PREFIX_COMPLETION_SPAN = 12
        internal const val EXACT_QUERY =
            "SELECT reading, surface, cost FROM entries WHERE reading = ? ORDER BY cost ASC, surface ASC LIMIT ?"
        internal const val PREFIX_QUERY =
            "SELECT reading, surface, cost FROM entries " +
                "WHERE reading > ? AND reading < ? AND length(reading) <= ? " +
                "ORDER BY length(reading) ASC, cost ASC LIMIT ?"
    }
}
