package com.rmakiyama.wishline.domain

/** A wish on [card] was done, and that completed at least one line that [before] did not have. */
data class Bingo(val before: BingoCard, val card: BingoCard) {
    /** The new lines only, of all that [card] has. */
    val lines: List<BingoLine> = card.completedLines() - before.completedLines().toSet()

    init {
        require(lines.isNotEmpty()) { "a bingo needs a new line" }
    }
}
