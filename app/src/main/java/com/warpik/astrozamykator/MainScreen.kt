package com.warpik.astrozamykator

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.warpik.astrozamykator.data.CarEvent
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: CarViewModel) {
    val events by viewModel.allEvents.collectAsState()
    var showUnlockDialog by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }

    val filterType by viewModel.filterType.collectAsState()
    val filterStart by viewModel.filterStartDate.collectAsState()
    val filterEnd by viewModel.filterEndDate.collectAsState()
    val pendingImport by viewModel.pendingImport.collectAsState()

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showMenu by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    // When a new event lands at the top of the list (or the top changes after a filter,
    // delete or import), scroll up so it is visible. Without this, LazyColumn keeps its
    // position anchored to the previously first item and the new event stays off-screen.
    val topEventId = events.firstOrNull()?.id
    LaunchedEffect(topEventId) {
        if (topEventId != null) listState.animateScrollToItem(0)
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let { viewModel.exportHistory(it, context.contentResolver) } }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.readBackup(it, context.contentResolver) } }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Astrozamykator") },
                actions = {
                    IconButton(onClick = { showFilterSheet = true }) {
                        Icon(
                            Icons.Default.FilterList,
                            contentDescription = "Filter",
                            tint = if (filterType != null || filterStart != null || filterEnd != null) MaterialTheme.colorScheme.primary else Color.Gray
                        )
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Export history") },
                                leadingIcon = { Icon(Icons.Default.Upload, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    exportLauncher.launch("astrozamykator-backup-${backupDateStamp()}.json")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Import history") },
                                leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                                }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            MainActionButtons(
                onLockClick = { viewModel.logLock() },
                onUnlockClick = { showUnlockDialog = true }
            )

            Spacer(modifier = Modifier.height(24.dp))

            ActiveFiltersView(
                filterType = filterType,
                filterStart = filterStart,
                filterEnd = filterEnd,
                onClear = {
                    viewModel.setFilterType(null)
                    viewModel.setDateRange(null, null)
                }
            )

            Text(
                "Activity History",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.align(Alignment.Start)
            )
            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(events, key = { it.id }) { event ->
                    EventItemLinked(
                        event = event,
                        viewModel = viewModel,
                        onDelete = { viewModel.deleteEvent(event) }
                    )
                }
            }
        }
    }

    if (showUnlockDialog) {
        UnlockDialog(
            onDismiss = { showUnlockDialog = false },
            onConfirm = { wasLocked ->
                viewModel.logUnlock(wasLocked)
                showUnlockDialog = false
            }
        )
    }

    pendingImport?.let { imported ->
        AlertDialog(
            onDismissRequest = { viewModel.cancelImport() },
            title = { Text("Restore history?") },
            text = {
                Text(
                    "The backup has ${imported.size} events. Restoring replaces the whole current history " +
                        "and cannot be undone. Export the current history first if you want to keep it."
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmImport() }) { Text("Restore", color = Color.Red) }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.cancelImport() }) { Text("Cancel") }
            }
        )
    }

    if (showFilterSheet) {
        FilterDialog(
            currentType = filterType,
            currentStart = filterStart,
            currentEnd = filterEnd,
            onDismiss = { showFilterSheet = false },
            onApply = { type, start, end ->
                viewModel.setFilterType(type)
                viewModel.setDateRange(start, end)
                showFilterSheet = false
            }
        )
    }
}

@Composable
fun MainActionButtons(onLockClick: () -> Unit, onUnlockClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Button(
            onClick = onLockClick,
            modifier = Modifier.weight(1f).height(100.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50)),
            shape = MaterialTheme.shapes.large
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(32.dp))
                Text("LOCK", fontSize = 18.sp)
            }
        }
        Button(
            onClick = onUnlockClick,
            modifier = Modifier.weight(1f).height(100.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2196F3)),
            shape = MaterialTheme.shapes.large
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(32.dp))
                Text("UNLOCK", fontSize = 18.sp)
            }
        }
    }
}

