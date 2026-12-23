package com.example.data

import kotlinx.coroutines.flow.Flow

class FaceRepository(
    private val faceDao: FaceDao
) {
    val savedFaces: Flow<List<FaceEntity>> = faceDao.observeAllFaces()

    suspend fun getAllFacesSnapshot(): List<FaceEntity> = faceDao.getAllFacesSnapshot()

    suspend fun saveFace(name: String, label: String, embedding: FloatArray): Long {
        return faceDao.insertFace(
            FaceEntity(
                name = name.trim(),
                label = label.trim(),
                embedding = embedding,
                embeddingDimension = embedding.size,
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateFace(id: Long, name: String, label: String) {
        faceDao.updateFaceProfile(id = id, name = name.trim(), label = label.trim())
    }

    suspend fun deleteFace(id: Long) {
        faceDao.deleteFaceById(id)
    }

    suspend fun clearAll() {
        faceDao.deleteAllFaces()
    }
}
