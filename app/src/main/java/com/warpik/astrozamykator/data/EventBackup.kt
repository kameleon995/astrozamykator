package com.warpik.astrozamykator.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Converts the event history to and from a JSON backup file.
 *
 * Format (version 1):
 * {
 *   "app": "astrozamykator",
 *   "formatVersion": 1,
 *   "exportedAt": 1765130000000,
 *   "events": [
 *     { "id": 1, "type": "LOCK", "timestamp": 1765120000000, "wasLocked": null, "linkedEventId": 2 },
 *     ...
 *   ]
 * }
 */
object EventBackup {
    const val APP_ID = "astrozamykator"
    const val FORMAT_VERSION = 1
    private val VALID_TYPES = setOf("LOCK", "UNLOCK")

    class InvalidBackupException(message: String, cause: Throwable? = null) : Exception(message, cause)

    fun toJson(events: List<CarEvent>, exportedAt: Long = System.currentTimeMillis()): String {
        val array = JSONArray()
        events.forEach { event ->
            array.put(
                JSONObject()
                    .put("id", event.id)
                    .put("type", event.type)
                    .put("timestamp", event.timestamp)
                    .put("wasLocked", event.wasLocked ?: JSONObject.NULL)
                    .put("linkedEventId", event.linkedEventId ?: JSONObject.NULL)
            )
        }
        return JSONObject()
            .put("app", APP_ID)
            .put("formatVersion", FORMAT_VERSION)
            .put("exportedAt", exportedAt)
            .put("events", array)
            .toString(2)
    }

    /**
     * Parses a backup file. Throws [InvalidBackupException] if the file is not a valid backup.
     * Links that point to events missing from the file are dropped (set to null).
     */
    fun fromJson(json: String): List<CarEvent> {
        try {
            val root = JSONObject(json)
            if (root.optString("app") != APP_ID) {
                throw InvalidBackupException("This file is not an Astrozamykator backup")
            }
            val version = root.optInt("formatVersion", -1)
            if (version != FORMAT_VERSION) {
                throw InvalidBackupException("Unsupported backup version: $version")
            }
            val array = root.getJSONArray("events")
            val events = (0 until array.length()).map { i ->
                val obj = array.getJSONObject(i)
                val type = obj.getString("type")
                if (type !in VALID_TYPES) {
                    throw InvalidBackupException("Unknown event type \"$type\" at position $i")
                }
                CarEvent(
                    id = obj.getInt("id"),
                    type = type,
                    timestamp = obj.getLong("timestamp"),
                    wasLocked = if (obj.isNull("wasLocked")) null else obj.getBoolean("wasLocked"),
                    linkedEventId = if (obj.isNull("linkedEventId")) null else obj.getInt("linkedEventId")
                )
            }
            val ids = events.map { it.id }
            if (ids.size != ids.toSet().size) {
                throw InvalidBackupException("Backup contains duplicate event ids")
            }
            val idSet = ids.toSet()
            return events.map { event ->
                if (event.linkedEventId != null && event.linkedEventId !in idSet) {
                    event.copy(linkedEventId = null)
                } else {
                    event
                }
            }
        } catch (e: JSONException) {
            throw InvalidBackupException("The file is damaged or not a JSON backup", e)
        }
    }
}
