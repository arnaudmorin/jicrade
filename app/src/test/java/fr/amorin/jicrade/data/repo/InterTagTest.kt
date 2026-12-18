package fr.amorin.jicrade.data.repo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InterTagTest {
    private val me = "jane.doe@example.com"

    @Test
    fun findsOnlyMyInterTag() {
        assertEquals("inter:60:$me", interTag(60, me))
        assertEquals(45, myInterMinutes(listOf("prod", "inter:30:bob@example.com", "inter:45:Jane.Doe@example.com"), me))
        assertNull(myInterMinutes(listOf("inter:x:$me", "inter:60", "interv:60:$me", "inter:30:bob@example.com"), me))
    }
}
