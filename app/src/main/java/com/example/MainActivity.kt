package com.example

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.*
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {

    private val database by lazy { JournalDatabase.getDatabase(this) }
    private val repository by lazy { JournalRepository(database.journalDao()) }
    private val viewModel: JournalViewModel by viewModels { JournalViewModelFactory(repository) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Scaffold(
                    modifier = Modifier.fillMaxSize()
                ) { innerPadding ->
                    JournalAppScreen(
                        viewModel = viewModel,
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}

@Composable
fun JournalAppScreen(
    viewModel: JournalViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val entries by viewModel.uiEntries.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategoryFilter.collectAsStateWithLifecycle()
    val isEditing by viewModel.isEditing.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()

    var showDeleteConfirmDialog by remember { mutableStateOf<JournalEntry?>(null) }

    // Toast notifications for export state
    LaunchedEffect(exportState) {
        when (exportState) {
            is ExportState.Success -> {
                Toast.makeText(context, "Journal exported successfully!", Toast.LENGTH_SHORT).show()
                viewModel.resetExportState()
            }
            is ExportState.Error -> {
                Toast.makeText(context, "Export error: ${(exportState as ExportState.Error).message}", Toast.LENGTH_LONG).show()
                viewModel.resetExportState()
            }
            else -> {}
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Elegant Header Bar
            JournalHeader(
                onExportClick = {
                    viewModel.exportPdf(context) { uri ->
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/pdf"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Your Journal PDF"))
                    }
                },
                isExporting = exportState is ExportState.Loading
            )

            // Search Bar & Filters
            JournalFilters(
                searchQuery = searchQuery,
                onSearchQueryChange = { viewModel.searchQuery.value = it },
                categories = categories,
                selectedCategory = selectedCategory,
                onCategorySelect = { viewModel.selectedCategoryFilter.value = it }
            )

            // Main Logs Timeline / Feed
            if (entries.isEmpty()) {
                EmptyState(
                    hasFilters = searchQuery.isNotEmpty() || selectedCategory != "All",
                    onClearFilters = {
                        viewModel.searchQuery.value = ""
                        viewModel.selectedCategoryFilter.value = "All"
                    },
                    onAddClick = { viewModel.startNewEntry() }
                )
            } else {
                JournalTimeline(
                    entries = entries,
                    onEditClick = { viewModel.startEditEntry(it) },
                    onDeleteClick = { showDeleteConfirmDialog = it }
                )
            }
        }

        // Floating Action Button to Add Logs
        FloatingActionButton(
            onClick = { viewModel.startNewEntry() },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(24.dp)
                .testTag("add_entry_fab")
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "Create Journal Entry",
                modifier = Modifier.size(28.dp)
            )
        }

        // Custom Overlay/Dialog Editor for Adding/Editing entries
        if (isEditing) {
            JournalEditorOverlay(viewModel = viewModel)
        }

        // Delete Confirmation Dialog
        if (showDeleteConfirmDialog != null) {
            val entryToDelete = showDeleteConfirmDialog!!
            AlertDialog(
                onDismissRequest = { showDeleteConfirmDialog = null },
                title = { Text("Delete Log Entry?", style = MaterialTheme.typography.titleLarge) },
                text = { Text("Are you sure you want to permanently delete this log from your journal? This cannot be undone.") },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.deleteEntry(entryToDelete)
                            showDeleteConfirmDialog = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("Delete", color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirmDialog = null }) {
                        Text("Cancel")
                    }
                },
                properties = DialogProperties(usePlatformDefaultWidth = true)
            )
        }
    }
}

@Composable
fun JournalHeader(
    onExportClick: () -> Unit,
    isExporting: Boolean
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Structured",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    letterSpacing = 2.sp
                )
                Text(
                    text = "Journal",
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 28.sp),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Export PDF Button
            Button(
                onClick = onExportClick,
                enabled = !isExporting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier.testTag("export_pdf_button")
            ) {
                if (isExporting) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier
                            .size(18.dp)
                            .padding(end = 8.dp)
                    )
                    Text("Exporting...", style = MaterialTheme.typography.labelLarge)
                } else {
                    Icon(
                        imageVector = Icons.Default.PictureAsPdf,
                        contentDescription = null,
                        modifier = Modifier
                            .size(18.dp)
                            .padding(end = 6.dp)
                    )
                    Text("Export PDF", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
fun JournalFilters(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    categories: List<String>,
    selectedCategory: String,
    onCategorySelect: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, start = 16.dp, end = 16.dp)
    ) {
        // Search Input
        TextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = { Text("Search logs, recipes, or thoughts...", style = MaterialTheme.typography.bodyMedium) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear search")
                    }
                }
            },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                disabledContainerColor = MaterialTheme.colorScheme.surface,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent
            ),
            shape = RoundedCornerShape(14.dp),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("search_input")
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Horizontal Category Filter Row
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 4.dp)
        ) {
            items(categories) { category ->
                val isSelected = category == selectedCategory
                val badgeColor = getCategoryColor(category)
                
                FilterChip(
                    selected = isSelected,
                    onClick = { onCategorySelect(category) },
                    label = { 
                        Text(
                            text = category,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = badgeColor.copy(alpha = 0.15f),
                        selectedLabelColor = badgeColor,
                        selectedLeadingIconColor = badgeColor,
                        containerColor = MaterialTheme.colorScheme.surface,
                        labelColor = MaterialTheme.colorScheme.secondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        borderColor = if (isSelected) badgeColor else MaterialTheme.colorScheme.secondary.copy(alpha = 0.15f),
                        selectedBorderColor = badgeColor,
                        selectedBorderWidth = 1.5.dp,
                        enabled = true,
                        selected = isSelected
                    ),
                    shape = RoundedCornerShape(10.dp)
                )
            }
        }
    }
}

