package com.warpik.astrozamykator

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.warpik.astrozamykator.data.CarEvent
import com.warpik.astrozamykator.data.CarEventDao
import com.warpik.astrozamykator.data.EventBackup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CarViewModel(private val carEventDao: CarEventDao) : ViewModel() {

    private val _filterType = MutableStateFlow<String?>(null)
    val filterType: StateFlow<String?> = _filterType

    private val _filterStartDate = MutableStateFlow<Long?>(null)
    val filterStartDate: StateFlow<Long?> = _filterStartDate

    private val _filterEndDate = MutableStateFlow<Long?>(null)
    val filterEndDate: StateFlow<Long?> = _filterEndDate

    val allEvents: StateFlow<List<CarEvent>> = combine(
        carEventDao.getAllEvents(), _filterType, _filterStartDate, _filterEndDate
    ) { events, type, start, end ->
        EventFilter.apply(events, type, start, end)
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
            carEventDao.insertUnlockAndPair(System.currentTimeMillis(), wasLocked)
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

    // --- Backup / restore ---

    /** Short messages for the UI (shown in a snackbar). */
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    /** Events read from a backup file, waiting for the user to confirm the restore. */
    private val _pendingImport = MutableStateFlow<List<CarEvent>?>(null)
    val pendingImport: StateFlow<List<CarEvent>?> = _pendingImport

    fun exportHistory(uri: Uri, contentResolver: ContentResolver) {
        viewModelScope.launch {
            try {
                val events = carEventDao.getAllEventsOnce()
                val json = EventBackup.toJson(events)
                withContext(Dispatchers.IO) {
                    val stream = contentResolver.openOutputStream(uri, "wt")
                        ?: throw IllegalStateException("Cannot open the file for writing")
                    stream.bufferedWriter().use { it.write(json) }
                }
                _messages.send("Exported ${events.size} events")
            } catch (e: Exception) {
                _messages.send("Export failed: ${e.message}")
            }
        }
    }

    /** Reads a backup file; the restore itself happens after [confirmImport]. */
    fun readBackup(uri: Uri, contentResolver: ContentResolver) {
        viewModelScope.launch {
            try {
                val json = withContext(Dispatchers.IO) {
                    val stream = contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("Cannot open the file")
                    stream.bufferedReader().use { it.readText() }
                }
                _pendingImport.value = EventBackup.fromJson(json)
            } catch (e: Exception) {
                _messages.send("Import failed: ${e.message}")
            }
        }
    }

    fun confirmImport() {
        val events = _pendingImport.value ?: return
        _pendingImport.value = null
        viewModelScope.launch {
            try {
                carEventDao.replaceAll(events)
                _messages.send("Restored ${events.size} events")
            } catch (e: Exception) {
                _messages.send("Import failed: ${e.message}")
            }
        }
    }

    fun cancelImport() {
        _pendingImport.value = null
    }
}
