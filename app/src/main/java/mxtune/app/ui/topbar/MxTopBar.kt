package mxtune.app.ui.topbar

import mxtune.app.theme.pressTarget
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import mxtune.app.theme.motionTween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import mxtune.app.theme.GradientArea
import mxtune.app.theme.themedBackground
import mxtune.app.R
import mxtune.app.ui.MxIconButton
import mxtune.app.ui.PressHaptics
import kotlin.math.roundToInt

private val TopBarHeight = 64.dp
private val GroupActionWidth = 48.dp
private val GroupButtonWidth = 46.dp
private val GroupEndInset = 7.dp

private fun Modifier.titleInsets(actions: List<MxTopBarAction>): Modifier {
    if (actions.lastOrNull()?.iconRes != R.drawable.ic_share) return padding(horizontal = 64.dp)
    val leadingEdge = 48.dp
    val edgeInset = (GroupActionWidth - GroupButtonWidth) / 2
    val trailingEdge = GroupEndInset + GroupActionWidth * actions.size - edgeInset
    return padding(start = leadingEdge + 8.dp, end = trailingEdge + 8.dp)
}

private val SearchPillHeight = 48.dp
private val SearchMorphEasing = CubicBezierEasing(0.85f, 0f, 0.15f, 1f)

data class MxTopBarAction(
    val iconRes: Int,
    val label: String,
    val onBounds: ((Rect) -> Unit)? = null,
    val showBadge: Boolean = false,
    val onClick: () -> Unit,
)

@Immutable
data class TopBarContent(
    val title: String,
    val subtitle: String? = null,
    val leftAction: MxTopBarAction,
    val rightActions: List<MxTopBarAction>,
)

