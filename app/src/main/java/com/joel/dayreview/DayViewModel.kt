package com.joel.dayreview

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.joel.dayreview.data.DayRepository
import com.joel.dayreview.data.DaySummary
import com.joel.dayreview.data.SummaryComposer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate

data class UiState(
    val loading: Boolean = true,
    val date: LocalDate = LocalDate.now(),
    val day: DaySummary? = null,
    val headline: String = "",
    val paragraph: String = "",
    val healthConnectInstalled: Boolean = true,
    val healthGranted: Boolean = false,
    val calendarGranted: Boolean = false,
    val usageGranted: Boolean = false,
)

class DayViewModel(app: Application) : AndroidViewModel(app) {

    private val repository = DayRepository(app)
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    val healthPermissions get() = com.joel.dayreview.data.HealthRepository.PERMISSIONS

    fun refresh(date: LocalDate = _state.value.date) {
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, date = date)
            val day = repository.load(date)
            _state.value = UiState(
                loading = false,
                date = date,
                day = day,
                headline = SummaryComposer.headline(day),
                paragraph = SummaryComposer.compose(day),
                healthConnectInstalled = repository.health.available,
                healthGranted = day.health.granted,
                calendarGranted = day.calendar.granted,
                usageGranted = day.usage.granted,
            )
        }
    }

    fun shiftDay(days: Long) = refresh(_state.value.date.plusDays(days))
}
