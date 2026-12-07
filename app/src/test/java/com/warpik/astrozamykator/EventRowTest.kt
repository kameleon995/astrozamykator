package com.warpik.astrozamykator

import com.warpik.astrozamykator.data.CarEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EventRowTest {

    private val lock = CarEvent(id = 1, type = "LOCK", timestamp = 100, linkedEventId = 2)
    private val unlock = CarEvent(id = 2, type = "UNLOCK", timestamp = 200, wasLocked = true, linkedEventId = 1)
    private val lonelyLock = CarEvent(id = 3, type = "LOCK", timestamp = 300)

    @Test
    fun partnerIsFound_evenWhenFilteredOut() {
        val rows = EventRow.build(all = listOf(lock, unlock, lonelyLock), visible = listOf(lock))
        assertEquals(listOf(EventRow(lock, unlock)), rows)
    }

    @Test
    fun eventWithoutLink_hasNoPartner() {
        assertNull(EventRow.build(listOf(lonelyLock), listOf(lonelyLock)).single().partner)
    }

    @Test
    fun linkToDeletedEvent_hasNoPartner() {
        val orphan = unlock.copy(linkedEventId = 99)
        assertNull(EventRow.build(listOf(orphan), listOf(orphan)).single().partner)
    }
}
