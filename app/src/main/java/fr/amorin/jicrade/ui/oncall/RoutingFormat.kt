package fr.amorin.jicrade.ui.oncall

import fr.amorin.jicrade.data.local.ScheduleEntity
import fr.amorin.jicrade.data.remote.dto.EscalationRuleDto
import fr.amorin.jicrade.data.repo.TeamRouting
import fr.amorin.jicrade.data.repo.delayMinutes
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

data class RoutingStepView(val delay: String, val who: String, val condition: String, val mine: Boolean)

data class EscalationView(val name: String, val enabled: Boolean, val steps: List<RoutingStepView>)

data class RoutingRuleView(
    val position: Int,
    val name: String,
    val isDefault: Boolean,
    val criteria: String,
    val time: String,
    val target: String,
    val escalation: EscalationView?,
) {
    val mine: Boolean get() = escalation?.steps?.any { it.mine } == true
}

fun routingViews(routing: TeamRouting, schedules: List<ScheduleEntity>, names: Map<String, String>, me: String): List<RoutingRuleView> {
    val known = schedules.associateBy { it.id }
    fun scheduleName(id: String) = known[id]?.name ?: routing.scheduleNames[id] ?: "schedule …${id.takeLast(6)}"
    val escalations = routing.escalations.associateBy { it.id }
    return routing.rules.mapIndexed { i, rule ->
        val target = rule.notify?.id
        val escalation = if (rule.notify?.type == "escalation") escalations[target] else null
        RoutingRuleView(
            position = i + 1,
            name = rule.name ?: "Rule ${i + 1}",
            isDefault = rule.isDefault,
            criteria = criteriaText(rule.criteria),
            time = timeRestrictionText(rule.timeRestriction, rule.timezone),
            target = when (rule.notify?.type) {
                "schedule" -> "On-call of ${scheduleName(target.orEmpty())}"
                "escalation" -> escalation?.name ?: "Unknown escalation"
                else -> "Nobody"
            },
            escalation = escalation?.let { e ->
                EscalationView(
                    name = e.name ?: "Escalation",
                    enabled = e.enabled,
                    steps = e.rules.sortedBy { it.delayMinutes() }.map { step ->
                        step.toView(me, ::scheduleName, { id -> names[id] ?: "user …${id.takeLast(6)}" }) { id -> me in known[id]?.onCallIds.orEmpty() }
                    },
                )
            },
        )
    }
}

private fun EscalationRuleDto.toView(
    me: String,
    scheduleName: (String) -> String,
    userName: (String) -> String,
    meOnCall: (String) -> Boolean,
): RoutingStepView {
    val id = recipient?.id.orEmpty()
    val notify = notifyType ?: "default"
    val who = when (recipient?.type) {
        "schedule" -> when (notify) {
            "next" -> "Next on-call of ${scheduleName(id)}"
            "previous" -> "Previous on-call of ${scheduleName(id)}"
            else -> "On-call of ${scheduleName(id)}"
        }
        "user" -> if (id == me) "You" else userName(id)
        "team" -> when (notify) {
            "users" -> "Team users"
            "admins" -> "Team admins"
            "all" -> "All team members"
            "random" -> "A random team member"
            else -> "Team on-call"
        }
        else -> "Unknown recipient"
    }
    val delay = delayMinutes()
    return RoutingStepView(
        delay = if (delay == 0) "Now" else if (delay % 60 == 0) "${delay / 60} h" else "$delay min",
        who = who,
        condition = if (condition == "if-not-closed") "if not closed" else "if not acked",
        mine = (recipient?.type == "user" && id == me) || (recipient?.type == "schedule" && notify == "default" && meOnCall(id)),
    )
}

fun criteriaText(criteria: JsonElement?): String {
    val obj = criteria as? JsonObject ?: return "All alerts"
    val conditions = (obj["conditions"] as? JsonArray).orEmpty()
        .filterIsInstance<JsonObject>()
        .sortedBy { it.int("order") ?: 0 }
        .map { conditionText(it) }
    if (obj.str("type") == "match-all" || conditions.isEmpty()) return "All alerts"
    return conditions.joinToString(if (obj.str("type") == "match-any-condition") " OR " else " AND ")
}

private fun conditionText(c: JsonObject): String {
    val key = c.str("key")
    val subject = (c.str("field") ?: "?") + if (key.isNullOrBlank()) "" else "[$key]"
    val operation = (c.str("operation") ?: "").replace('-', ' ')
    val not = if ((c["not"] as? JsonPrimitive)?.booleanOrNull == true) "not " else ""
    return if (operation == "is empty") "$subject ${not}is empty".replace("not is", "is not")
    else "$subject $not$operation \"${c.str("expectedValue").orEmpty()}\""
}

fun timeRestrictionText(restriction: JsonElement?, timezone: String?): String {
    val obj = restriction as? JsonObject ?: return "Any time"
    val text = when (obj.str("type")) {
        "time-of-day" -> (obj["restriction"] as? JsonObject)?.let { "Every day ${hm(it, "start")}–${hm(it, "end")}" }
        "weekday-and-time-of-day" -> (obj["restrictions"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
            .joinToString(", ") { "${day(it.str("startDay"))} ${hm(it, "start")} → ${day(it.str("endDay"))} ${hm(it, "end")}" }
            .ifBlank { null }
        else -> null
    } ?: return "Any time"
    return if (timezone.isNullOrBlank()) text else "$text ($timezone)"
}

private fun hm(o: JsonObject, prefix: String) = "%02d:%02d".format(o.int("${prefix}Hour") ?: 0, o.int("${prefix}Min") ?: 0)

private fun day(name: String?) = name?.take(3)?.replaceFirstChar { it.uppercase() } ?: "?"

private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
