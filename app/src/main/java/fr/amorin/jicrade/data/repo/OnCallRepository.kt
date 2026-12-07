package fr.amorin.jicrade.data.repo

import fr.amorin.jicrade.data.auth.SessionHolder
import fr.amorin.jicrade.data.local.Converters
import fr.amorin.jicrade.data.local.OnCallPeriodEntity
import fr.amorin.jicrade.data.local.ScheduleDao
import fr.amorin.jicrade.data.local.ScheduleEntity
import fr.amorin.jicrade.data.local.SettingsStore
import fr.amorin.jicrade.data.remote.OpsApi
import fr.amorin.jicrade.data.remote.api
import fr.amorin.jicrade.data.remote.decodeEscalations
import fr.amorin.jicrade.data.remote.decodeOverrides
import fr.amorin.jicrade.data.remote.decodeRoutingRules
import fr.amorin.jicrade.data.remote.dto.EscalationDto
import fr.amorin.jicrade.data.remote.dto.OverrideRequest
import fr.amorin.jicrade.data.remote.dto.OverrideResponderDto
import fr.amorin.jicrade.data.remote.dto.RoutingRuleDto
import fr.amorin.jicrade.data.remote.dto.ScheduleDto
import fr.amorin.jicrade.data.remote.dto.TimelineDto
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

data class ScheduleOverride(
    val alias: String,
    val responderId: String?,
    val start: Long,
    val end: Long,
    val rotationIds: List<String> = emptyList(),
)

data class ScheduleOnCall(
    val schedule: ScheduleEntity,
    val periods: List<OnCallPeriodEntity>,
)

/** Which of my current shifts page me: a primary one notifies every alert, escalations only late ones. */
data class Duty(val primary: Boolean = false, val escalations: List<Escalation> = emptyList()) {
    val onCall: Boolean get() = primary || escalations.isNotEmpty()
    val firstEscalation: Escalation? get() = escalations.minByOrNull { it.delayMinutes }
}

data class TeamRouting(
    val rules: List<RoutingRuleDto>,
    val escalations: List<EscalationDto>,
    val scheduleNames: Map<String, String>,
)

data class OnCallSnapshot(
    val schedules: List<ScheduleOnCall>,
    val names: Map<String, String>,
)

