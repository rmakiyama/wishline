package com.rmakiyama.wishline.core.ui.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import com.rmakiyama.wishline.core.ui.Res
import com.rmakiyama.wishline.core.ui.card_label_cancel
import com.rmakiyama.wishline.core.ui.card_label_placeholder
import com.rmakiyama.wishline.core.ui.card_label_save
import com.rmakiyama.wishline.core.ui.card_label_title
import com.rmakiyama.wishline.designsystem.theme.WlTheme
import org.jetbrains.compose.resources.stringResource

/** Long labels are ellipsized where they are shown, but a label nobody can read is still a label. */
const val CARD_LABEL_MAX_LENGTH: Int = 30

/** Does not cap [input] itself: whoever holds it keeps it within [CARD_LABEL_MAX_LENGTH]. */
@Composable
fun EditLabelDialog(
    input: String,
    cardNumber: Int,
    onInputChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.card_label_title)) },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = onInputChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(
                        stringResource(
                            Res.string.card_label_placeholder,
                            cardLabelText(label = null, number = cardNumber),
                        ),
                    )
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSave() }),
                singleLine = true,
                shape = WlTheme.shapes.large,
            )
        },
        confirmButton = {
            TextButton(onClick = onSave) {
                Text(stringResource(Res.string.card_label_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.card_label_cancel))
            }
        },
    )
}
