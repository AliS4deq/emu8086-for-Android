package com.example.data

import kotlinx.coroutines.flow.Flow

class ProgramRepository(private val dao: ProgramDao) {
    val savedPrograms: Flow<List<SavedProgramEntity>> = dao.observeAllPrograms()

    suspend fun saveProgram(id: Long?, title: String, code: String): Long {
        val entity = SavedProgramEntity(
            id = id ?: 0L,
            title = title.ifBlank { "untitled.asm" },
            code = code,
            updatedAtMillis = System.currentTimeMillis()
        )
        return dao.upsertProgram(entity)
    }

    suspend fun deleteProgram(id: Long) {
        dao.deleteProgramById(id)
    }
}
