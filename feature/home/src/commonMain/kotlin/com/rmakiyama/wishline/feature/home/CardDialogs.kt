package com.rmakiyama.wishline.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rmakiyama.wishline.designsystem.theme.WlTheme
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CloseCardSheet(
    returningCount: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val spacing = WlTheme.spacing
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = WlTheme.shapes.extraLarge,
        containerColor = WlTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = spacing.l, end = spacing.l, bottom = spacing.xl),
            verticalArrangement = Arrangement.spacedBy(spacing.m),
        ) {
            Text(
                text = stringResource(Res.string.home_close_title),
                style = WlTheme.typography.headlineSmall,
                color = WlTheme.colorScheme.onSurface,
            )
            Text(
                text = if (returningCount > 0) {
                    stringResource(Res.string.home_close_body, returningCount)
                } else {
                    stringResource(Res.string.home_close_body_none)
                },
                style = WlTheme.typography.bodyLarge,
                color = WlTheme.colorScheme.onSurfaceVariant,
            )
            Column(
                modifier = Modifier.padding(top = spacing.s),
                verticalArrangement = Arrangement.spacedBy(spacing.s),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Button(
                    onClick = onConfirm,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                ) {
                    Text(stringResource(Res.string.home_close_confirm), style = WlTheme.typography.titleMedium)
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(Res.string.home_cancel))
                }
            }
        }
    }
}
