package com.warpik.astrozamykator.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "car_events")
data class CarEvent(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val type: String, // "LOCK" or "UNLOCK"
    val timestamp: Long,
    val wasLocked: Boolean? = null, // Only for UNLOCK
    val linkedEventId: Int? = null // For LOCK, ID of the subsequent UNLOCK. For UNLOCK, ID of the preceding LOCK.
)
