package com.rmakiyama.wishline.core.ui.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.rmakiyama.wishline.core.ui.Res
import com.rmakiyama.wishline.core.ui.card_label_cancel
import com.rmakiyama.wishline.core.ui.card_label_placeholder
import com.rmakiyama.wishline.core.ui.card_label_save
import com.rmakiyama.wishline.core.ui.card_label_title
import org.jetbrains.compose.resources.stringResource

/** Long labels are ellipsized where they are shown, but a label nobody can read is still a label. */
const val CARD_LABEL_MAX_LENGTH: Int = 30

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
            WlTextField(
                value = input,
                onValueChange = onInputChange,
                onDone = onSave,
                modifier = Modifier.fillMaxWidth(),
                maxLength = CARD_LABEL_MAX_LENGTH,
                placeholder = {
                    Text(
                        stringResource(
                            Res.string.card_label_placeholder,
                            cardLabelText(label = null, number = cardNumber),
                        ),
                    )
                },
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
