package fr.amorin.jicrade.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import fr.amorin.jicrade.data.repo.Escalation
import fr.amorin.jicrade.data.repo.NOT_ROUTED
import kotlinx.serialization.Serializable

@Serializable
data class ResponderRef(val id: String, val type: String)

@Entity(tableName = "alerts")
data class AlertEntity(
    @PrimaryKey val id: String,
    val tinyId: String,
    val message: String,
    val description: String?,
    val status: String,
    val priority: String,
    val acknowledged: Boolean,
    val count: Int,
    val owner: String?,
    val source: String?,
    val entity: String?,
    val alias: String?,
    val tags: List<String>,
    val extraProperties: Map<String, String>,
    val responders: List<ResponderRef>,
    val integrationName: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val lastOccurredAt: Long?,
    val ackTime: Long?,
    val closeTime: Long?,
    val snoozed: Boolean,
    val snoozedUntil: Long?,
    val seen: Boolean,
) {
    val isClosed: Boolean get() = status == "closed"
    val isAcked: Boolean get() = status == "acked" || (acknowledged && !isClosed)
    val isOpen: Boolean get() = !isClosed && !isAcked
}

@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey val accountId: String,
    val displayName: String,
    val avatarUrl: String?,
)

@Entity(tableName = "schedules")
data class ScheduleEntity(
    @PrimaryKey val id: String,
    val name: String,
    val teamId: String?,
    val timezone: String?,
    val enabled: Boolean,
    val onCallIds: List<String>,
    val nextOnCallIds: List<String>,
    val fetchedAt: Long,
    @ColumnInfo(defaultValue = "0") val escalationDelayMinutes: Int = 0,
    @ColumnInfo(defaultValue = "0") val escalationUntilClosed: Boolean = false,
) {
    /** Null when no routing rule reaches this schedule, so its shifts never page. */
    val escalation: Escalation?
        get() = if (escalationDelayMinutes == NOT_ROUTED) null else Escalation(escalationDelayMinutes, escalationUntilClosed)
}

@Entity(tableName = "on_call_periods")
data class OnCallPeriodEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val scheduleId: String,
    val rotationName: String,
    val rotationId: String? = null,
    val start: Long,
    val end: Long,
    val type: String,
    val responderIds: List<String>,
)
