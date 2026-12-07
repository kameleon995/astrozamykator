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

    /** Why a backup file was rejected; the UI turns this into a translated message. */
    enum class Reason { NOT_OURS, UNSUPPORTED_VERSION, UNKNOWN_TYPE, DUPLICATE_IDS, DAMAGED }

    class InvalidBackupException(
        val reason: Reason,
        message: String,
        /** Extra values for the message: the version, or the type and position. */
        val details: List<Any> = emptyList(),
        cause: Throwable? = null
    ) : Exception(message, cause)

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
     * A link is kept only if it is consistent: the partner exists in the file, is of the other
     * type (LOCK <-> UNLOCK) and links back. Any other link is dropped (set to null).
     */
    fun fromJson(json: String): List<CarEvent> {
        try {
            val root = JSONObject(json)
            if (root.optString("app") != APP_ID) {
                throw InvalidBackupException(Reason.NOT_OURS, "This file is not an Astrozamykator backup")
            }
            val version = root.optInt("formatVersion", -1)
            if (version != FORMAT_VERSION) {
                throw InvalidBackupException(Reason.UNSUPPORTED_VERSION, "Unsupported backup version: $version", listOf(version))
            }
            val array = root.getJSONArray("events")
            val events = (0 until array.length()).map { i ->
                val obj = array.getJSONObject(i)
                val type = obj.getString("type")
                if (type !in VALID_TYPES) {
                    throw InvalidBackupException(Reason.UNKNOWN_TYPE, "Unknown event type \"$type\" at position $i", listOf(type, i))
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
                throw InvalidBackupException(Reason.DUPLICATE_IDS, "Backup contains duplicate event ids")
            }
            val byId = events.associateBy { it.id }
            return events.map { event ->
                val partner = event.linkedEventId?.let(byId::get)
                val consistent = partner != null && partner.type != event.type && partner.linkedEventId == event.id
                if (event.linkedEventId != null && !consistent) event.copy(linkedEventId = null) else event
            }
        } catch (e: JSONException) {
            throw InvalidBackupException(Reason.DAMAGED, "The file is damaged or not a JSON backup", cause = e)
        }
    }
}
