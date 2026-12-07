package com.warpik.astrozamykator.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
abstract class CarEventDao {
    @Insert
    abstract suspend fun insert(event: CarEvent): Long

    @Insert
    abstract suspend fun insertAll(events: List<CarEvent>)

    @Update
    abstract suspend fun update(event: CarEvent)

    @Delete
    abstract suspend fun delete(event: CarEvent)

    @Query("DELETE FROM car_events")
    abstract suspend fun deleteAll()

    @Query("SELECT * FROM car_events ORDER BY timestamp DESC")
    abstract fun getAllEvents(): Flow<List<CarEvent>>

    /** One-shot snapshot of the whole history, used for export. */
    @Query("SELECT * FROM car_events ORDER BY timestamp ASC")
    abstract suspend fun getAllEventsOnce(): List<CarEvent>

    /**
     * The LOCK a new UNLOCK should be paired with: the newest unlinked LOCK that is newer than
     * the latest UNLOCK. If the car was unlocked after a LOCK, that LOCK is not the right one,
     * so old ("antique") locks are never paired.
     */
    @Query(
        """
        SELECT * FROM car_events
        WHERE type = 'LOCK' AND linkedEventId IS NULL
          AND timestamp > COALESCE((SELECT MAX(timestamp) FROM car_events WHERE type = 'UNLOCK'), -1)
        ORDER BY timestamp DESC LIMIT 1
        """
    )
    abstract suspend fun getLockToPair(): CarEvent?

    /** Inserts an UNLOCK and links it with [getLockToPair] in one transaction. */
    @Transaction
    open suspend fun insertUnlockAndPair(timestamp: Long, wasLocked: Boolean) {
        val lock = getLockToPair()
        val unlockId = insert(
            CarEvent(type = "UNLOCK", timestamp = timestamp, wasLocked = wasLocked, linkedEventId = lock?.id)
        ).toInt()
        if (lock != null) update(lock.copy(linkedEventId = unlockId))
    }

    @Query("SELECT * FROM car_events WHERE id = :id")
    abstract suspend fun getEventById(id: Int): CarEvent?

    @Query("UPDATE car_events SET linkedEventId = NULL WHERE linkedEventId = :id")
    abstract suspend fun unlinkFrom(id: Int)

    @Query("DELETE FROM car_events WHERE id = :id")
    abstract suspend fun deleteById(id: Int)

    /** Deletes an event and clears the partner's link to it, in one transaction. */
    @Transaction
    open suspend fun deleteAndUnlink(id: Int) {
        unlinkFrom(id)
        deleteById(id)
    }

    /**
     * Replaces the whole history with [events] in one transaction.
     * Event ids are kept, so LOCK <-> UNLOCK links stay valid.
     */
    @Transaction
    open suspend fun replaceAll(events: List<CarEvent>) {
        deleteAll()
        insertAll(events)
    }
}
