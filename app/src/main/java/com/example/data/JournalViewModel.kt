package com.example.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.utils.JournalPdfExporter
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Date

sealed interface ExportState {
    object Idle : ExportState
    object Loading : ExportState
    data class Success(val uri: Uri) : ExportState
    data class Error(val message: String) : ExportState
}

class JournalViewModel(private val repository: JournalRepository) : ViewModel() {

    // Main entries stream from repository (newest first for the UI)
    private val _allEntries = repository.allEntriesDesc.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    // Filter states
    val searchQuery = MutableStateFlow("")
    val selectedCategoryFilter = MutableStateFlow("All")

    // Filtered entries displayed in the app UI
    val uiEntries: StateFlow<List<JournalEntry>> = combine(
        _allEntries,
        searchQuery,
        selectedCategoryFilter
    ) { entries, query, category ->
        entries.filter { entry ->
            val matchesQuery = query.isEmpty() || entry.content.contains(query, ignoreCase = true)
            val matchesCategory = category == "All" || entry.category == category
            matchesQuery && matchesCategory
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    // List of standard + custom categories
    val categories: StateFlow<List<String>> = _allEntries.map { entries ->
        val defaults = listOf("All", "General", "Daily Log", "Recipe", "Philosophy", "Ideas")
        val customs = entries.map { it.category }.distinct()
        (defaults + customs).distinct()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = listOf("All", "General", "Daily Log", "Recipe", "Philosophy", "Ideas")
    )

    // Edit/Add states
    val isEditing = MutableStateFlow(false)
    val activeEntryId = MutableStateFlow<Int?>(null)
    val activeContent = MutableStateFlow("")
    val activeCategory = MutableStateFlow("General")
    val activeTimestamp = MutableStateFlow(System.currentTimeMillis())

    // PDF Export states
    val exportState = MutableStateFlow<ExportState>(ExportState.Idle)

    fun startNewEntry() {
        activeEntryId.value = null
        activeContent.value = ""
        activeCategory.value = "General"
        activeTimestamp.value = System.currentTimeMillis()
        isEditing.value = true
    }

    fun startEditEntry(entry: JournalEntry) {
        activeEntryId.value = entry.id
        activeContent.value = entry.content
        activeCategory.value = entry.category
        activeTimestamp.value = entry.timestamp
        isEditing.value = true
    }

    fun cancelEditing() {
        isEditing.value = false
        activeEntryId.value = null
        activeContent.value = ""
    }

    fun updateActiveTimestamp(year: Int, month: Int, day: Int, hour: Int, minute: Int) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        activeTimestamp.value = cal.timeInMillis
    }

    fun saveEntry() {
        val content = activeContent.value.trim()
        if (content.isEmpty()) return

        val category = activeCategory.value.trim().ifEmpty { "General" }
        val timestamp = activeTimestamp.value

        viewModelScope.launch {
            val entryId = activeEntryId.value
            if (entryId == null) {
                // New entry
                repository.insert(JournalEntry(content = content, timestamp = timestamp, category = category))
            } else {
                // Update existing
                repository.update(JournalEntry(id = entryId, content = content, timestamp = timestamp, category = category))
            }
            cancelEditing()
        }
    }

    fun deleteEntry(entry: JournalEntry) {
        viewModelScope.launch {
            repository.delete(entry)
        }
    }

    fun resetExportState() {
        exportState.value = ExportState.Idle
    }

    // Export PDF: gathers all logs sorted oldest first, compiles them, writes to cache and provides file share URI
    fun exportPdf(context: Context, onPdfExported: (Uri) -> Unit) {
        exportState.value = ExportState.Loading
        viewModelScope.launch {
            // Retrieve all entries in chronological ascending order (oldest first) as requested
            repository.allEntriesAsc.first().let { entries ->
                if (entries.isEmpty()) {
                    exportState.value = ExportState.Error("No entries found to export.")
                    return@let
                }
                
                try {
                    val pdfFile = JournalPdfExporter.exportToPdf(context, entries)
                    if (pdfFile != null && pdfFile.exists()) {
                        val uri = FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            pdfFile
                        )
                        exportState.value = ExportState.Success(uri)
                        onPdfExported(uri)
                    } else {
                        exportState.value = ExportState.Error("Failed to generate PDF file.")
                    }
                } catch (e: Exception) {
                    exportState.value = ExportState.Error(e.localizedMessage ?: "Unknown error during export.")
                }
            }
        }
    }
}

class JournalViewModelFactory(private val repository: JournalRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(JournalViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return JournalViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
