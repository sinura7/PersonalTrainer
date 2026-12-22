package com.sinura.personaltrainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GymMapSelectionTest {
    @Test
    fun fiveOwnerPinsKeepCotrelleIdAndDisplayRole() {
        assertEquals(5, GymMapLayout.PINS.size)
        assertEquals(
            setOf(
                "gym-home",
                "gym-work",
                "gym-af-contrelle",
                "gym-af-major-mackenzie",
                "gym-af-weston",
            ),
            GymMapLayout.OWNER_IDS,
        )
        assertTrue(GymMapLayout.roleOf("gym-af-contrelle").contains("Machine and cable"))
        assertEquals("No machine log yet", GymMapLayout.historyBadge(0))
        assertEquals("1 session here", GymMapLayout.historyBadge(1))
        assertEquals("4 sessions here", GymMapLayout.historyBadge(4))
    }

    @Test
    fun previewThenConfirmSelectsThePin() {
        val start = GymMapSelection(selectedId = null, previewId = null)
        val preview = start.preview("gym-af-weston")
        assertEquals("gym-af-weston", preview.activeId)
        assertNull(preview.selectedId)
        val confirmed = preview.confirm("gym-af-weston")
        assertEquals("gym-af-weston", confirmed.selectedId)
        assertEquals("gym-af-weston", confirmed.activeId)
        assertEquals("gym-af-weston", confirmed.clearPreview().previewId)
    }
}
