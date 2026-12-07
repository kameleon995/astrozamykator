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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: CarViewModel) {
    val rows by viewModel.rows.collectAsState()
    var showUnlockDialog by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }

    val filterType by viewModel.filterType.collectAsState()
    val filterStart by viewModel.filterStartDate.collectAsState()
    val filterEnd by viewModel.filterEndDate.collectAsState()
    val pendingImport by viewModel.pendingImport.collectAsState()

    val context = LocalContext.current
    val resources = LocalResources.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showMenu by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    // When a new event lands at the top of the list (or the top changes after a filter,
    // delete or import), scroll up so it is visible. Without this, LazyColumn keeps its
    // position anchored to the previously first item and the new event stays off-screen.
    val topEventId = rows.firstOrNull()?.event?.id
    LaunchedEffect(topEventId) {
        if (topEventId != null) listState.animateScrollToItem(0)
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it.resolve(resources)) }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let { viewModel.exportHistory(it, context.contentResolver) } }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.readBackup(it, context.contentResolver) } }

    val backupFileName = stringResource(R.string.backup_file_name, backupDateStamp())

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.main_title)) },
                actions = {
                    IconButton(onClick = { showFilterSheet = true }) {
                        Icon(
                            Icons.Default.FilterList,
                            contentDescription = stringResource(R.string.action_filter),
                            tint = if (filterType != null || filterStart != null || filterEnd != null) MaterialTheme.colorScheme.primary else Color.Gray
                        )
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.action_more_options))
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_export_history)) },
                                leadingIcon = { Icon(Icons.Default.Upload, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    exportLauncher.launch(backupFileName)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_import_history)) },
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
                stringResource(R.string.history_title),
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
                items(rows, key = { it.event.id }) { row ->
                    EventItemLinked(
                        row = row,
                        onDelete = { viewModel.deleteEvent(row.event) }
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
            title = { Text(stringResource(R.string.restore_title)) },
            text = {
                Text(pluralStringResource(R.plurals.restore_message, imported.size, imported.size))
            },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmImport() }) { Text(stringResource(R.string.action_restore), color = Color.Red) }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.cancelImport() }) { Text(stringResource(R.string.action_cancel)) }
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
                Text(stringResource(R.string.button_lock), fontSize = 18.sp)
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
                Text(stringResource(R.string.button_unlock), fontSize = 18.sp)
            }
        }
    }
}

