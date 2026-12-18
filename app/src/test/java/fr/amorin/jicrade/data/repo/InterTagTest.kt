package fr.amorin.jicrade.data.repo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InterTagTest {
    private val me = "jane.doe@example.com"

    @Test
    fun findsMyTagInEveryAcceptedForm() {
        assertEquals(InterTag(45, "Jane.Doe@example.com", ""), myInterTag(listOf("prod", "inter:30:bob@example.com", "INTER:45:Jane.Doe@example.com"), me))
        assertEquals(InterTag(null, me, "disk: replaced"), myInterTag(listOf("Inter::$me:disk: replaced"), me))
        assertNull(myInterTag(listOf("inter:60", "iNter:60:$me", "inter60:$me", "inter:30:bob@example.com"), me))
    }

    @Test
    fun formatsAndEnforcesLengthLimit() {
        assertEquals("inter:60:$me", InterTag(60, me, "").text)
        assertEquals("inter:60:$me:fixed", InterTag(60, me, "fixed").text)
        assertTrue(InterTag(60, me, "x".repeat(MAX_TAG_LENGTH - 30)).valid)
        assertFalse(InterTag(60, me, "x".repeat(MAX_TAG_LENGTH - 29)).valid)
    }
}
