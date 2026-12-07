package com.warpik.astrozamykator.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EventBackupTest {

    private val sample = listOf(
        CarEvent(id = 1, type = "LOCK", timestamp = 1_000L, linkedEventId = 2),
        CarEvent(id = 2, type = "UNLOCK", timestamp = 2_000L, wasLocked = true, linkedEventId = 1),
        CarEvent(id = 3, type = "LOCK", timestamp = 3_000L, linkedEventId = 4),
        CarEvent(id = 4, type = "UNLOCK", timestamp = 4_000L, wasLocked = false, linkedEventId = 3),
        CarEvent(id = 5, type = "LOCK", timestamp = 5_000L)
    )

    @Test
    fun roundTrip_keepsAllEventsIdsAndLinks() {
        val restored = EventBackup.fromJson(EventBackup.toJson(sample))
        assertEquals(sample, restored)
    }

    @Test
    fun emptyHistory_roundTrips() {
        assertEquals(emptyList<CarEvent>(), EventBackup.fromJson(EventBackup.toJson(emptyList())))
    }

    @Test
    fun linkToMissingEvent_isDropped() {
        val json = EventBackup.toJson(listOf(CarEvent(id = 7, type = "UNLOCK", timestamp = 1L, wasLocked = true, linkedEventId = 99)))
        assertNull(EventBackup.fromJson(json).single().linkedEventId)
    }

    @Test
    fun oneSidedOrSameTypeLinks_areDropped() {
        val json = EventBackup.toJson(
            listOf(
                CarEvent(id = 1, type = "LOCK", timestamp = 1L, linkedEventId = 2), // 2 does not link back
                CarEvent(id = 2, type = "UNLOCK", timestamp = 2L, wasLocked = true),
                CarEvent(id = 3, type = "LOCK", timestamp = 3L, linkedEventId = 4), // LOCK <-> LOCK
                CarEvent(id = 4, type = "LOCK", timestamp = 4L, linkedEventId = 3)
            )
        )
        assertEquals(listOf(null, null, null, null), EventBackup.fromJson(json).map { it.linkedEventId })
    }

    @Test(expected = EventBackup.InvalidBackupException::class)
    fun notJson_isRejected() {
        EventBackup.fromJson("this is not json")
    }

    @Test(expected = EventBackup.InvalidBackupException::class)
    fun otherAppsJson_isRejected() {
        EventBackup.fromJson("""{"app":"something-else","formatVersion":1,"events":[]}""")
    }

    @Test(expected = EventBackup.InvalidBackupException::class)
    fun unknownType_isRejected() {
        EventBackup.fromJson(
            """{"app":"astrozamykator","formatVersion":1,"events":[{"id":1,"type":"HONK","timestamp":1,"wasLocked":null,"linkedEventId":null}]}"""
        )
    }

    @Test(expected = EventBackup.InvalidBackupException::class)
    fun duplicateIds_areRejected() {
        EventBackup.fromJson(
            EventBackup.toJson(
                listOf(
                    CarEvent(id = 1, type = "LOCK", timestamp = 1L),
                    CarEvent(id = 1, type = "LOCK", timestamp = 2L)
                )
            )
        )
    }
}
