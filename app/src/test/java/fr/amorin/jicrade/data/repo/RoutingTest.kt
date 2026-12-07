package fr.amorin.jicrade.data.repo

import fr.amorin.jicrade.data.remote.decodeEscalations
import fr.amorin.jicrade.data.remote.decodeRoutingRules
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Test

class RoutingTest {
    private val json = Json { ignoreUnknownKeys = true }
    private fun parse(text: String): JsonElement = json.parseToJsonElement(text)

    private val escalations = json.decodeEscalations(
        parse(
            """
            {"values": [
              {"id": "esc", "name": "Default", "enabled": true, "rules": [
                {"condition": "if-not-acked", "notifyType": "default", "delay": 0, "recipient": {"id": "l1", "type": "schedule"}},
                {"condition": "if-not-acked", "notifyType": "default", "delay": 15, "recipient": {"id": "l2", "type": "schedule"}},
                {"condition": "if-not-closed", "notifyType": "default", "delay": {"timeAmount": 1, "timeUnit": "hours"}, "recipient": {"id": "l3", "type": "schedule"}},
                {"condition": "if-not-acked", "notifyType": "next", "delay": 5, "recipient": {"id": "l1", "type": "schedule"}},
                {"condition": "if-not-acked", "notifyType": "default", "delay": 30, "recipient": {"id": "u", "type": "user"}}
              ]},
              {"id": "night", "enabled": true, "rules": [
                {"condition": "if-not-closed", "notifyType": "default", "delay": 15, "recipient": {"id": "l3", "type": "schedule"}}
              ]},
              {"id": "off", "enabled": false, "rules": [
                {"notifyType": "default", "delay": 0, "recipient": {"id": "l2", "type": "schedule"}}
              ]}
            ]}
            """,
        ),
    )

    @Test
    fun levelsComeFromEscalationDelays() {
        val rules = json.decodeRoutingRules(parse("""[{"id": "r", "notify": {"id": "esc", "type": "escalation"}}]"""))
        assertEquals(
            mapOf("l1" to Escalation(0), "l2" to Escalation(15), "l3" to Escalation(60, untilClosed = true)),
            scheduleEscalations(rules, escalations),
        )
    }

    @Test
    fun earliestRouteWins() {
        val rules = json.decodeRoutingRules(
            parse(
                """{"values": [
                  {"notify": {"id": "esc", "type": "escalation"}},
                  {"notify": {"id": "night", "type": "escalation"}},
                  {"notify": {"id": "off", "type": "escalation"}},
                  {"notify": {"id": "l2", "type": "schedule"}},
                  {"notify": {"type": "none"}}
                ]}""",
            ),
        )
        val levels = scheduleEscalations(rules, escalations)
        assertEquals(Escalation(0), levels["l2"])
        assertEquals(Escalation(0), levels["l3"])
    }

    @Test
    fun unknownRoutingKeepsSchedulesPrimary() {
        assertEquals(Escalation(0), routedEscalation(null, "any"))
        assertEquals(null, routedEscalation(mapOf("l1" to Escalation(0)), "unrouted"))
        assertEquals(Escalation(15), routedEscalation(mapOf("l2" to Escalation(15)), "l2"))
    }
}