@Composable
fun JournalTimeline(
    entries: List<JournalEntry>,
    onEditClick: (JournalEntry) -> Unit,
    onDeleteClick: (JournalEntry) -> Unit
) {
    // Group logs by month-year. Note: entries are already sorted descending (newest first)
    val grouped = remember(entries) {
        entries.groupBy { it.getFormattedMonthYear() }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 100.dp, top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        grouped.forEach { (monthYear, monthEntries) ->
            // Centered elegant Month-Year title header
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Divider(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 16.dp)
                        )
                        Text(
                            text = monthYear,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("month_header_${monthYear.replace(" ", "_")}")
                        )
                        Divider(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 16.dp)
                        )
                    }
                }
            }

            // Entries in this month
            items(monthEntries) { entry ->
                // Calculate chronological index of this item inside its month.
                // Since 'monthEntries' is sorted DESC (newest first), the sequential index (oldest first)
                // of item at index 'i' is exactly (totalSize - i).
                val descIndex = monthEntries.indexOf(entry)
                val dayIndex = if (descIndex != -1) monthEntries.size - descIndex else 1
                
                JournalEntryCard(
                    entry = entry,
                    dayIndex = dayIndex,
                    onEditClick = { onEditClick(entry) },
                    onDeleteClick = { onDeleteClick(entry) }
                )
            }
        }
    }
}

@Composable
fun JournalEntryCard(
    entry: JournalEntry,
    dayIndex: Int,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val categoryColor = getCategoryColor(entry.category)
    val categoryIcon = getCategoryIcon(entry.category)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.08f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEditClick)
            .testTag("entry_card_${entry.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            // Header Row (Left-aligned, bolded Day header and actions)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Day 01 (07/04/2026 - 7AM) (this is bolded)
                Text(
                    text = entry.getFormattedHeader(dayIndex),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    ),
                    modifier = Modifier.weight(1f)
                )

                // Small Row with quick Edit/Delete actions
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onEditClick,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit entry",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete entry",
                            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Category badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(categoryColor.copy(alpha = 0.1f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = categoryIcon,
                    contentDescription = null,
                    tint = categoryColor,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = entry.category,
                    style = MaterialTheme.typography.labelSmall,
                    color = categoryColor,
                    fontSize = 10.sp
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Body content of the journal entry
            Text(
                text = entry.content,
                style = MaterialTheme.typography.bodyLarge.copy(
                    lineHeight = 22.sp,
                    fontSize = 15.sp
                ),
                color = MaterialTheme.colorScheme.onBackground
            )
        }
    }
}

