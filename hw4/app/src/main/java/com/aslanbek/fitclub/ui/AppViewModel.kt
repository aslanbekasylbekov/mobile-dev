package com.aslanbek.fitclub.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.aslanbek.fitclub.data.FitClubRepository
import com.aslanbek.fitclub.model.BookingStatus
import com.aslanbek.fitclub.ui.util.appContainer
import com.aslanbek.fitclub.ui.util.toMessage
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppViewModel(private val repository: FitClubRepository) : ViewModel() {

    private val _messages = Channel<String>(Channel.BUFFERED)

    val notifications: Flow<String> = merge(repository.notifications, _messages.receiveAsFlow())

    val upcomingCount: StateFlow<Int> = repository.club
        .map { club -> club.bookingsOf(club.currentMemberId).count { it.status == BookingStatus.BOOKED } }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val trashCount: StateFlow<Int> = repository.trash
        .map { it.size }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun undoDelete(workoutId: Int) {
        viewModelScope.launch {
            _messages.send(repository.restoreWorkout(workoutId).toMessage())
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { AppViewModel(appContainer().repository) }
        }
    }
}
