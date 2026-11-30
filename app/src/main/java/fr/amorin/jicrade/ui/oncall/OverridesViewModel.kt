package fr.amorin.jicrade.ui.oncall

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.amorin.jicrade.data.auth.SessionHolder
import fr.amorin.jicrade.data.local.OnCallPeriodEntity
import fr.amorin.jicrade.data.remote.toUserMessage
import fr.amorin.jicrade.data.repo.OnCallRepository
import fr.amorin.jicrade.data.repo.ScheduleOverride
import fr.amorin.jicrade.ui.theme.personColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OverridesState(
    val name: String = "",
    val overrides: List<ScheduleOverride> = emptyList(),
    val loading: Boolean = true,
    val names: Map<String, String> = emptyMap(),
    val accountId: String = "",
    val colors: Map<String, Int> = emptyMap(),
    val schedulePeriods: List<OnCallPeriodEntity> = emptyList(),
    val notice: Notice? = null,
    val error: String? = null,
) {
    val people: OverridePeople
        get() = overridePeople(accountId, schedulePeriods.flatMap { it.responderIds } + overrides.mapNotNull { it.responderId }, names.keys)

    val rotations: List<Rotation>
        get() = scheduleRotations(schedulePeriods)

    fun busy(start: Long, end: Long): Set<String> = busyDuring(schedulePeriods, start, end)
}

@HiltViewModel
class OverridesViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val onCall: OnCallRepository,
    sessionHolder: SessionHolder,
) : ViewModel() {
    private val scheduleId: String = checkNotNull(savedState["id"])
    private val transient = MutableStateFlow(OverridesState())

    val state: StateFlow<OverridesState> = combine(onCall.snapshot(), sessionHolder.session, transient) { snap, session, t ->
        val s = snap.schedules.firstOrNull { it.schedule.id == scheduleId }
        val periods = s?.periods.orEmpty()
        t.copy(
            name = s?.schedule?.name ?: t.name,
            names = snap.names,
            accountId = session?.accountId.orEmpty(),
            schedulePeriods = periods,
            colors = assignColors(periods.flatMap { it.responderIds } + t.overrides.mapNotNull { it.responderId }, personColors.size),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OverridesState())

    init {
        load()
    }

    fun load() {
        transient.update { it.copy(loading = true) }
        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                val list = onCall.overrides(scheduleId).filter { it.end > now }
                transient.update { it.copy(overrides = list, loading = false) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                transient.update { it.copy(loading = false, error = e.toUserMessage()) }
            }
        }
    }

    fun save(draft: OverrideDraft) {
        val who = draft.who
        if (who == Who.Unset) return
        val responder = (who as? Who.User)?.id
        perform {
            val alias = draft.alias
            if (alias == null) onCall.createOverride(scheduleId, responder, draft.start, draft.end, draft.rotationIds)
            else onCall.updateOverride(scheduleId, alias, responder, draft.start, draft.end, draft.rotationIds)
            transient.update { it.copy(notice = Notice("Override saved")) }
        }
    }

    fun remove(o: ScheduleOverride) {
        perform {
            onCall.deleteOverride(scheduleId, o.alias)
            transient.update {
                it.copy(notice = Notice("Override removed") { perform { onCall.createOverride(scheduleId, o.responderId, o.start, o.end, o.rotationIds) } })
            }
        }
    }

    fun clearNotice() = transient.update { it.copy(notice = null) }

    fun clearError() = transient.update { it.copy(error = null) }

    private fun perform(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                transient.update { it.copy(error = e.toUserMessage()) }
            }
            load()
        }
    }
}
