package com.rmakiyama.wishline.core.ui.component

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import com.rmakiyama.wishline.designsystem.theme.WlTheme
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

/**
 * A single-line field for text held outside the composition.
 *
 * Such text can come back a recomposition after it was typed. A plain field takes the old text for a correction and
 * moves the cursor back, so on iOS the next character lands before the last one.
 *
 * @param maxLength to be set where the text is also capped outside: the field cannot tell a cut from text that is late.
 */
@Composable
fun WlTextField(
    value: String,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    maxLength: Int = Int.MAX_VALUE,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
) {
    val state = remember { LateTextState(value) }
    SideEffect { state.onReceive(value) }
    val shown = state.field.text
    LaunchedEffect(value, shown) {
        // Text typed and cleared within one frame never comes back, and would otherwise stay in the field.
        delay(LATE_TEXT_LIMIT)
        state.settle(value, shown)
    }
    OutlinedTextField(
        value = state.field,
        onValueChange = { next -> state.onEdit(next, maxLength)?.let(onValueChange) },
        modifier = modifier,
        label = label,
        placeholder = placeholder,
        singleLine = true,
        shape = WlTheme.shapes.large,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
    )
}

private val LATE_TEXT_LIMIT = 200.milliseconds

/** Tells text that is only late from text that was changed elsewhere, such as a field cleared after adding. */
internal class LateTextState(initial: String) {
    var field: TextFieldValue by mutableStateOf(TextFieldValue(initial, TextRange(initial.length)))
        private set

    private var received = initial

    private val awaited = mutableListOf<String>()

    /** Returns the text to hand on, or null when only the cursor moved. */
    fun onEdit(next: TextFieldValue, maxLength: Int = Int.MAX_VALUE): String? {
        val before = field.text
        field = if (next.text.length > maxLength) TextFieldValue(next.text.take(maxLength), next.selection) else next
        val text = field.text
        if (text == before) return null
        awaited += text
        return text
    }

    fun onReceive(text: String) {
        val isNew = text != received
        received = text
        if (text == field.text) {
            awaited.clear()
            return
        }
        if (!isNew) return
        val index = awaited.indexOf(text)
        if (index >= 0) {
            // Earlier ones may never arrive: only the latest text is sure to.
            repeat(index + 1) { awaited.removeAt(0) }
        } else {
            take(text)
        }
    }

    /** Does nothing once the field has moved on from [shown]: [text] may then be the one that is late. */
    fun settle(text: String, shown: String) {
        if (field.text == shown) take(text)
    }

    private fun take(text: String) {
        received = text
        awaited.clear()
        if (text != field.text) field = TextFieldValue(text, TextRange(text.length))
    }
}
