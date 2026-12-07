package fr.amorin.jicrade.ui.oncall

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.amorin.jicrade.data.auth.SessionHolder
import fr.amorin.jicrade.data.remote.toUserMessage
import fr.amorin.jicrade.data.repo.OnCallRepository
import fr.amorin.jicrade.data.repo.TeamRouting
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RoutingState(
    val teamName: String = "",
    val rules: List<RoutingRuleView>? = null,
    val loading: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class RoutingViewModel @Inject constructor(
    private val onCall: OnCallRepository,
    sessionHolder: SessionHolder,
) : ViewModel() {
    private val routing = MutableStateFlow<TeamRouting?>(null)
    private val transient = MutableStateFlow(RoutingState())

    val state: StateFlow<RoutingState> = combine(onCall.snapshot(), sessionHolder.session, routing, transient) { snap, session, r, t ->
        t.copy(
            teamName = session?.teamName.orEmpty(),
            rules = r?.let { routingViews(it, snap.schedules.map { s -> s.schedule }, snap.names, session?.accountId.orEmpty()) } ?: t.rules,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RoutingState())

    init {
        refresh()
    }

    fun refresh() {
        if (transient.value.loading) return
        transient.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                routing.value = onCall.routing()
                transient.update { it.copy(loading = false) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                transient.update { it.copy(loading = false, rules = it.rules ?: emptyList(), error = e.toUserMessage()) }
            }
        }
    }

    fun clearError() = transient.update { it.copy(error = null) }
}
