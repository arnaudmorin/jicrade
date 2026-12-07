package fr.amorin.jicrade.sync

import fr.amorin.jicrade.data.local.AlertEntity
import fr.amorin.jicrade.data.local.NotificationMode
import fr.amorin.jicrade.data.local.PollingMode
import fr.amorin.jicrade.data.local.ResponderRef
import fr.amorin.jicrade.data.local.Settings
import fr.amorin.jicrade.data.repo.Duty
import fr.amorin.jicrade.data.repo.Escalation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationPolicyTest {
    private val me = "me"

    private fun alert(id: String, priority: String, vararg responders: ResponderRef) = AlertEntity(
        id = id, tinyId = id, message = id, description = null, status = "open", priority = priority,
        acknowledged = false, count = 1, owner = null, source = null, entity = null, alias = null,
        tags = emptyList(), extraProperties = emptyMap(), responders = responders.toList(), integrationName = null,
        createdAt = 0, updatedAt = 0, lastOccurredAt = null, ackTime = null, closeTime = null,
        snoozed = false, snoozedUntil = null, seen = false,
    )

    private val p1 = alert("a", "P1")
    private val p3 = alert("b", "P3")
    private val p5 = alert("c", "P5")
    private val forMe = alert("d", "P2", ResponderRef("team-1", "team"), ResponderRef(me, "user"))
    private val all = listOf(p1, p3, p5, forMe)
    private val primary = Duty(primary = true)
    private val backup = Duty(escalations = listOf(Escalation(15)))
    private val minute = 60_000L

    @Test
    fun neverSelectsNothing() {
        assertTrue(NotificationPolicy.select(all, Settings(notificationMode = NotificationMode.NEVER), duty = primary, accountId = me).isEmpty())
    }

    @Test
    fun alwaysAppliesPriorityThresholdOnly() {
        val prefs = Settings(notificationMode = NotificationMode.ALWAYS, minPriority = "P3")
        assertEquals(listOf(p1, p3, forMe), NotificationPolicy.select(all, prefs, duty = Duty(), accountId = me))
        assertEquals(listOf(p1), NotificationPolicy.select(all, prefs.copy(minPriority = "P1"), duty = Duty(), accountId = me))
    }

    @Test
    fun onCallModeNotifiesEverythingWhileOnCall() {
        val prefs = Settings(notificationMode = NotificationMode.ON_CALL, minPriority = "P5")
        assertEquals(all, NotificationPolicy.select(all, prefs, duty = primary, accountId = me))
    }

    @Test
    fun onCallModeOffDutyOnlyKeepsAlertsAddressedToMe() {
        val prefs = Settings(notificationMode = NotificationMode.ON_CALL, minPriority = "P5")
        assertEquals(listOf(forMe), NotificationPolicy.select(all, prefs, duty = Duty(), accountId = me))
        assertTrue(NotificationPolicy.select(all, prefs, duty = Duty(), accountId = "someone-else").isEmpty())
    }

    @Test
    fun dndBypassedOnlyWhilePrimary() {
        assertTrue(NotificationPolicy.bypassDnd(primary))
        assertFalse(NotificationPolicy.bypassDnd(backup))
        assertFalse(NotificationPolicy.bypassDnd(Duty()))
    }

    @Test
    fun backupOnlyGetsAddressedAlertsWhenNew() {
        val prefs = Settings(notificationMode = NotificationMode.ON_CALL, minPriority = "P5")
        assertEquals(listOf(forMe), NotificationPolicy.select(all, prefs, duty = backup, accountId = me))
    }

    @Test
    fun backupNotifiedWhenEscalationFiresOnUnackedAlert() {
        val prefs = Settings(notificationMode = NotificationMode.ON_CALL, minPriority = "P3")
        val late = 15 * minute
        assertEquals(listOf(p1, p3, forMe), NotificationPolicy.escalated(all, prefs, backup, from = late - minute, to = late))
        assertTrue(NotificationPolicy.escalated(all, prefs, backup, from = late, to = late + minute).isEmpty())
        assertTrue(NotificationPolicy.escalated(all, prefs, backup, from = 0, to = late).isEmpty())
        assertTrue(NotificationPolicy.escalated(all, prefs, primary, from = late - minute, to = late).isEmpty())
        assertTrue(NotificationPolicy.escalated(all, prefs.copy(notificationMode = NotificationMode.NEVER), backup, late - minute, late).isEmpty())
    }

    @Test
    fun escalationConditionDecidesForAckedAlerts() {
        val prefs = Settings(minPriority = "P5")
        val acked = p1.copy(status = "acked", acknowledged = true)
        val closed = p1.copy(status = "closed")
        val window = 15 * minute - 1..15 * minute
        assertTrue(NotificationPolicy.escalated(listOf(acked), prefs, backup, window.first, window.last).isEmpty())
        val untilClosed = Duty(escalations = listOf(Escalation(15, untilClosed = true)))
        assertEquals(listOf(acked), NotificationPolicy.escalated(listOf(acked, closed), prefs, untilClosed, window.first, window.last))
    }

    @Test
    fun pollingFollowsMode() {
        assertTrue(NotificationPolicy.pollingWanted(PollingMode.ON, onCall = false))
        assertFalse(NotificationPolicy.pollingWanted(PollingMode.OFF, onCall = true))
        assertTrue(NotificationPolicy.pollingWanted(PollingMode.AUTO, onCall = true))
        assertFalse(NotificationPolicy.pollingWanted(PollingMode.AUTO, onCall = false))
    }
}
