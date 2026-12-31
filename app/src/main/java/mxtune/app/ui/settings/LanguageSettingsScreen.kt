@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package mxtune.app.ui.settings

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import mxtune.app.R
import mxtune.app.language.LanguageOption
import mxtune.app.language.LocalAppLanguages
import mxtune.app.language.languageSearchKey
import mxtune.app.theme.GradientArea
import mxtune.app.theme.pressTarget
import mxtune.app.theme.themedBackground
import mxtune.app.ui.nav.LocalMiniPlayerBottomSpace

@Composable
internal fun languageSummary(): String {
    val languages = LocalAppLanguages.current
    val displayLocale = languages.current
    LaunchedEffect(displayLocale) {
        withContext(Dispatchers.Default) { languages.options(displayLocale) }
    }
    return languages.selected?.let(languages.catalog::nativeName) ?: stringResource(
        R.string.language_system_summary,
        stringResource(R.string.language_system),
        languages.catalog.nativeName(languages.system),
    )
}

@Composable
internal fun LanguageSettingsScreen(query: String, onSelected: (() -> Unit)?) {
    val languages = LocalAppLanguages.current
    val systemTitle = stringResource(R.string.language_system)
    val all = remember(languages.current, languages.system, systemTitle) {
        listOf(LanguageOption(null, systemTitle, languages.catalog.nativeName(languages.system))) +
            languages.options(languages.current)
    }
    val visible = remember(query, all) {
        val terms = languageSearchKey(query).split(' ')
        if (query.isBlank()) all else all.filter { it.matches(terms) }
    }
    val list = rememberLazyListState()
    val view = LocalView.current
    val motion = MaterialTheme.motionScheme
    LazyColumn(
        modifier = Modifier.fillMaxSize().selectableGroup(),
        state = list,
        contentPadding = PaddingValues(
            start = 16.dp, top = 16.dp, end = 16.dp, bottom = 96.dp + LocalMiniPlayerBottomSpace.current,
        ),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (visible.isEmpty()) {
            item("empty") {
                Text(
                    stringResource(R.string.search_no_results),
                    modifier = Modifier.animateItem(
                        fadeInSpec = motion.fastEffectsSpec(),
                        fadeOutSpec = motion.fastEffectsSpec(),
                    ).padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        itemsIndexed(visible, key = { _, option -> option.key }) { index, option ->
            val system = option.locale == null
            LanguageRow(
                option = option,
                selected = option.locale == languages.selected,
                first = index == 0 || visible[index - 1].locale == null,
                last = system || index == visible.lastIndex,
                modifier = Modifier.animateItem(
                    fadeInSpec = motion.fastEffectsSpec(),
                    placementSpec = if (onSelected != null) motion.defaultSpatialSpec() else null,
                    fadeOutSpec = motion.fastEffectsSpec(),
                ).padding(bottom = if (system && visible.size > 1) 10.dp else 0.dp),
                onClick = {
                    if (query.isNotBlank()) {
                        val offset = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == option.key }?.offset ?: 0
                        list.requestScrollToItem(all.indexOfFirst { it.key == option.key }, -offset)
                    }
                    if (option.locale != languages.selected) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        languages.select(option.locale)
                    }
                    onSelected?.invoke()
                },
            )
        }
    }
}

@Composable
private fun LanguageRow(
    option: LanguageOption,
    selected: Boolean,
    first: Boolean,
    last: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val interaction = remember { MutableInteractionSource() }
    val press = remember { AnimationState(0f) }
    val down = motion.fastSpatialSpec<Float>()
    val up = motion.defaultSpatialSpec<Float>()
    LaunchedEffect(interaction, down, up) {
        interaction.interactions.collectLatest { event ->
            when (event) {
                is PressInteraction.Press -> press.animateTo(1f, down)
                is PressInteraction.Release -> {
                    if (press.value < 0.8f) {
                        press.animateTo(1f, down) { if (value >= 0.8f) cancelAnimation() }
                    }
                    press.animateTo(0f, up)
                }
                is PressInteraction.Cancel -> press.animateTo(0f, up)
            }
        }
    }
    val top by animateDpAsState(if (selected || first) 28.dp else 4.dp, motion.fastSpatialSpec())
    val bottom by animateDpAsState(if (selected || last) 28.dp else 4.dp, motion.fastSpatialSpec())
    val container by animateColorAsState(
        if (selected) colors.secondaryContainer else colors.surfaceContainerHigh, motion.defaultEffectsSpec(),
    )
    val title by animateColorAsState(
        if (selected) colors.onSecondaryContainer else colors.onSurface, motion.fastEffectsSpec(),
    )
    val subtitle by animateColorAsState(
        if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant, motion.fastEffectsSpec(),
    )
    val pressedScale = pressTarget(0.975f)
    val background = if (container == colors.surfaceContainerHigh) {
        Modifier.themedBackground(container, GradientArea.Surfaces)
    } else {
        Modifier.background(container)
    }
    Row(
        modifier = modifier.fillMaxWidth()
            .graphicsLayer {
                scaleX = 1f - (1f - pressedScale) * press.value
                scaleY = scaleX
            }
            .clip(RoundedCornerShape(top, top, bottom, bottom))
            .then(background)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                interactionSource = interaction,
                indication = ripple(),
                onClick = onClick,
            )
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(option.title, style = MaterialTheme.typography.titleMedium, color = title)
            AnimatedContent(
                targetState = option.subtitle,
                modifier = Modifier.fillMaxWidth(),
                contentKey = { it != null },
                transitionSpec = {
                    (fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()))
                        .using(SizeTransform(clip = false) { _, _ -> motion.fastSpatialSpec() })
                },
                label = "language-subtitle",
            ) { label ->
                if (label != null) {
                    Text(label, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyMedium, color = subtitle)
                }
            }
        }
        LanguageCheck(selected)
    }
}

@Composable
private fun LanguageCheck(selected: Boolean) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val target = if (selected) 1f else 0f
    val scale by animateFloatAsState(target, motion.fastSpatialSpec())
    val ink by animateFloatAsState(target, motion.defaultEffectsSpec())
    Canvas(Modifier.size(24.dp)) {
        if (scale <= 0f) return@Canvas
        val radius = size.minDimension * scale / 2f
        drawCircle(colors.primary, radius)
        val start = center + Offset(-0.47f, 0.01f) * radius
        val joint = center + Offset(-0.13f, 0.35f) * radius
        val end = center + Offset(0.49f, -0.32f) * radius
        val stroke = radius * 0.18f
        val progress = ((ink - 0.15f) / 0.85f).coerceIn(0f, 1f)
        if (progress > 0f) {
            drawLine(colors.onPrimary, start, lerp(start, joint, (progress * 3f).coerceAtMost(1f)), stroke, StrokeCap.Round)
        }
        if (progress > 1f / 3f) {
            drawLine(colors.onPrimary, joint, lerp(joint, end, (progress * 3f - 1f) / 2f), stroke, StrokeCap.Round)
        }
    }
}
