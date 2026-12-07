package com.warpik.astrozamykator

import com.warpik.astrozamykator.data.CarEvent

/** Filtering of the history list (type / anomalies + date range). */
object EventFilter {
    const val LOCK = "LOCK"
    const val UNLOCK = "UNLOCK"

    /**
     * Anomalies only: UNLOCK events where the car was not confirmed locked. An UNLOCK with no
     * answer (`wasLocked == null`, old entries) also counts, because "found locked" was not recorded.
     */
    const val SELF_UNLOCKED = "SELF_UNLOCKED"

    fun isAnomaly(event: CarEvent): Boolean = event.type == UNLOCK && event.wasLocked != true

    fun apply(events: List<CarEvent>, type: String?, start: Long?, end: Long?): List<CarEvent> =
        events.filter { event ->
            val typeOk = when (type) {
                null -> true
                SELF_UNLOCKED -> isAnomaly(event)
                else -> event.type == type
            }
            typeOk &&
                (start == null || event.timestamp >= start) &&
                (end == null || event.timestamp <= end)
        }
}