@Composable
fun MxTopBar(
    title: String,
    leftAction: MxTopBarAction,
    rightActions: List<MxTopBarAction>,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    transitionFrom: TopBarContent? = null,
    transitionTo: TopBarContent? = null,
    transitionProgress: Float = 1f,
    transitionEnterFromRight: Boolean = true,
    onRightActionBounds: (Rect) -> Unit = {},
    searchActive: Boolean = false,
    searchQuery: String = "",
    searchHint: String = "",
    onSearchQueryChange: (String) -> Unit = {},
    onSearchClose: () -> Unit = {},
    morphingSearchAction: MxTopBarAction? = null,
) {
    val searchProgress by
        animateFloatAsState(
            targetValue = if (searchActive) 1f else 0f,
            animationSpec =
                if (morphingSearchAction != null) motionTween(350, easing = FastOutSlowInEasing)
                else motionTween(300, easing = SearchMorphEasing),
            label = "top-bar-search-morph",
        )
    val keyboard = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val visibleInset = with(density) { 4.dp.toPx() }
    LaunchedEffect(searchActive) {
        if (!searchActive) keyboard?.hide()
    }
    BoxWithConstraints(
        modifier =
            modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(TopBarHeight),
    ) {
        if (searchProgress < 0.999f) {
            Box(
                modifier =
                    Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            val remaining = (1f - searchProgress).coerceIn(0f, 1f)
                            alpha = if (morphingSearchAction == null) remaining else remaining * remaining
                        },
            ) {
                val hasTransition =
                    transitionFrom != null && transitionTo != null && transitionProgress < 0.999f
                if (hasTransition) {
                    TopBarBlend(
                        from = transitionFrom,
                        to = transitionTo,
                        progress = transitionProgress,
                        enterFromRight = transitionEnterFromRight,
                    )
                } else {
                AnimatedContent(
                    targetState = title to subtitle,
                    transitionSpec = { fadeIn(motionTween(160)) togetherWith fadeOut(motionTween(120)) },
                    label = "top-bar-title",
                    modifier = Modifier.align(Alignment.Center),
                ) { (text, sub) ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.titleInsets(rightActions),
                    ) {
                        Text(
                            text = text,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                        if (sub != null) {
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                AnimatedContent(
                    targetState = leftAction,
                    contentKey = { it.iconRes to it.label },
                    transitionSpec = {
                        (fadeIn(motionTween(160)) +
                            scaleIn(
                                initialScale = 0.86f,
                                animationSpec = motionTween(160, easing = FastOutSlowInEasing),
                            )) togetherWith
                            (fadeOut(motionTween(110)) +
                                scaleOut(
                                    targetScale = 0.86f,
                                    animationSpec = motionTween(120, easing = FastOutSlowInEasing),
                                ))
                    },
                    label = "top-bar-left",
                    modifier = Modifier.align(Alignment.CenterStart),
                    contentAlignment = Alignment.CenterStart,
                ) { action ->
                    TopBarLeftAction(action, Modifier.padding(start = 4.dp))
                }
                AnimatedContent(
                    targetState = rightActions,
                    contentKey = { list -> list.map { it.iconRes to it.label } },
                    transitionSpec = {
                        (fadeIn(motionTween(160)) +
                            scaleIn(
                                initialScale = 0.86f,
                                animationSpec = motionTween(160, easing = FastOutSlowInEasing),
                            )) togetherWith
                            (fadeOut(motionTween(110)) +
                                scaleOut(
                                    targetScale = 0.86f,
                                    animationSpec = motionTween(120, easing = FastOutSlowInEasing),
                                ))
                    },
                    label = "top-bar-right",
                    modifier = Modifier.align(Alignment.CenterEnd),
                    contentAlignment = Alignment.CenterEnd,
                ) { actions ->
                    if (actions.isEmpty()) {
                        Box(Modifier.size(0.dp))
                    } else if (actions.size == 1) {
                        MxIconButton(
                            iconRes = actions[0].iconRes,
                            label = actions[0].label,
                            onClick = actions[0].onClick,
                            morphOnPress = true,
                            refreshMorphOutline = true,
                            modifier =
                                Modifier
                                    .padding(end = 4.dp)
                                    .onGloballyPositioned {
                                        val raw = it.boundsInRoot()
                                        onRightActionBounds(
                                            Rect(
                                                left = raw.left + visibleInset,
                                                top = raw.top + visibleInset,
                                                right = raw.right - visibleInset,
                                                bottom = raw.bottom - visibleInset,
                                            ),
                                        )
                                    },
                        )
                    } else {
                        Row(
                            modifier = Modifier.padding(end = GroupEndInset).height(48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            actions.forEachIndexed { index, action ->
                                TopBarGroupButton(
                                    action = action,
                                    first = index == 0,
                                    last = index == actions.lastIndex,
                                )
                            }
                        }
                    }
                }
                }
            }
        }
        if (morphingSearchAction != null) {
            MorphingTopBarSearch(
                action = morphingSearchAction,
                active = searchActive,
                progress = searchProgress,
                expandedWidth = (maxWidth - 32.dp).coerceAtLeast(SearchPillHeight),
                query = searchQuery,
                onQueryChange = onSearchQueryChange,
                onClose = onSearchClose,
            )
        } else if (searchActive || searchProgress > 0.001f) {
            val progress = searchProgress.coerceIn(0f, 1f)
            val fullWidth = (maxWidth - 32.dp).coerceAtLeast(SearchPillHeight)
            val searchIndex = rightActions.indexOfFirst { it.iconRes == R.drawable.ic_nav_search }
            val originLeft =
                if (searchIndex >= 0) {
                    val edge = if (rightActions.size == 1) 4.dp else 7.dp
                    maxWidth - edge - 48.dp * (rightActions.size - searchIndex)
                } else {
                    maxWidth - 4.dp - 48.dp
                }
            val pillLeft = originLeft + (16.dp - originLeft) * progress
            val pillWidth = SearchPillHeight + (fullWidth - SearchPillHeight) * progress
            val contentAlpha = ((progress - 0.35f) / 0.65f).coerceIn(0f, 1f)
            Box(
                modifier =
                    Modifier
                        .align(Alignment.CenterStart)
                        .offset { IntOffset(pillLeft.roundToPx(), 0) }
                        .size(width = pillWidth, height = SearchPillHeight)
                        .clip(RoundedCornerShape(SearchPillHeight / 2))
                        .themedBackground(
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                            GradientArea.Surfaces,
                        ),
            ) {
                if (contentAlpha > 0f) {
                    TopBarSearchPill(
                        query = searchQuery,
                        hint = searchHint,
                        onQueryChange = onSearchQueryChange,
                        onClose = onSearchClose,
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = contentAlpha },
                    )
                }
            }
        }
    }
}

@Composable
private fun TopBarLeftAction(action: MxTopBarAction, modifier: Modifier) {
    Box(modifier) {
        MxIconButton(
            iconRes = action.iconRes,
            label = action.label,
            onClick = action.onClick,
            morphOnPress = true,
            refreshMorphOutline = true,
        )
        if (action.showBadge) {
            Badge(
                Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 4.dp).size(8.dp),
                containerColor = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun BoxScope.MorphingTopBarSearch(
    action: MxTopBarAction,
    active: Boolean,
    progress: Float,
    expandedWidth: Dp,
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    PressHaptics(interaction)
    val buttonSize = 40.dp
    val width = buttonSize + (expandedWidth - buttonSize) * progress
    val height = buttonSize + (SearchPillHeight - buttonSize) * progress
    val endInset = 4.dp + 8.dp * progress
    val contentAlpha = ((progress - 0.2f) / 0.8f).coerceIn(0f, 1f)
    val openAction = if (progress == 0f && !active) {
        Modifier.clickable(
            interactionSource = interaction,
            indication = null,
            role = Role.Button,
            onClick = action.onClick,
        ).semantics { contentDescription = action.label }
    } else {
        Modifier
    }
    Box(
        modifier = Modifier.align(Alignment.CenterEnd)
            .offset { IntOffset(-endInset.roundToPx(), 0) }
            .size(width = width + 8.dp, height = SearchPillHeight)
            .then(openAction),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.size(width, height)
                .clip(RoundedCornerShape(percent = 50))
                .background(scheme.onSurface.copy(alpha = 0.1f)),
        ) {
            Box(
                Modifier.matchParentSize()
                    .graphicsLayer { alpha = progress }
                    .themedBackground(scheme.surfaceContainerHigh, GradientArea.Surfaces),
            )
            if (contentAlpha > 0f) {
                TopBarSearchPill(
                    query = query,
                    hint = action.label,
                    onQueryChange = onQueryChange,
                    onClose = onClose,
                    modifier = Modifier.align(Alignment.CenterStart)
                        .wrapContentWidth(Alignment.Start, unbounded = true)
                        .width(expandedWidth)
                        .height(SearchPillHeight)
                        .graphicsLayer { alpha = contentAlpha },
                    autoFocus = active && progress == 1f,
                    drawBackIcon = false,
                )
            }
            Box(
                modifier = Modifier.align(Alignment.CenterStart)
                    .offset(x = 8.dp + 8.dp * progress)
                    .size(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(action.iconRes),
                    contentDescription = null,
                    tint = scheme.onSurface,
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 1f - contentAlpha },
                )
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = null,
                    tint = scheme.onSurface,
                    modifier = Modifier.size(22.dp).graphicsLayer { alpha = contentAlpha },
                )
            }
        }
    }
}

@Composable
private fun BoxScope.TopBarBlend(
    from: TopBarContent,
    to: TopBarContent,
    progress: Float,
    enterFromRight: Boolean,
) {
    val p = progress.coerceIn(0f, 1f)
    val direction = if (enterFromRight) 1f else -1f
    val travel = 40f
    val outAlpha = ((0.55f - p) / 0.2f).coerceIn(0f, 1f)
    val inAlpha = ((p - 0.55f) / 0.3f).coerceIn(0f, 1f)
    TopBarSpecLayer(
        spec = from,
        layerAlpha = outAlpha,
        offsetX = (-direction * travel * p).dp,
    )
    TopBarSpecLayer(
        spec = to,
        layerAlpha = inAlpha,
        offsetX = (direction * travel * (1f - p)).dp,
    )
}

@Composable
private fun BoxScope.TopBarSpecLayer(
    spec: TopBarContent,
    layerAlpha: Float,
    offsetX: Dp,
) {
    Box(
        modifier =
            Modifier
                .matchParentSize()
                .graphicsLayer {
                    alpha = layerAlpha.coerceIn(0f, 1f)
                    translationX = offsetX.toPx()
                },
    ) {
        Column(
            modifier = Modifier.align(Alignment.Center).titleInsets(spec.rightActions),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = spec.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            val subtitle = spec.subtitle
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
        TopBarLeftAction(spec.leftAction, Modifier.align(Alignment.CenterStart).padding(start = 4.dp))
        when {
            spec.rightActions.size == 1 -> {
                val action = spec.rightActions[0]
                Box(modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp)) {
                    MxIconButton(
                        iconRes = action.iconRes,
                        label = action.label,
                        onClick = action.onClick,
                        morphOnPress = true,
                        refreshMorphOutline = true,
                    )
                }
            }
            spec.rightActions.size > 1 ->
                Row(
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = GroupEndInset).height(48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    spec.rightActions.forEachIndexed { index, action ->
                        TopBarGroupButton(
                            action = action,
                            first = index == 0,
                            last = index == spec.rightActions.lastIndex,
                        )
                    }
                }
        }
    }
}

@Composable
private fun TopBarSearchPill(
    query: String,
    hint: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    autoFocus: Boolean = true,
    drawBackIcon: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val backInteraction = remember { MutableInteractionSource() }
    val clearInteraction = remember { MutableInteractionSource() }
    PressHaptics(backInteraction)
    PressHaptics(clearInteraction)
    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
        }
    }
    val backLabel = stringResource(R.string.search_back)
    Row(
        modifier = modifier.padding(start = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(SearchPillHeight)
                    .clip(CircleShape)
                    .semantics { contentDescription = backLabel }
                    .clickable(
                        interactionSource = backInteraction,
                        indication = null,
                        onClickLabel = backLabel,
                        onClick = onClose,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            if (drawBackIcon) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = null,
                    tint = scheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
            cursorBrush = SolidColor(scheme.primary),
            modifier = Modifier.weight(1f).focusRequester(focusRequester),
            decorationBox = { innerTextField ->
                Box {
                    if (query.isEmpty()) {
                        Text(
                            text = hint,
                            style = MaterialTheme.typography.bodyLarge,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
            },
        )
        if (query.isNotEmpty()) {
            Box(
                modifier =
                    Modifier
                        .size(SearchPillHeight)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = clearInteraction,
                            indication = null,
                            onClickLabel = stringResource(R.string.search_clear),
                            onClick = { onQueryChange("") },
                        ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.search_clear),
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        } else {
            Spacer(Modifier.width(12.dp))
        }
    }
}

@Composable
private fun TopBarGroupButton(
    action: MxTopBarAction,
    first: Boolean,
    last: Boolean,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    PressHaptics(interactionSource)
    val pressScale by
        animateFloatAsState(
            targetValue = if (pressed) pressTarget(0.94f) else 1f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "top-bar-group-press",
        )
    val morph by
        animateFloatAsState(
            targetValue = if (pressed) 1f else 0f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "top-bar-group-morph",
        )
    val progress = morph.coerceIn(0f, 1f)
    val outer = (20f + (8f - 20f) * progress).dp
    val inner = (4f + (8f - 4f) * progress).dp
    val shape =
        RoundedCornerShape(
            topStart = if (first) outer else inner,
            bottomStart = if (first) outer else inner,
            topEnd = if (last) outer else inner,
            bottomEnd = if (last) outer else inner,
        )
    val reportBounds = action.onBounds?.let { onBounds ->
        Modifier.onGloballyPositioned { onBounds(it.boundsInRoot()) }
    } ?: Modifier
    Box(
        modifier =
            Modifier
                .size(GroupActionWidth, 48.dp)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = action.onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .size(width = GroupButtonWidth, height = 40.dp)
                    .then(reportBounds)
                    .graphicsLayer {
                        scaleX = pressScale
                        scaleY = pressScale
                    }
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(action.iconRes),
                contentDescription = action.label,
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
