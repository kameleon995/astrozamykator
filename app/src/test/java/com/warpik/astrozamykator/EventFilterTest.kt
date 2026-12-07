package com.warpik.astrozamykator

import com.warpik.astrozamykator.data.CarEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class EventFilterTest {

    private val lock = CarEvent(id = 1, type = "LOCK", timestamp = 100)
    private val foundLocked = CarEvent(id = 2, type = "UNLOCK", timestamp = 200, wasLocked = true)
    private val selfUnlocked = CarEvent(id = 3, type = "UNLOCK", timestamp = 300, wasLocked = false)
    private val oldUnlockNoInfo = CarEvent(id = 4, type = "UNLOCK", timestamp = 400, wasLocked = null)
    private val all = listOf(lock, foundLocked, selfUnlocked, oldUnlockNoInfo)

    @Test
    fun noFilter_returnsEverything() {
        assertEquals(all, EventFilter.apply(all, null, null, null))
    }

    @Test
    fun selfUnlockedOnly_returnsOnlyAnomalies() {
        assertEquals(listOf(selfUnlocked), EventFilter.apply(all, EventFilter.SELF_UNLOCKED, null, null))
    }

    @Test
    fun typeFilter_matchesType() {
        assertEquals(listOf(lock), EventFilter.apply(all, EventFilter.LOCK, null, null))
        assertEquals(listOf(foundLocked, selfUnlocked, oldUnlockNoInfo), EventFilter.apply(all, EventFilter.UNLOCK, null, null))
    }

    @Test
    fun dateRange_isInclusive_andCombinesWithType() {
        assertEquals(listOf(foundLocked, selfUnlocked), EventFilter.apply(all, null, 200, 300))
        assertEquals(listOf(selfUnlocked), EventFilter.apply(all, EventFilter.SELF_UNLOCKED, 200, 300))
        assertEquals(emptyList<CarEvent>(), EventFilter.apply(all, EventFilter.SELF_UNLOCKED, 301, null))
    }

    @Test
    fun label_isReadable() {
        assertEquals("Self-unlocked", EventFilter.label(EventFilter.SELF_UNLOCKED))
        assertEquals("LOCK", EventFilter.label(EventFilter.LOCK))
    }
}
