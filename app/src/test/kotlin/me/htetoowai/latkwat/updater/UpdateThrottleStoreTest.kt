package me.htetoowai.latkwat.updater

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateThrottleStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `enforces 24h throttle window and handles clock skew cleanly`() = runTest {
        var nowMs = 1_700_000_000_000L
        val scope = TestScope(UnconfinedTestDispatcher(testScheduler))
        val dataStore = PreferenceDataStoreFactory.create(
            scope = scope.backgroundScope,
            produceFile = { File(tempFolder.newFolder(), "latkwat_updater.preferences_pb") },
        )
        val store = DataStoreUpdateThrottleStore(
            dataStore = dataStore,
            clockMs = { nowMs },
        )

        assertTrue(store.isCheckDue())
        assertEquals(0L, store.getLastCheckedEpochMs())

        store.recordCheckCompleted()
        assertEquals(nowMs, store.getLastCheckedEpochMs())
        assertFalse(store.isCheckDue())

        nowMs += DataStoreUpdateThrottleStore.TWENTY_FOUR_HOURS_MS - 1_000L
        assertFalse(store.isCheckDue())

        nowMs += 1_000L
        assertTrue(store.isCheckDue())

        // Negative delta from clock skew should trigger a check instead of permanently throttling.
        store.recordCheckCompleted()
        nowMs -= 60_000L
        assertTrue(store.isCheckDue())
    }
}
