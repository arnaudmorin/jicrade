package fr.amorin.jicrade.sync

import fr.amorin.jicrade.data.local.AlertEntity
import fr.amorin.jicrade.data.local.NotificationMode
import fr.amorin.jicrade.data.local.PollingMode
import fr.amorin.jicrade.data.local.Settings
import fr.amorin.jicrade.data.repo.Duty

object NotificationPolicy {
    fun select(candidates: List<AlertEntity>, prefs: Settings, duty: Duty, accountId: String): List<AlertEntity> {
        val urgentEnough = candidates.filter { it.priority <= prefs.minPriority }
        return when (prefs.notificationMode) {
            NotificationMode.NEVER -> emptyList()
            NotificationMode.ALWAYS -> urgentEnough
            NotificationMode.ON_CALL -> urgentEnough.filter { duty.primary || it.addressedTo(accountId) }
        }
    }

    /** Alerts whose escalation to me fired in (from, to] and that are still unhandled, mirroring JSM's escalation rules. */
    fun escalated(alerts: List<AlertEntity>, prefs: Settings, duty: Duty, from: Long, to: Long): List<AlertEntity> {
        if (prefs.notificationMode == NotificationMode.NEVER || duty.primary || from <= 0L) return emptyList()
        return alerts.filter { a ->
            a.priority <= prefs.minPriority && !a.snoozed && duty.escalations.any { e ->
                val firesAt = a.createdAt + e.delayMinutes * 60_000L
                firesAt in (from + 1)..to && if (e.untilClosed) !a.isClosed else a.isOpen
            }
        }
    }

    fun bypassDnd(duty: Duty): Boolean = duty.primary

    fun pollingWanted(mode: PollingMode, onCall: Boolean): Boolean = when (mode) {
        PollingMode.ON -> true
        PollingMode.OFF -> false
        PollingMode.AUTO -> onCall
    }

    private fun AlertEntity.addressedTo(accountId: String): Boolean =
        responders.any { it.type == "user" && it.id == accountId }
}
