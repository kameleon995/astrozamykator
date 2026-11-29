package com.warpik.astrozamykator

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.warpik.astrozamykator.data.CarEvent
import com.warpik.astrozamykator.data.CarEventDao
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class CarViewModel(private val carEventDao: CarEventDao) : ViewModel() {

    private val _filterType = MutableStateFlow<String?>(null)
    val filterType: StateFlow<String?> = _filterType

    private val _filterStartDate = MutableStateFlow<Long?>(null)
    val filterStartDate: StateFlow<Long?> = _filterStartDate

    private val _filterEndDate = MutableStateFlow<Long?>(null)
    val filterEndDate: StateFlow<Long?> = _filterEndDate

    val allEvents: StateFlow<List<CarEvent>> = carEventDao.getAllEvents()
        .combine(_filterType) { events, type ->
            if (type == null) events else events.filter { it.type == type }
        }
        .combine(_filterStartDate) { events, start ->
            if (start == null) events else events.filter { it.timestamp >= start }
        }
        .combine(_filterEndDate) { events, end ->
            if (end == null) events else events.filter { it.timestamp <= end }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun setFilterType(type: String?) {
        _filterType.value = type
    }

    fun setDateRange(start: Long?, end: Long?) {
        _filterStartDate.value = start
        _filterEndDate.value = end
    }

    fun logLock() {
        viewModelScope.launch {
            carEventDao.insert(
                CarEvent(
                    type = "LOCK",
                    timestamp = System.currentTimeMillis()
                )
            )
        }
    }

    fun logUnlock(wasLocked: Boolean) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val lastLock = carEventDao.getLastUnlinkedLock()
            
            val unlockEvent = CarEvent(
                type = "UNLOCK",
                timestamp = now,
                wasLocked = wasLocked,
                linkedEventId = lastLock?.id
            )
            
            val unlockId = carEventDao.insert(unlockEvent).toInt()
            
            if (lastLock != null) {
                carEventDao.update(lastLock.copy(linkedEventId = unlockId))
            }
        }
    }

    suspend fun getEventById(id: Int): CarEvent? {
        return carEventDao.getEventById(id)
    }

    fun deleteEvent(event: CarEvent) {
        viewModelScope.launch {
            // If the event is linked, unlink the partner before deleting
            event.linkedEventId?.let { partnerId ->
                val partner = carEventDao.getEventById(partnerId)
                if (partner != null) {
                    carEventDao.update(partner.copy(linkedEventId = null))
                }
            }
            carEventDao.delete(event)
        }
    }
}
