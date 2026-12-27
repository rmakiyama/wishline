package com.rmakiyama.wishline.domain

import kotlin.time.Instant

data class BingoCard(
    val id: BingoCardId,
    val number: Int,
    val label: String?,
    val createdAt: Instant,
    val closedAt: Instant?,
    val slots: List<BingoSlot>,
) {
    val isOpen: Boolean get() = closedAt == null

    val markedPositions: Set<Int>
        get() = slots.filter { it.status is SlotStatus.Marked }.mapTo(mutableSetOf()) { it.position }

    val isFullyMarked: Boolean get() = markedPositions.size == SLOT_COUNT

    /** Lines whose five slots are all marked. A slot holding a someday wish is never marked. */
    fun completedLines(): List<BingoLine> {
        val marked = markedPositions
        return BingoLine.All.filter { marked.containsAll(it.positions) }
    }

    /** The card once the wish [id] is done. Marking the last slot does not close it. */
    fun marking(id: WishId, at: Instant): BingoCard = copy(
        slots = slots.map { slot ->
            if (slot.wish.id != id) return@map slot
            slot.copy(wish = slot.wish.copy(status = WishStatus.Done(at)), status = SlotStatus.Marked(at))
        },
    )

    /** What [marking] the wish [id] completes. Null when it completes no line. */
    fun bingoOn(id: WishId, at: Instant): Bingo? {
        val marked = marking(id, at)
        return if (completedLines().containsAll(marked.completedLines())) null else Bingo(before = this, card = marked)
    }

    /** What a close hands back to the next card. Done and someday wishes stay here. */
    fun wishesReturningOnClose(): List<Wish> = slots.map { it.wish }.filter { it.status is WishStatus.Planned }

    companion object {
        const val SLOT_COUNT: Int = BingoLine.SIZE * BingoLine.SIZE
    }
}

/**
 * A slot keeps its position and wish for the life of the card. While the card is open, [status] moves
 * and [wish] is the wish as it is now. A closed card is a record: both stay as they were at the close,
 * whatever happens to the wish afterwards.
 */
data class BingoSlot(
    val position: Int,
    val wish: Wish,
    val status: SlotStatus,
)

sealed interface SlotStatus {
    data object Unmarked : SlotStatus
    data class Marked(val at: Instant) : SlotStatus
}
