package mxtune.app.ui

import mxtune.app.theme.pressTarget
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import mxtune.app.theme.GradientArea
import mxtune.app.theme.LocalThemeColorEffect
import mxtune.app.theme.themeColorEffect
import mxtune.app.theme.themedBackground

private val DialogCorner = 28.dp
private val DialogPadding = 24.dp
private val TitleContentGap = 16.dp
private val ActionsGap = 24.dp
private val ButtonHeight = 48.dp
private val ButtonGap = 2.dp
private val ButtonOuterCorner = 20.dp
private val ButtonInnerCorner = 4.dp

enum class DialogButtonPosition { Single, Start, End }

private fun buttonShape(position: DialogButtonPosition) =
    when (position) {
        DialogButtonPosition.Single -> RoundedCornerShape(ButtonOuterCorner)
        DialogButtonPosition.Start ->
            RoundedCornerShape(
                topStart = ButtonOuterCorner,
                bottomStart = ButtonOuterCorner,
                topEnd = ButtonInnerCorner,
                bottomEnd = ButtonInnerCorner,
            )
        DialogButtonPosition.End ->
            RoundedCornerShape(
                topStart = ButtonInnerCorner,
                bottomStart = ButtonInnerCorner,
                topEnd = ButtonOuterCorner,
                bottomEnd = ButtonOuterCorner,
            )
    }

@Composable
fun MxDialog(
    title: String,
    onDismissRequest: () -> Unit,
    buttons: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    Dialog(onDismissRequest = onDismissRequest) {
        Column(
            modifier =
                modifier
                    .fillMaxWidth()
                    .themeColorEffect(LocalThemeColorEffect.current, inverse = false)
                    .clip(RoundedCornerShape(DialogCorner))
                    .themedBackground(
                        MaterialTheme.colorScheme.surfaceContainerHigh,
                        GradientArea.Surfaces,
                    )
                    .padding(DialogPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            if (content != null) {
                Spacer(Modifier.height(TitleContentGap))
                content()
            }
            Spacer(Modifier.height(ActionsGap))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ButtonGap),
                verticalAlignment = Alignment.CenterVertically,
                content = buttons,
            )
        }
    }
}

@Composable
fun RowScope.MxDialogButton(
    label: String,
    position: DialogButtonPosition,
    onClick: () -> Unit,
    enabled: Boolean = true,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    PressHaptics(interactionSource)
    val pressScale by
        animateFloatAsState(
            targetValue = if (pressed && enabled) pressTarget(0.98f) else 1f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "dialog-button-press",
        )
    val baseContainer = MaterialTheme.colorScheme.surfaceContainerHighest
    val container by
        animateColorAsState(
            targetValue =
                if (pressed && enabled) {
                    lerp(baseContainer, MaterialTheme.colorScheme.onSurface, 0.07f)
                } else {
                    baseContainer
                },
            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
            label = "dialog-button-container",
        )
    val color by
        animateColorAsState(
            targetValue =
                if (enabled) contentColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
            label = "dialog-button-content",
        )

    Row(
        modifier =
            Modifier
                .weight(1f)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .height(ButtonHeight)
                .clip(buttonShape(position))
                .background(container)
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    enabled = enabled,
                    onClick = onClick,
                ),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
