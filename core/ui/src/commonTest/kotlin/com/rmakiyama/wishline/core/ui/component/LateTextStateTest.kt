package com.rmakiyama.wishline.core.ui.component

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlin.test.Test

class LateTextStateTest {

    @Test
    fun `given text to start from, then the cursor is at its end`() {
        LateTextState("海").field shouldBe TextFieldValue("海", TextRange(1))
    }

    @Test
    fun `given typed text has not come back, when the old text is received, then the typed text stays`() {
        val state = LateTextState("")
        val typed = composing("あ")
        state.onEdit(typed)

        state.onReceive("")

        state.field shouldBe typed
    }

    @Test
    fun `given typed text, when it comes back, then the cursor and the conversion stay`() {
        val state = LateTextState("")
        val typed = composing("あ")
        state.onEdit(typed)

        state.onReceive("あ")

        state.field shouldBe typed
    }

    @Test
    fun `given two characters were typed, when only the first comes back, then both stay`() {
        val state = LateTextState("")
        state.onEdit(composing("あ"))
        state.onEdit(composing("あか"))

        state.onReceive("あ")

        state.field.text shouldBe "あか"
    }

    @Test
    fun `given typed text came back, when it is cleared elsewhere, then the field is empty`() {
        val state = LateTextState("")
        state.onEdit(composing("あ"))
        state.onReceive("あ")

        state.onReceive("")

        state.field shouldBe TextFieldValue("")
    }

    @Test
    fun `given typed text has not come back, when it is cleared elsewhere, then the field is empty`() {
        val state = LateTextState("あ")
        state.onEdit(composing("あか"))

        state.onReceive("")

        state.field.text shouldBe ""
    }

    @Test
    fun `given the field was cleared, when the same text is typed again, then it stays`() {
        val state = LateTextState("")
        state.onEdit(composing("あ"))
        state.onReceive("あ")
        state.onReceive("")

        state.onEdit(composing("あ"))
        state.onReceive("あ")

        state.field.text shouldBe "あ"
    }

    @Test
    fun `given the first of two texts never came back, when it is set elsewhere, then the field shows it`() {
        val state = LateTextState("")
        state.onEdit(composing("あ"))
        state.onEdit(composing("あか"))
        state.onReceive("あか")

        state.onReceive("あ")

        state.field.text shouldBe "あ"
    }

    @Test
    fun `given text was typed and cleared before coming back, when it settles, then the field is empty`() {
        val state = LateTextState("")
        state.onEdit(composing("海"))
        state.onReceive("")

        state.settle("", shown = "海")

        state.field.text shouldBe ""
    }

    @Test
    fun `given typed text came back, when it settles, then the cursor and the conversion stay`() {
        val state = LateTextState("")
        val typed = composing("あ")
        state.onEdit(typed)
        state.onReceive("あ")

        state.settle("あ", shown = "あ")

        state.field shouldBe typed
    }

    @Test
    fun `given more was typed while waiting, when it settles, then the typed text and the conversion stay`() {
        val state = LateTextState("")
        state.onEdit(composing("あ"))
        state.onReceive("あ")
        val typed = composing("あか")
        state.onEdit(typed)

        state.settle("あ", shown = "あ")

        state.field shouldBe typed
    }

    @Test
    fun `given a full field, when more is typed, then the text is cut to the limit`() {
        val state = LateTextState("あいう")

        state.onEdit(composing("あいうえ"), maxLength = 3)

        state.field shouldBe TextFieldValue("あいう", TextRange(3))
    }

    @Test
    fun `given a full field, when more is typed, then nothing is handed on`() {
        val state = LateTextState("あいう")

        state.onEdit(composing("あいうえ"), maxLength = 3).shouldBeNull()
    }

    @Test
    fun `given only the cursor moves, then nothing is handed on`() {
        val state = LateTextState("あいう")

        state.onEdit(TextFieldValue("あいう", TextRange(1))).shouldBeNull()
    }

    private fun composing(text: String) =
        TextFieldValue(text, selection = TextRange(text.length), composition = TextRange(0, text.length))
}
