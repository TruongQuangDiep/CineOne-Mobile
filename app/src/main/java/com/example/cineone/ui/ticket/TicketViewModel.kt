package com.example.cineone.ui.ticket

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.cineone.CineOneApp
import com.example.cineone.core.common.Resource
import com.example.cineone.domain.model.Ticket
import com.example.cineone.domain.model.TicketDetail
import com.example.cineone.domain.repository.TicketRepository
import com.example.cineone.domain.usecase.GetTicketsUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

data class TicketUiState(
    val isLoading: Boolean = false,
    val tickets: List<Ticket> = emptyList(),
    val currentTab: String = "UPCOMING",
    val selectedTicketDetail: TicketDetail? = null,
    val errorMessage: String? = null
)

class TicketViewModel(
    private val getTicketsUseCase: GetTicketsUseCase,
    private val ticketRepository: TicketRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(TicketUiState())
    val uiState: StateFlow<TicketUiState> = _uiState.asStateFlow()

    init {
        loadTickets("UPCOMING")
    }

    fun switchTab(tab: String) {
        _uiState.value = _uiState.value.copy(currentTab = tab)
        loadTickets(tab)
    }

    fun loadTickets(tab: String = _uiState.value.currentTab) {
        viewModelScope.launch {
            getTicketsUseCase(tab).collect { resource ->
                when (resource) {
                    is Resource.Loading -> {
                        _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
                    }
                    is Resource.Success -> {
                        val rawTickets = resource.data ?: emptyList()
                        val sortedTickets = if (tab.equals("HISTORY", ignoreCase = true)) {
                            sortHistoryTicketsNewestFirst(rawTickets)
                        } else {
                            rawTickets
                        }
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            tickets = sortedTickets,
                            errorMessage = null
                        )
                    }
                    is Resource.Error -> {
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            errorMessage = resource.message
                        )
                    }
                }
            }
        }
    }

    fun getTicketDetail(ticketId: Long) {
        viewModelScope.launch {
            ticketRepository.getTicketDetail(ticketId).collect { resource ->
                when (resource) {
                    is Resource.Loading -> _uiState.value = _uiState.value.copy(isLoading = true)
                    is Resource.Success -> _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        selectedTicketDetail = resource.data
                    )
                    is Resource.Error -> _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = resource.message
                    )
                }
            }
        }
    }

    private fun sortHistoryTicketsNewestFirst(tickets: List<Ticket>): List<Ticket> {
        return tickets.sortedWith(
            compareByDescending<Ticket> { parseTicketDateTime(it) }
                .thenByDescending { it.ticketId }
        )
    }

    private fun parseTicketDateTime(ticket: Ticket): LocalDateTime {
        val dateStr = ticket.showDate.trim()
        val timeStr = ticket.showTime.trim()
        val parsedDate = listOf(
            DateTimeFormatter.ofPattern("dd/MM/yyyy"),
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("dd-MM-yyyy")
        ).firstNotNullOfOrNull { formatter ->
            runCatching { LocalDate.parse(dateStr, formatter) }.getOrNull()
        } ?: return LocalDateTime.MIN

        val parsedTime = if (timeStr.isBlank()) {
            LocalTime.MIN
        } else {
            listOf(
                DateTimeFormatter.ofPattern("HH:mm"),
                DateTimeFormatter.ofPattern("HH:mm:ss")
            ).firstNotNullOfOrNull { formatter ->
                runCatching { LocalTime.parse(timeStr, formatter) }.getOrNull()
            } ?: LocalTime.MIN
        }

        return LocalDateTime.of(parsedDate, parsedTime)
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = CineOneApp.instance
                TicketViewModel(
                    getTicketsUseCase = app.useCaseModule.getTicketsUseCase,
                    ticketRepository = app.repositoryModule.ticketRepository
                )
            }
        }
    }
}