@Composable
fun EventItemLinked(event: CarEvent, viewModel: CarViewModel, onDelete: () -> Unit) {
    var linkedEvent by remember(event.linkedEventId) { mutableStateOf<CarEvent?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(event.linkedEventId) {
        if (event.linkedEventId != null) {
            linkedEvent = viewModel.getEventById(event.linkedEventId)
        }
    }

    val isLock = event.type == "LOCK"
    val isSelfUnlocked = event.type == "UNLOCK" && event.wasLocked == false

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isSelfUnlocked -> Color(0xFFFFEBEE)
                isLock -> Color(0xFFE8F5E9)
                else -> Color(0xFFE3F2FD)
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isLock) Icons.Default.Lock else Icons.Default.LockOpen,
                    contentDescription = null,
                    tint = if (isLock) Color(0xFF2E7D32) else Color(0xFF1565C0),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = event.type,
                    fontWeight = FontWeight.Bold,
                    color = if (isLock) Color(0xFF2E7D32) else Color(0xFF1565C0)
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = formatTimestamp(event.timestamp),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.DarkGray
                )

                IconButton(
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier.size(24.dp).padding(start = 8.dp)
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Delete",
                        tint = Color.Gray.copy(alpha = 0.6f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            if (event.type == "UNLOCK") {
                Text(
                    text = if (event.wasLocked == true) "Found locked" else "SELF-UNLOCKED!",
                    // Same size as the other status lines ("Still locked...", "Locked at ...").
                    // Without an explicit style this used the default bodyLarge (16sp) instead of 12sp.
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isSelfUnlocked) Color.Red else Color.Black.copy(alpha = 0.6f),
                    fontWeight = if (isSelfUnlocked) FontWeight.ExtraBold else FontWeight.Normal
                )
            }

            if (event.linkedEventId != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.05f), MaterialTheme.shapes.small)
                        .padding(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Link,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = Color.Gray
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isLock) "Unlocked at ${linkedEvent?.let { formatTimestamp(it.timestamp) } ?: "..."}"
                                   else "Locked at ${linkedEvent?.let { formatTimestamp(it.timestamp) } ?: "..."}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Black.copy(alpha = 0.7f)
                        )
                    }
                }
            } else if (isLock) {
                Text(
                    "Still locked...",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Black.copy(alpha = 0.6f)
                )
            } else if (event.type == "UNLOCK") {
                Text(
                    "No preceding lock recorded",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Black.copy(alpha = 0.6f)
                )
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Event?") },
            text = { Text("Are you sure you want to remove this log entry?") },
            confirmButton = {
                TextButton(onClick = {
                    onDelete()
                    showDeleteConfirm = false
                }) { Text("Delete", color = Color.Red) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun ActiveFiltersView(filterType: String?, filterStart: Long?, filterEnd: Long?, onClear: () -> Unit) {
    if (filterType != null || filterStart != null || filterEnd != null) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Filters: ", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
            if (filterType != null) {
                SuggestionChip(onClick = {}, label = { Text(EventFilter.label(filterType)) }, modifier = Modifier.padding(end = 4.dp))
            }
            if (filterStart != null || filterEnd != null) {
                SuggestionChip(onClick = {}, label = { Text(DateRangeUtils.formatRange(filterStart, filterEnd)) })
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                "Clear",
                modifier = Modifier.clickable { onClear() },
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
fun UnlockDialog(onDismiss: () -> Unit, onConfirm: (Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Unlock Check") },
        text = { Text("How did you find the car?") },
        confirmButton = {
            Button(
                onClick = { onConfirm(true) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50)),
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
            ) { Text("STILL LOCKED") }
        },
        dismissButton = {
            OutlinedButton(
                onClick = { onConfirm(false) },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.Red),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("UNLOCKED ITSELF!")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterDialog(
    currentType: String?,
    currentStart: Long?,
    currentEnd: Long?,
    onDismiss: () -> Unit,
    onApply: (String?, Long?, Long?) -> Unit
) {
    var selectedType by remember { mutableStateOf(currentType) }
    var start by remember { mutableStateOf(currentStart) }
    var end by remember { mutableStateOf(currentEnd) }
    var showDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Filter Events") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Type", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedType == null,
                        onClick = { selectedType = null },
                        label = { Text("All") })
                    FilterChip(
                        selected = selectedType == "LOCK",
                        onClick = { selectedType = "LOCK" },
                        label = { Text("Lock") })
                    FilterChip(
                        selected = selectedType == "UNLOCK",
                        onClick = { selectedType = "UNLOCK" },
                        label = { Text("Unlock") })
                    FilterChip(
                        selected = selectedType == EventFilter.SELF_UNLOCKED,
                        onClick = { selectedType = EventFilter.SELF_UNLOCKED },
                        leadingIcon = { Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        label = { Text("Self-unlocked only") })
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text("Date range", style = MaterialTheme.typography.titleSmall)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = start == null && end == null,
                        onClick = { start = null; end = null },
                        label = { Text("Any") })
                    FilterChip(
                        selected = end == null && start == DateRangeUtils.startOfLastDays(7),
                        onClick = { start = DateRangeUtils.startOfLastDays(7); end = null },
                        label = { Text("7 days") })
                    FilterChip(
                        selected = end == null && start == DateRangeUtils.startOfLastDays(30),
                        onClick = { start = DateRangeUtils.startOfLastDays(30); end = null },
                        label = { Text("30 days") })
                }
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (start == null && end == null) "Choose dates..." else DateRangeUtils.formatRange(start, end))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onApply(selectedType, start, end) }) { Text("Apply") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showDatePicker) {
        val pickerState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = start?.let { DateRangeUtils.localToPickerDay(it) },
            initialSelectedEndDateMillis = end?.let { DateRangeUtils.localToPickerDay(it) }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    enabled = pickerState.selectedStartDateMillis != null,
                    onClick = {
                        val pickedStart = pickerState.selectedStartDateMillis
                        if (pickedStart != null) {
                            start = DateRangeUtils.pickerDayToLocalStart(pickedStart)
                            // A single picked day means "only that day".
                            end = DateRangeUtils.pickerDayToLocalEnd(pickerState.selectedEndDateMillis ?: pickedStart)
                        }
                        showDatePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DateRangePicker(state = pickerState, modifier = Modifier.weight(1f))
        }
    }
}

fun formatTimestamp(timestamp: Long): String {
    val sdf = SimpleDateFormat("HH:mm:ss (MMM dd)", Locale.getDefault())
    return sdf.format(Date(timestamp))
}

fun backupDateStamp(): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