@Singleton
class OnCallRepository @Inject constructor(
    private val sessionHolder: SessionHolder,
    private val opsApi: OpsApi,
    private val scheduleDao: ScheduleDao,
    private val users: UserRepository,
    private val json: Json,
    private val settings: SettingsStore,
) {
    private val cloudId: String get() = sessionHolder.require().cloudId
    private val converters = Converters()

    fun snapshot(): Flow<OnCallSnapshot> = combine(
        scheduleDao.observeSchedules(),
        scheduleDao.observePeriods(),
        users.names(),
    ) { schedules, periods, names ->
        val byId = periods.groupBy { it.scheduleId }
        OnCallSnapshot(schedules.map { ScheduleOnCall(it, byId[it.id].orEmpty()) }, names)
    }

    fun dutyNow(): Flow<Duty> = combine(sessionHolder.session, snapshot()) { session, snap ->
        if (session == null) Duty() else duty(session.accountId, snap.schedules.map { it.schedule }, snap.schedules.flatMap { it.periods })
    }

    suspend fun myDuty(maxAgeMs: Long = 10 * 60_000L): Duty {
        val session = sessionHolder.require()
        val now = System.currentTimeMillis()
        var schedules = scheduleDao.schedules()
        if (schedules.isEmpty()) {
            runCatching { refresh() }
            schedules = scheduleDao.schedules()
        }
        val stale = schedules.filter { now - it.fetchedAt > maxAgeMs }
        if (stale.isNotEmpty()) {
            stale.forEach { s ->
                runCatching { api(json) { opsApi.onCalls(cloudId, s.id).onCallUsers } }
                    .onSuccess { ids -> scheduleDao.updateOnCall(s.id, converters.stringListToJson(ids), now) }
            }
            schedules = scheduleDao.schedules()
        }
        return duty(session.accountId, schedules, scheduleDao.periods(), now)
    }

    suspend fun nextBoundary(now: Long = System.currentTimeMillis()): Long? {
        val session = sessionHolder.session.value ?: return null
        return scheduleDao.periods().nextBoundary(session.accountId, now)
    }

    suspend fun refresh() {
        val session = sessionHolder.require()
        val now = System.currentTimeMillis()
        val mine = fetchSchedules().filter { it.teamId == session.teamId && it.enabled }
        val routing = runCatching { fetchRouting(session.teamId) }.getOrNull()
            ?.takeIf { (rules, _) -> rules.isNotEmpty() }
            ?.let { (rules, escalations) -> scheduleEscalations(rules, escalations) }

        val schedules = mine.map { s ->
            val escalation = routedEscalation(routing, s.id)
            ScheduleEntity(
                id = s.id,
                name = s.name ?: s.id,
                teamId = s.teamId,
                timezone = s.timezone,
                enabled = s.enabled,
                onCallIds = runCatching { api(json) { opsApi.onCalls(cloudId, s.id).onCallUsers } }.getOrDefault(emptyList()),
                nextOnCallIds = runCatching { api(json) { opsApi.nextOnCalls(cloudId, s.id).nextOnCallUsers } }.getOrDefault(emptyList()),
                fetchedAt = now,
                escalationDelayMinutes = escalation?.delayMinutes ?: NOT_ROUTED,
                escalationUntilClosed = escalation?.untilClosed ?: false,
            )
        }
        val months = settings.current().horizonMonths
        val periods = coroutineScope {
            mine.map { s ->
                async {
                    runCatching {
                        api(json) { opsApi.timeline(cloudId, s.id, interval = months + 1, intervalUnit = "months", date = formatIso(now)) }
                    }.getOrNull()?.toPeriods(s.id).orEmpty()
                }
            }.awaitAll().flatten()
        }
        scheduleDao.replaceAll(schedules, periods)

        val accountIds = schedules.flatMap { it.onCallIds + it.nextOnCallIds } + periods.flatMap { it.responderIds }
        users.ensure(accountIds + session.accountId)
    }

    suspend fun week(scheduleId: String, weekStart: Long): List<OnCallPeriodEntity> {
        val periods = api(json, "timeline") {
            opsApi.timeline(cloudId, scheduleId, interval = 7, intervalUnit = "days", date = formatIso(weekStart))
        }.toPeriods(scheduleId)
        users.ensure(periods.flatMap { it.responderIds })
        return periods
    }

    suspend fun overrides(scheduleId: String): List<ScheduleOverride> {
        val out = mutableListOf<ScheduleOverride>()
        var offset = 0
        while (true) {
            val page = api(json, "overrides") { json.decodeOverrides(opsApi.overrides(cloudId, scheduleId, offset = offset)) }
            offset += page.size
            out += page.mapNotNull { o ->
                ScheduleOverride(
                    alias = o.alias ?: return@mapNotNull null,
                    responderId = o.responder?.takeIf { it.type == "user" }?.id,
                    start = parseInstant(o.startDate) ?: return@mapNotNull null,
                    end = parseInstant(o.endDate) ?: return@mapNotNull null,
                    rotationIds = o.rotationIds.orEmpty(),
                )
            }
            if (page.size < 50) break
        }
        users.ensure(out.mapNotNull { it.responderId })
        return out.sortedBy { it.start }
    }

    suspend fun createOverride(scheduleId: String, responderId: String?, start: Long, end: Long, rotationIds: List<String>): String? {
        val created = api(json, "override") { opsApi.createOverride(cloudId, scheduleId, overrideRequest(responderId, start, end, rotationIds)) }
        refreshQuietly()
        return created.alias
    }

    suspend fun updateOverride(scheduleId: String, alias: String, responderId: String?, start: Long, end: Long, rotationIds: List<String>) {
        api(json, "override") { opsApi.updateOverride(cloudId, scheduleId, alias, overrideRequest(responderId, start, end, rotationIds)) }
        refreshQuietly()
    }

    suspend fun deleteOverride(scheduleId: String, alias: String) {
        api(json, "override") { opsApi.deleteOverride(cloudId, scheduleId, alias) }
        refreshQuietly()
    }

    private fun overrideRequest(responderId: String?, start: Long, end: Long, rotationIds: List<String>) = OverrideRequest(
        responder = if (responderId == null) OverrideResponderDto("noone") else OverrideResponderDto("user", responderId),
        startDate = formatIso(start),
        endDate = formatIso(end),
        rotationIds = rotationIds.ifEmpty { null },
    )

    private suspend fun refreshQuietly() {
        runCatching { refresh() }
    }

    suspend fun myShifts(now: Long = System.currentTimeMillis()): List<OnCallPeriodEntity> {
        refresh()
        return cachedShifts(now)
    }

    suspend fun cachedShifts(now: Long = System.currentTimeMillis()): List<OnCallPeriodEntity> {
        val me = sessionHolder.require().accountId
        val until = horizonEnd(now, settings.current().horizonMonths)
        return scheduleDao.periods().filter { me in it.responderIds && it.end > now && it.start < until }
    }

    private suspend fun fetchSchedules(): List<ScheduleDto> {
        val out = mutableListOf<ScheduleDto>()
        while (true) {
            val page = api(json) { opsApi.schedules(cloudId, size = 50, offset = out.size) }
            out += page.values
            if (page.values.isEmpty() || page.links?.next == null) return out
        }
    }

    suspend fun routing(): TeamRouting = coroutineScope {
        val routing = async { fetchRouting(sessionHolder.require().teamId) }
        val schedules = async { fetchSchedules() }
        val (rules, escalations) = routing.await()
        users.ensure(escalations.flatMap { e -> e.rules.mapNotNull { r -> r.recipient?.takeIf { it.type == "user" }?.id } })
        TeamRouting(rules.sortedBy { it.order ?: Int.MAX_VALUE }, escalations, schedules.await().associate { it.id to (it.name ?: it.id) })
    }

    private suspend fun fetchRouting(teamId: String): Pair<List<RoutingRuleDto>, List<EscalationDto>> = coroutineScope {
        val rules = async { fetchPaged { offset -> json.decodeRoutingRules(opsApi.routingRules(cloudId, teamId, offset = offset)) } }
        val escalations = async { fetchPaged { offset -> json.decodeEscalations(opsApi.escalations(cloudId, teamId, offset = offset)) } }
        rules.await() to escalations.await()
    }

    private suspend fun <T> fetchPaged(page: suspend (offset: Int) -> List<T>): List<T> {
        val out = mutableListOf<T>()
        while (true) {
            val values = api(json) { page(out.size) }
            out += values
            if (values.size < 100) return out
        }
    }

    private fun TimelineDto.toPeriods(scheduleId: String): List<OnCallPeriodEntity> =
        finalTimeline?.rotations.orEmpty().flatMap { rotation ->
            rotation.periods.mapNotNull { p ->
                val start = parseInstant(p.startDate) ?: return@mapNotNull null
                val end = parseInstant(p.endDate) ?: return@mapNotNull null
                val responders = p.flattenedResponders.ifEmpty { listOfNotNull(p.responder) }
                OnCallPeriodEntity(
                    scheduleId = scheduleId,
                    rotationName = rotation.name ?: "",
                    rotationId = rotation.id,
                    start = start,
                    end = end,
                    type = p.type ?: "base",
                    responderIds = responders.filter { it.type == "user" }.mapNotNull { it.id },
                )
            }
        }
}

