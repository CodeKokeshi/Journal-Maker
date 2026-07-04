package com.example.data

import kotlinx.coroutines.flow.Flow

class JournalRepository(private val journalDao: JournalDao) {
    val allEntriesDesc: Flow<List<JournalEntry>> = journalDao.getAllEntriesDesc()
    val allEntriesAsc: Flow<List<JournalEntry>> = journalDao.getAllEntriesAsc()

    suspend fun getEntryById(id: Int): JournalEntry? {
        return journalDao.getEntryById(id)
    }

    suspend fun insert(entry: JournalEntry): Long {
        return journalDao.insertEntry(entry)
    }

    suspend fun update(entry: JournalEntry) {
        journalDao.updateEntry(entry)
    }

    suspend fun delete(entry: JournalEntry) {
        journalDao.deleteEntry(entry)
    }

    suspend fun deleteAll() {
        journalDao.deleteAllEntries()
    }
}