@Composable
fun EventItemLinked(row: EventRow, onDelete: () -> Unit) {
    val event = row.event
    val linkedEvent = row.partner
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val isLock = event.type == EventFilter.LOCK
    val isSelfUnlocked = EventFilter.isAnomaly(event)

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
                    text = stringResource(if (isLock) R.string.event_type_lock else R.string.event_type_unlock),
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
                        contentDescription = stringResource(R.string.action_delete),
                        tint = Color.Gray.copy(alpha = 0.6f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            if (event.type == EventFilter.UNLOCK) {
                Text(
                    // No answer recorded (old entries) counts as self-unlocked, same as in the filter.
                    text = stringResource(if (isSelfUnlocked) R.string.event_self_unlocked else R.string.event_found_locked),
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
                            text = stringResource(
                                if (isLock) R.string.event_unlocked_at else R.string.event_locked_at,
                                linkedEvent?.let { formatTimestamp(it.timestamp) }
                                    ?: stringResource(R.string.event_partner_missing)
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Black.copy(alpha = 0.7f)
                        )
                    }
                }
            } else if (isLock) {
                Text(
                    stringResource(R.string.event_still_locked),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Black.copy(alpha = 0.6f)
                )
            } else if (event.type == EventFilter.UNLOCK) {
                Text(
                    stringResource(R.string.event_no_preceding_lock),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Black.copy(alpha = 0.6f)
                )
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_message)) },
            confirmButton = {
                TextButton(onClick = {
                    onDelete()
                    showDeleteConfirm = false
                }) { Text(stringResource(R.string.action_delete), color = Color.Red) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(stringResource(R.string.action_cancel)) }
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
            Text(stringResource(R.string.filters_label), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
            if (filterType != null) {
                SuggestionChip(onClick = {}, label = { Text(filterChipLabel(filterType)) }, modifier = Modifier.padding(end = 4.dp))
            }
            if (filterStart != null || filterEnd != null) {
                SuggestionChip(onClick = {}, label = { Text(DateRangeUtils.formatRange(filterStart, filterEnd, labels = rangeLabels())) })
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                stringResource(R.string.filters_clear),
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
        title = { Text(stringResource(R.string.unlock_title)) },
        text = { Text(stringResource(R.string.unlock_question)) },
        confirmButton = {
            Button(
                onClick = { onConfirm(true) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50)),
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
            ) { Text(stringResource(R.string.unlock_still_locked)) }
        },
        dismissButton = {
            OutlinedButton(
                onClick = { onConfirm(false) },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.Red),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.unlock_unlocked_itself))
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
        title = { Text(stringResource(R.string.filter_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.filter_type), style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedType == null,
                        onClick = { selectedType = null },
                        label = { Text(stringResource(R.string.filter_all)) })
                    FilterChip(
                        selected = selectedType == EventFilter.LOCK,
                        onClick = { selectedType = EventFilter.LOCK },
                        label = { Text(stringResource(R.string.filter_lock)) })
                    FilterChip(
                        selected = selectedType == EventFilter.UNLOCK,
                        onClick = { selectedType = EventFilter.UNLOCK },
                        label = { Text(stringResource(R.string.filter_unlock)) })
                    FilterChip(
                        selected = selectedType == EventFilter.SELF_UNLOCKED,
                        onClick = { selectedType = EventFilter.SELF_UNLOCKED },
                        leadingIcon = { Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        label = { Text(stringResource(R.string.filter_self_unlocked_only)) })
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(stringResource(R.string.filter_date_range), style = MaterialTheme.typography.titleSmall)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = start == null && end == null,
                        onClick = { start = null; end = null },
                        label = { Text(stringResource(R.string.filter_any)) })
                    FilterChip(
                        selected = end == null && start == DateRangeUtils.startOfLastDays(7),
                        onClick = { start = DateRangeUtils.startOfLastDays(7); end = null },
                        label = { Text(stringResource(R.string.filter_last_7_days)) })
                    FilterChip(
                        selected = end == null && start == DateRangeUtils.startOfLastDays(30),
                        onClick = { start = DateRangeUtils.startOfLastDays(30); end = null },
                        label = { Text(stringResource(R.string.filter_last_30_days)) })
                }
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (start == null && end == null) stringResource(R.string.filter_choose_dates)
                        else DateRangeUtils.formatRange(start, end, labels = rangeLabels())
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onApply(selectedType, start, end) }) { Text(stringResource(R.string.action_apply)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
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
                ) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        ) {
            DateRangePicker(state = pickerState, modifier = Modifier.weight(1f))
        }
    }
}

/** Short label of the active type filter, shown as a chip above the list. */
@Composable
private fun filterChipLabel(filterType: String): String = when (filterType) {
    EventFilter.SELF_UNLOCKED -> stringResource(R.string.filter_chip_self_unlocked)
    EventFilter.LOCK -> stringResource(R.string.filter_chip_lock)
    EventFilter.UNLOCK -> stringResource(R.string.filter_chip_unlock)
    else -> filterType
}

/** Translated texts for [DateRangeUtils.formatRange]. */
@Composable
private fun rangeLabels(): DateRangeUtils.RangeLabels {
    val resources = LocalResources.current
    val any = stringResource(R.string.range_any)
    return DateRangeUtils.RangeLabels(
        between = { a, b -> resources.getString(R.string.range_between, a, b) },
        from = { resources.getString(R.string.range_from, it) },
        until = { resources.getString(R.string.range_until, it) },
        any = any
    )
}

private val timeThisYear = DateTimeFormatter.ofPattern("HH:mm:ss (MMM dd)")
private val timeOtherYear = DateTimeFormatter.ofPattern("HH:mm:ss (MMM dd, yyyy)")

/** Event time; the year is shown only for events from another year than the current one. */
fun formatTimestamp(timestamp: Long): String {
    val time = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault())
    val formatter = if (time.year == LocalDate.now().year) timeThisYear else timeOtherYear
    // Locale is read on every call, so a language change while the app runs is respected.
    return time.format(formatter.withLocale(Locale.getDefault()))
}

fun backupDateStamp(): String = LocalDate.now().toString() // yyyy-MM-dd
