package com.warpik.astrozamykator.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CarEventDao {
    @Insert
    suspend fun insert(event: CarEvent): Long

    @Update
    suspend fun update(event: CarEvent)

    @Delete
    suspend fun delete(event: CarEvent)

    @Query("SELECT * FROM car_events ORDER BY timestamp DESC")
    fun getAllEvents(): Flow<List<CarEvent>>

    @Query("SELECT * FROM car_events WHERE type = 'LOCK' AND linkedEventId IS NULL ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLastUnlinkedLock(): CarEvent?

    @Query("SELECT * FROM car_events WHERE id = :id")
    suspend fun getEventById(id: Int): CarEvent?
}
