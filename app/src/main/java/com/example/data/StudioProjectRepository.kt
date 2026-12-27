package com.example.data

import kotlinx.coroutines.flow.Flow

class StudioProjectRepository(private val dao: StudioProjectDao) {
    val allProjects: Flow<List<StudioProjectEntity>> = dao.observeAll()

    suspend fun saveProject(entity: StudioProjectEntity): Long = dao.upsert(entity)

    suspend fun getProject(id: Long): StudioProjectEntity? = dao.getById(id)

    suspend fun deleteProject(id: Long) = dao.deleteById(id)
}
