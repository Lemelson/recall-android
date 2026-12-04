package com.recall.android

import com.recall.android.ui.RecallRoutes
import com.recall.android.ui.computeWhatsNewVersionKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecallAppRoutingTest {

    @Test
    fun rootTabRoutesMatchFourPrimaryTabs() {
        assertEquals(
            listOf(
                RecallRoutes.DECKS,
                RecallRoutes.LIBRARY,
                RecallRoutes.STATS,
                RecallRoutes.SETTINGS,
            ),
            RecallRoutes.ROOT_TAB_ROUTES,
        )
    }

    @Test
    fun whatsNewVersionKeyChangesWhenVersionNameOrCodeChanges() {
        val v100 = computeWhatsNewVersionKey(versionName = "1.0.0", versionCode = 1, catalogVersion = 1)
        val v101 = computeWhatsNewVersionKey(versionName = "1.0.1", versionCode = 1, catalogVersion = 1)
        val v110 = computeWhatsNewVersionKey(versionName = "1.1.0", versionCode = 2, catalogVersion = 1)
        val v100Catalog2 = computeWhatsNewVersionKey(versionName = "1.0.0", versionCode = 1, catalogVersion = 2)

        assertTrue(v100 > 0)
        assertNotEquals(v100, v101)
        assertNotEquals(v100, v110)
        assertNotEquals(v100, v100Catalog2)
        assertTrue(v110 > v101)
        assertTrue(v101 > v100)
    }

    @Test
    fun whatsNewVersionKeyHandlesPreReleaseSuffixes() {
        val beta = computeWhatsNewVersionKey(versionName = "1.2.3-beta1", versionCode = 4, catalogVersion = 1)
        val stable = computeWhatsNewVersionKey(versionName = "1.2.3", versionCode = 4, catalogVersion = 1)
        assertEquals(stable, beta)
    }
}