@Composable
fun JournalEditorOverlay(
    viewModel: JournalViewModel
) {
    val context = LocalContext.current
    val content by viewModel.activeContent.collectAsStateWithLifecycle()
    val category by viewModel.activeCategory.collectAsStateWithLifecycle()
    val timestamp by viewModel.activeTimestamp.collectAsStateWithLifecycle()
    val isEditMode = viewModel.activeEntryId.collectAsStateWithLifecycle().value != null

    val calendar = remember(timestamp) { Calendar.getInstance().apply { timeInMillis = timestamp } }
    
    // Human-readable selected date and time
    val formattedSelectedDateTime = remember(timestamp) {
        val sdf = SimpleDateFormat("MMMM d, yyyy 'at' h:mm a", Locale.US)
        sdf.format(Date(timestamp))
    }

    // Set up Date Picker dialog linked to Time Picker Dialog
    val showDatePicker = {
        val datePicker = DatePickerDialog(
            context,
            { _, selectedYear, selectedMonth, selectedDay ->
                val timePicker = TimePickerDialog(
                    context,
                    { _, selectedHour, selectedMinute ->
                        viewModel.updateActiveTimestamp(
                            selectedYear, selectedMonth, selectedDay, selectedHour, selectedMinute
                        )
                    },
                    calendar.get(Calendar.HOUR_OF_DAY),
                    calendar.get(Calendar.MINUTE),
                    false
                )
                timePicker.show()
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        )
        datePicker.show()
    }

    Dialog(
        onDismissRequest = { viewModel.cancelEditing() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Card(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 40.dp) // Generous top bleed margin
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
            ) {
                // Top control row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { viewModel.cancelEditing() }) {
                        Text("Cancel", style = MaterialTheme.typography.labelLarge)
                    }
                    Text(
                        text = if (isEditMode) "Edit Entry" else "New Entry",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Button(
                        onClick = { viewModel.saveEntry() },
                        enabled = content.trim().isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("save_entry_button")
                    ) {
                        Text("Save", style = MaterialTheme.typography.labelLarge)
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Date Picker trigger button
                Card(
                    onClick = showDatePicker,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.background),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("date_picker_button")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Event,
                            contentDescription = "Select Date and Time",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Logged Date & Time",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = formattedSelectedDateTime,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Category selector
                Text(
                    text = "Category / Tag",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(bottom = 6.dp)
                )

                var customCategorySelected by remember { mutableStateOf(false) }
                val standardCategories = listOf("General", "Daily Log", "Recipe", "Philosophy", "Ideas")

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(standardCategories) { cat ->
                        val isSel = category == cat && !customCategorySelected
                        val badgeColor = getCategoryColor(cat)

                        FilterChip(
                            selected = isSel,
                            onClick = { 
                                viewModel.activeCategory.value = cat
                                customCategorySelected = false
                            },
                            label = { Text(cat) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = badgeColor.copy(alpha = 0.15f),
                                selectedLabelColor = badgeColor,
                                containerColor = MaterialTheme.colorScheme.background
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                borderColor = if (isSel) badgeColor else MaterialTheme.colorScheme.secondary.copy(alpha = 0.1f),
                                selectedBorderColor = badgeColor,
                                selectedBorderWidth = 1.5.dp,
                                enabled = true,
                                selected = isSel
                            )
                        )
                    }
                    
                    item {
                        val isCustomSelected = customCategorySelected || !standardCategories.contains(category)
                        FilterChip(
                            selected = isCustomSelected,
                            onClick = { 
                                customCategorySelected = true
                                if (standardCategories.contains(category)) {
                                    viewModel.activeCategory.value = ""
                                }
                            },
                            label = { Text("Custom...") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                                containerColor = MaterialTheme.colorScheme.background
                            )
                        )
                    }
                }

                // If Custom is selected, show an editable text field for category
                if (customCategorySelected || !standardCategories.contains(category)) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = category,
                        onValueChange = { viewModel.activeCategory.value = it },
                        placeholder = { Text("e.g. Travel, Fitness, Work") },
                        label = { Text("Custom Category Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_category_input")
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Large Main Text Field
                Text(
                    text = "What is on your mind?",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                
                TextField(
                    value = content,
                    onValueChange = { viewModel.activeContent.value = it },
                    placeholder = { 
                        Text(
                            text = "Write your thoughts, recipes, logs, or philosophy here... It will automatically format and group chronologically under Day sequence when exported to PDF.",
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f)
                        ) 
                    },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.background,
                        unfocusedContainerColor = MaterialTheme.colorScheme.background,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("editor_text_input")
                )
            }
        }
    }
}

@Composable
fun EmptyState(
    hasFilters: Boolean,
    onClearFilters: () -> Unit,
    onAddClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = if (hasFilters) Icons.Outlined.SearchOff else Icons.Outlined.Create,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                modifier = Modifier.size(72.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = if (hasFilters) "No Matching Logs" else "Your Journal is Empty",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = if (hasFilters) 
                    "No journal entries matched your search query or selected category filter." 
                    else "Log your thoughts, recipes, recipes, philosophy or daily activities. The app handles the structuring so you can export a beautifully formatted PDF book with 1 tap.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            Spacer(modifier = Modifier.height(24.dp))

            if (hasFilters) {
                OutlinedButton(
                    onClick = onClearFilters,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Clear Filters")
                }
            } else {
                Button(
                    onClick = onAddClick,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Write First Log")
                }
            }
        }
    }
}

// Utility maps to bind category styles beautifully
fun getCategoryColor(category: String): Color {
    return when (category.trim().lowercase(Locale.US)) {
        "daily log" -> CatDaily
        "recipe" -> CatRecipe
        "philosophy" -> CatPhilosophy
        "ideas" -> CatIdeas
        "general" -> CatGeneral
        "all" -> WarmEspresso
        else -> CatGeneral
    }
}

fun getCategoryIcon(category: String): ImageVector {
    return when (category.trim().lowercase(Locale.US)) {
        "daily log" -> Icons.Default.Today
        "recipe" -> Icons.Default.Restaurant
        "philosophy" -> Icons.Default.AutoAwesome
        "ideas" -> Icons.Default.Lightbulb
        "general" -> Icons.Default.Notes
        else -> Icons.Default.Tag
    }
}
