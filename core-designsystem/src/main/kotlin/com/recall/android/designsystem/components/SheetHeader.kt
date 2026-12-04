package com.recall.android.designsystem.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography

/**
 * Bottom-sheet header matching iOS `SheetHandleHeader`:
 * - Centered title (`18sp` SemiBold)
 * - Circular Liquid Glass close button (on the right by default for 1:1 iOS parity;
 *   shifts to the left when [trailingAction] is provided)
 * - Subtle hairline separator underneath
 */
@Composable
fun RecallSheetHeader(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    trailingAction: (@Composable () -> Unit)? = null,
) {
    val palette = LocalRecallColors.current

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = RecallSpacing.m,
                    end = RecallSpacing.m,
                    top = RecallSpacing.m,
                    bottom = RecallSpacing.s,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (trailingAction != null) {
                RecallGlassIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close",
                    tint = palette.textSecondary,
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.CenterStart),
                )
            }

            Text(
                text = title,
                style = RecallTypography.cardTitle.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = palette.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 56.dp),
            )

            if (trailingAction != null) {
                Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                    trailingAction()
                }
            } else {
                RecallGlassIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close",
                    tint = palette.textSecondary,
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
            }
        }

        HorizontalDivider(
            thickness = 1.dp,
            color = palette.separator,
        )
    }
}
