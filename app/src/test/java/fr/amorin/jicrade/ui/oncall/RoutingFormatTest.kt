package fr.amorin.jicrade.ui.oncall

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class RoutingFormatTest {
    private fun parse(text: String) = Json.parseToJsonElement(text)

    @Test
    fun criteriaJoinConditionsInOrder() {
        assertEquals("All alerts", criteriaText(null))
        assertEquals("All alerts", criteriaText(parse("""{"type": "match-all"}""")))
        val any = parse(
            """{"type": "match-any-condition", "conditions": [
              {"field": "priority", "operation": "equals", "expectedValue": "P5", "order": 1},
              {"field": "priority", "operation": "equals", "expectedValue": "P4", "order": 0}
            ]}""",
        )
        assertEquals("priority equals \"P4\" OR priority equals \"P5\"", criteriaText(any))
        val all = parse(
            """{"type": "match-all-conditions", "conditions": [
              {"field": "extra-properties", "key": "env", "operation": "starts-with", "expectedValue": "prod"},
              {"field": "tags", "operation": "is-empty", "not": true}
            ]}""",
        )
        assertEquals("extra-properties[env] starts with \"prod\" AND tags is not empty", criteriaText(all))
    }

    @Test
    fun timeRestrictionsReadAsRanges() {
        assertEquals("Any time", timeRestrictionText(null, "Europe/Paris"))
        val daily = parse("""{"type": "time-of-day", "restriction": {"startHour": 8, "startMin": 0, "endHour": 18, "endMin": 30}}""")
        assertEquals("Every day 08:00–18:30", timeRestrictionText(daily, null))
        val weekly = parse(
            """{"type": "weekday-and-time-of-day", "restrictions": [
              {"startDay": "monday", "startHour": 9, "startMin": 0, "endDay": "friday", "endHour": 18, "endMin": 0}
            ]}""",
        )
        assertEquals("Mon 09:00 → Fri 18:00 (Europe/Paris)", timeRestrictionText(weekly, "Europe/Paris"))
    }
}