fun isOnCall(
    accountId: String,
    schedules: List<ScheduleEntity>,
    periods: List<OnCallPeriodEntity>,
    now: Long = System.currentTimeMillis(),
): Boolean = duty(accountId, schedules, periods, now).onCall

// The on-calls endpoint reflects live overrides; the timeline is the offline fallback and errs on the side of notifying.
fun duty(
    accountId: String,
    schedules: List<ScheduleEntity>,
    periods: List<OnCallPeriodEntity>,
    now: Long = System.currentTimeMillis(),
): Duty {
    val byId = periods.groupBy { it.scheduleId }
    val active = schedules.filter { s -> accountId in s.onCallIds || byId[s.id].orEmpty().currentShift(accountId, now) != null }
    val unknown = periods.filter { p -> schedules.none { it.id == p.scheduleId } }.currentShift(accountId, now) != null
    val (primary, escalated) = active.mapNotNull { it.escalation }.partition { it.primary }
    return Duty(primary = primary.isNotEmpty() || unknown, escalations = escalated)
}

fun List<OnCallPeriodEntity>.currentShift(accountId: String, now: Long = System.currentTimeMillis()): OnCallPeriodEntity? =
    firstOrNull { accountId in it.responderIds && it.start <= now && now < it.end }

fun List<OnCallPeriodEntity>.nextShift(accountId: String, now: Long = System.currentTimeMillis()): OnCallPeriodEntity? =
    filter { accountId in it.responderIds && it.start > now }.minByOrNull { it.start }

fun List<OnCallPeriodEntity>.nextBoundary(accountId: String, now: Long = System.currentTimeMillis()): Long? =
    filter { accountId in it.responderIds }
        .flatMap { listOf(it.start, it.end) }
        .filter { it > now }
        .minOrNull()

fun mergeShifts(periods: List<OnCallPeriodEntity>): List<OnCallPeriodEntity> =
    periods.groupBy { it.scheduleId }.values.flatMap { list ->
        list.sortedBy { it.start }.fold(mutableListOf<OnCallPeriodEntity>()) { acc, p ->
            val last = acc.lastOrNull()
            if (last != null && p.start <= last.end) {
                acc[acc.lastIndex] = last.copy(
                    end = maxOf(last.end, p.end),
                    type = if (last.type == "base") p.type else last.type,
                )
            } else {
                acc += p
            }
            acc
        }
    }.sortedBy { it.start }

fun horizonEnd(now: Long, months: Int, zone: ZoneId = ZoneId.systemDefault()): Long =
    Instant.ofEpochMilli(now).atZone(zone).plusMonths(months.toLong()).toInstant().toEpochMilli()
