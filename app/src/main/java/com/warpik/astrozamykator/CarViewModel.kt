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

    /** Filtered history for the list, each event with its partner (no per-card DB queries). */
    val rows: StateFlow<List<EventRow>> = combine(
        carEventDao.getAllEvents(), _filterType, _filterStartDate, _filterEndDate
    ) { events, type, start, end ->
        EventRow.build(events, EventFilter.apply(events, type, start, end))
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

    fun deleteEvent(event: CarEvent) {
        viewModelScope.launch {
            // Clears the partner's link and deletes the event in one transaction.
            carEventDao.deleteAndUnlink(event.id)
        }
    }

    // --- Backup / restore ---

    /** Short messages for the UI (shown in a snackbar); translated by the UI. */
    private val _messages = Channel<UiMessage>(Channel.BUFFERED)
    val messages: Flow<UiMessage> = _messages.receiveAsFlow()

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
                _messages.send(UiMessage.Count(R.plurals.message_exported, events.size))
            } catch (e: Exception) {
                _messages.send(UiMessage.Text(R.string.message_export_failed))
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
            } catch (e: EventBackup.InvalidBackupException) {
                _messages.send(UiMessage.from(e))
            } catch (e: Exception) {
                _messages.send(UiMessage.Text(R.string.message_import_failed))
            }
        }
    }

    fun confirmImport() {
        val events = _pendingImport.value ?: return
        _pendingImport.value = null
        viewModelScope.launch {
            try {
                carEventDao.replaceAll(events)
                _messages.send(UiMessage.Count(R.plurals.message_restored, events.size))
            } catch (e: Exception) {
                _messages.send(UiMessage.Text(R.string.message_restore_failed))
            }
        }
    }

    fun cancelImport() {
        _pendingImport.value = null
    }
}
