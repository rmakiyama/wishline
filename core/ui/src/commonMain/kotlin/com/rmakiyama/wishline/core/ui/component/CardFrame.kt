package com.rmakiyama.wishline.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.rmakiyama.wishline.core.ui.Res
import com.rmakiyama.wishline.core.ui.card_default_label
import com.rmakiyama.wishline.core.ui.card_flip
import com.rmakiyama.wishline.core.ui.icon.WlIcons
import com.rmakiyama.wishline.designsystem.theme.WlTheme
import org.jetbrains.compose.resources.stringResource

/** The one frame cards are drawn in, so that they look like the same object wherever they appear. */
@Composable
fun CardFrame(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .clip(WlTheme.shapes.extraLarge)
            .background(WlTheme.colorScheme.surfaceContainerLow)
            .padding(
                start = WlTheme.spacing.m,
                top = WlTheme.spacing.s + WlTheme.spacing.xs,
                end = WlTheme.spacing.m,
                bottom = WlTheme.spacing.m,
            ),
        verticalArrangement = Arrangement.spacedBy(WlTheme.spacing.s + WlTheme.spacing.xs),
    ) {
        content()
    }
}

@Composable
fun CardFlipButton(onClick: () -> Unit) {
    FilledIconButton(
        onClick = onClick,
        modifier = Modifier.size(48.dp),
        shape = WlTheme.shapes.large,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = WlTheme.colorScheme.primaryContainer,
            contentColor = WlTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Icon(WlIcons.Flip, contentDescription = stringResource(Res.string.card_flip))
    }
}

/** A card without a label of its own goes by its number. */
@Composable
fun cardLabelText(label: String?, number: Int): String =
    label ?: stringResource(Res.string.card_default_label, number)
