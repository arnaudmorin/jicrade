package fr.amorin.jicrade.ui.oncall

import fr.amorin.jicrade.data.local.OnCallPeriodEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class OverrideEditorTest {
    private fun period(start: Long, end: Long, vararg ids: String) =
        OnCallPeriodEntity(scheduleId = "s", rotationName = "r", start = start, end = end, type = "base", responderIds = ids.toList())

    @Test
    fun peopleSplitsScheduleMembersFromOthersAndExcludesMe() {
        val people = overridePeople("me", listOf("a", "me", "b", "a"), listOf("a", "b", "c", "me"))
        assertEquals(listOf("a", "b"), people.inSchedule)
        assertEquals(listOf("c"), people.others)
    }

    @Test
    fun busyOnlyCountsOverlappingPeriods() {
        val periods = listOf(period(0, 10, "a"), period(10, 20, "b"), period(20, 30, "c"))
        assertEquals(setOf("b"), busyDuring(periods, 10, 20))
        assertEquals(setOf("a", "b"), busyDuring(periods, 5, 15))
    }

    @Test
    fun rotationsAreDistinctAndLabelled() {
        val periods = listOf(
            period(0, 10, "a").copy(rotationId = "r1", rotationName = "Day"),
            period(10, 20, "b").copy(rotationId = "r2", rotationName = "Night"),
            period(20, 30, "a").copy(rotationId = "r1", rotationName = "Day"),
            period(30, 40, "c"),
        )
        val rotations = scheduleRotations(periods)
        assertEquals(listOf(Rotation("r1", "Day"), Rotation("r2", "Night")), rotations)
        assertEquals("All rotations", rotationLabel(emptyList(), rotations))
        assertEquals("Night", rotationLabel(listOf("r2"), rotations))
    }
}
