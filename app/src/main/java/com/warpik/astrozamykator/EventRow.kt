package com.warpik.astrozamykator

import com.warpik.astrozamykator.data.CarEvent

/** One history card: the event plus its LOCK <-> UNLOCK partner, if it has one. */
data class EventRow(val event: CarEvent, val partner: CarEvent?) {
    companion object {
        /**
         * Builds rows for [visible] events. Partners are looked up in [all] (the unfiltered
         * history), so a card still shows "Unlocked at ..." when the partner is filtered out.
         */
        fun build(all: List<CarEvent>, visible: List<CarEvent>): List<EventRow> {
            val byId = all.associateBy { it.id }
            return visible.map { EventRow(it, it.linkedEventId?.let(byId::get)) }
        }
    }
}
