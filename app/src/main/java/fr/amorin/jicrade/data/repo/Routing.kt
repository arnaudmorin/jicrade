package fr.amorin.jicrade.data.repo

import fr.amorin.jicrade.data.remote.dto.EscalationDto
import fr.amorin.jicrade.data.remote.dto.EscalationRuleDto
import fr.amorin.jicrade.data.remote.dto.RoutingRuleDto
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

/** How a schedule's on-call user is reached: [delayMinutes] after alert creation, 0 meaning first level. */
data class Escalation(val delayMinutes: Int, val untilClosed: Boolean = false) {
    val primary: Boolean get() = delayMinutes == 0
}

const val NOT_ROUTED = -1

/** Null [routing] means unknown: the schedule stays primary so a failed fetch never silences alerts. */
fun routedEscalation(routing: Map<String, Escalation>?, scheduleId: String): Escalation? =
    if (routing == null) Escalation(0) else routing[scheduleId]

private val earliest = compareBy<Escalation> { it.delayMinutes }.thenBy { !it.untilClosed }

fun scheduleEscalations(rules: List<RoutingRuleDto>, escalations: List<EscalationDto>): Map<String, Escalation> {
    val byId = escalations.filter { it.enabled }.associateBy { it.id }
    val out = mutableMapOf<String, Escalation>()
    fun put(scheduleId: String, e: Escalation) {
        out.merge(scheduleId, e) { a, b -> minOf(a, b, earliest) }
    }
    rules.forEach { rule ->
        val target = rule.notify?.id ?: return@forEach
        when (rule.notify.type) {
            "schedule" -> put(target, Escalation(0))
            "escalation" -> {
                val steps = byId[target]?.rules.orEmpty()
                val first = steps.minOfOrNull { it.delayMinutes() } ?: 0
                steps.filter { it.recipient?.type == "schedule" && (it.notifyType ?: "default") == "default" }.forEach { step ->
                    val id = step.recipient?.id ?: return@forEach
                    val delay = step.delayMinutes()
                    put(id, if (delay <= first) Escalation(0) else Escalation(delay, step.condition == "if-not-closed"))
                }
            }
        }
    }
    return out
}

// The spec says minutes; the Opsgenie-era shape {timeAmount, timeUnit} may still come back.
internal fun EscalationRuleDto.delayMinutes(): Int = when (val d = delay) {
    is JsonPrimitive -> d.longOrNull?.toInt() ?: 0
    is JsonObject -> {
        val amount = (d["timeAmount"] as? JsonPrimitive)?.longOrNull ?: 0
        when ((d["timeUnit"] as? JsonPrimitive)?.content) {
            "hours" -> amount * 60
            "days" -> amount * 1440
            else -> amount
        }.toInt()
    }
    else -> 0
}
