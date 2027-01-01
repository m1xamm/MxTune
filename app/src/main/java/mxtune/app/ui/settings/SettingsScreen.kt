@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package mxtune.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import mxtune.app.R
import mxtune.app.backup.BackupController
import mxtune.app.data.Track
import mxtune.app.player.PlayerSettings
import mxtune.app.theme.ThemeSettings
import mxtune.app.ui.ClusterPosition
import mxtune.app.ui.ClusterRow
import mxtune.app.ui.LibraryState
import mxtune.app.ui.history.StatisticsScreen
import mxtune.app.ui.nav.ActiveTrackSettings
import mxtune.app.ui.nav.LocalMiniPlayerBottomSpace
import mxtune.app.ui.nav.NavbarAppearance
import mxtune.app.ui.nav.MiniGestures
import mxtune.app.ui.nav.NavbarLayoutSettings

private val SeamGap = 2.dp
private val IconPlateSize = 40.dp
private val RowIconSize = 24.dp
private val IconTextGap = 12.dp
private val ListBottomPadding = 96.dp

enum class SettingsPage(
    val labelRes: Int,
    val parent: SettingsPage?,
    val iconRes: Int,
    val descriptionRes: Int? = null,
) {
    Main(R.string.nav_settings, null, R.drawable.ic_nav_settings),
    Appearance(R.string.settings_appearance, Main, R.drawable.ic_palette, R.string.settings_appearance_desc),
    Language(R.string.settings_language, Main, R.drawable.ic_language),
    Library(R.string.settings_library, Main, R.drawable.ic_library_music, R.string.settings_library_desc),
    Playback(R.string.settings_playback, Main, R.drawable.ic_play_arrow, R.string.settings_playback_desc),
    Sound(R.string.settings_sound, Main, R.drawable.ic_tune, R.string.settings_sound_desc),
    History(R.string.settings_history, Main, R.drawable.ic_statistics, R.string.settings_history_desc),
    Backup(R.string.settings_backup, Main, R.drawable.ic_download, R.string.settings_backup_desc),
    About(R.string.settings_about, Main, R.drawable.ic_info, R.string.about_summary),
    Licenses(R.string.about_licenses, About, R.drawable.ic_license, R.string.about_components),
    Statistics(R.string.settings_statistics, History, R.drawable.ic_statistics, R.string.settings_statistics_desc),
    Folders(R.string.library_folders, Library, R.drawable.ic_folder),
    Exclusions(R.string.library_excluded, Library, R.drawable.ic_folder_off),
    Duplicates(R.string.library_duplicates, Library, R.drawable.ic_content_copy),
    Player(R.string.settings_player, Appearance, R.drawable.ic_music_note, R.string.settings_player_desc),
    PlayerColor(R.string.player_settings_color_page, Player, R.drawable.ic_palette),
    PlayerProgress(R.string.player_settings_progress, Player, R.drawable.ic_edit),
    PlayerLyrics(R.string.action_lyrics, Player, R.drawable.ic_format_quote),
    Navbar(R.string.settings_navbar, Appearance, R.drawable.ic_drag_handle, R.string.settings_navbar_desc),
    NavbarLayout(R.string.settings_navbar_layout, Navbar, R.drawable.ic_nav_settings),
    NavbarActiveTrack(R.string.settings_navbar_active_track, Navbar, R.drawable.ic_music_note),
    MiniGestures(R.string.mini_gestures, Navbar, R.drawable.ic_tune, R.string.mini_gestures_desc),
    NavbarGlass(R.string.settings_navbar_glass, Navbar, R.drawable.ic_palette, R.string.settings_navbar_glass_desc),
    Colors(R.string.settings_colors, Appearance, R.drawable.ic_colorize, R.string.settings_colors_desc),
    CustomTheme(R.string.settings_custom_theme, Colors, R.drawable.ic_palette),
    Effects(R.string.effects, Appearance, R.drawable.ic_auto_awesome, R.string.effects_desc),
    Motion(R.string.effects_motion, Effects, R.drawable.ic_animation, R.string.effects_motion_desc),
    Blur(R.string.effects_blur, Effects, R.drawable.ic_blur_on, R.string.effects_blur_desc),
    Details(R.string.effects_details, Effects, R.drawable.ic_tune, R.string.effects_details_desc),
    Font(R.string.settings_font, Appearance, R.drawable.ic_text_fields, R.string.settings_font_desc),
}

private data class SettingsSearchResult(val page: SettingsPage, val label: String, val description: String?)

@Composable
internal fun SettingsScreen(
    library: LibraryState,
    backup: BackupController,
    page: SettingsPage,
    onNavigate: (SettingsPage) -> Unit,
    onUpdates: () -> Unit,
    updateVersion: String?,
    themeSettings: ThemeSettings,
    onThemeSettingsChange: (ThemeSettings) -> Unit,
    playerSettings: PlayerSettings,
    onPlayerSettingsChange: (PlayerSettings) -> Unit,
    currentTrack: Track?,
    activeTrackSettings: ActiveTrackSettings,
    miniGestures: MiniGestures,
    onMiniGesturesChange: (MiniGestures) -> Unit,
    onActiveTrackSettingsChange: (ActiveTrackSettings) -> Unit,
    navbarAppearance: NavbarAppearance,
    onNavbarAppearanceChange: (NavbarAppearance) -> Unit,
    navbarLayout: NavbarLayoutSettings,
    onNavbarLayoutChange: (NavbarLayoutSettings) -> Unit,
    navbarAvailableWidth: Dp,
    searchQuery: String = "",
    onLanguageSelected: (() -> Unit)? = null,
    editingCustomThemeId: String? = null,
    onEditCustomTheme: (String?) -> Unit = {},
    onCloseCustomThemeEditor: () -> Unit = {},
) {
    Layout(
        modifier = Modifier.fillMaxSize(),
        content = {
            Box {
                when (page) {
                    SettingsPage.Main -> SettingsMain(onNavigate)
                    SettingsPage.Language -> LanguageSettingsScreen(searchQuery, onLanguageSelected)
                    SettingsPage.Backup -> BackupSettingsScreen(backup, library)
                    SettingsPage.About -> AboutSettingsScreen(onUpdates, updateVersion) { onNavigate(SettingsPage.Licenses) }
                    SettingsPage.Licenses -> LicensesScreen()
                    SettingsPage.Playback -> PlaybackSettingsScreen()
                    SettingsPage.Sound -> SoundSettingsScreen()
                    SettingsPage.History -> HistorySettingsScreen { onNavigate(SettingsPage.Statistics) }
                    SettingsPage.Statistics -> StatisticsScreen()
                    SettingsPage.Library, SettingsPage.Folders, SettingsPage.Exclusions, SettingsPage.Duplicates ->
                        LibrarySettingsScreen(library, page, onNavigate)
                    SettingsPage.Appearance -> SettingsAppearance(onNavigate)
                    SettingsPage.Effects -> EffectsMenu(onNavigate)
                    SettingsPage.Motion -> MotionPage()
                    SettingsPage.Blur -> BlurPage(
                        activeTrackSettings, currentTrack, navbarAppearance, navbarLayout,
                        navbarAvailableWidth, onNavbarAppearanceChange,
                    )
                    SettingsPage.Details -> DetailPage(currentTrack)
                    SettingsPage.Font -> FontSettingsScreen(themeSettings.font) { font ->
                        onThemeSettingsChange(themeSettings.copy(font = font))
                    }
                    SettingsPage.Player -> PlayerSettingsMenu(
                        playerSettings,
                        themeSettings.accentBrightness,
                        currentTrack,
                        onNavigate,
                        onPlayerSettingsChange,
                    )
                    SettingsPage.PlayerColor ->
                        PlayerColorSettings(playerSettings, themeSettings.accentBrightness, currentTrack, onPlayerSettingsChange)
                    SettingsPage.PlayerProgress ->
                        PlayerProgressSettings(playerSettings, themeSettings.accentBrightness, currentTrack, onPlayerSettingsChange)
                    SettingsPage.PlayerLyrics ->
                        PlayerLyricsSettings(playerSettings, themeSettings.accentBrightness, currentTrack, onPlayerSettingsChange)
                    SettingsPage.Navbar -> SettingsList {
                        Column(verticalArrangement = Arrangement.spacedBy(SeamGap)) {
                            SettingsRow(
                                label = stringResource(SettingsPage.NavbarLayout.labelRes),
                                description = stringResource(navbarLayout.style.labelRes),
                                iconRes = SettingsPage.NavbarLayout.iconRes,
                                iconShape = CircleShape,
                                position = ClusterPosition.Top,
                                shape = cardClusterShape(top = true, bottom = false),
                                showChevron = true,
                                onClick = { onNavigate(SettingsPage.NavbarLayout) },
                            )
                            SettingsRow(
                                label = stringResource(SettingsPage.NavbarActiveTrack.labelRes),
                                description = stringResource(
                                    navbarLayout.effectivePosition(
                                        activeTrackSettings.position,
                                        activeTrackSettings.style,
                                        navbarAvailableWidth,
                                    ).labelRes,
                                ),
                                iconRes = SettingsPage.NavbarActiveTrack.iconRes,
                                iconShape = CircleShape,
                                position = ClusterPosition.Middle,
                                showChevron = true,
                                onClick = { onNavigate(SettingsPage.NavbarActiveTrack) },
                            )
                            SettingsRow(
                                label = stringResource(R.string.mini_gestures),
                                description = stringResource(R.string.mini_gestures_desc),
                                iconRes = SettingsPage.MiniGestures.iconRes,
                                iconShape = CircleShape,
                                position = ClusterPosition.Middle,
                                showChevron = true,
                                onClick = { onNavigate(SettingsPage.MiniGestures) },
                            )
                            SettingsRow(
                                label = stringResource(SettingsPage.NavbarGlass.labelRes),
                                description = stringResource(R.string.settings_navbar_glass_desc),
                                iconRes = SettingsPage.NavbarGlass.iconRes,
                                iconShape = CircleShape,
                                position = ClusterPosition.Bottom,
                                shape = cardClusterShape(top = false, bottom = true),
                                showChevron = true,
                                onClick = { onNavigate(SettingsPage.NavbarGlass) },
                            )
                        }
                    }
                    SettingsPage.NavbarLayout ->
                        NavbarStyleSettingsScreen(
                            navbarLayout,
                            activeTrackSettings,
                            currentTrack,
                            navbarAppearance,
                            navbarAvailableWidth,
                            onNavbarLayoutChange,
                        )
                    SettingsPage.NavbarActiveTrack ->
                        ActiveTrackPositionSettings(
                            activeTrackSettings,
                            currentTrack,
                            navbarAppearance,
                            navbarLayout,
                            navbarAvailableWidth,
                            onActiveTrackSettingsChange,
                        )
                    SettingsPage.MiniGestures -> MiniGestureSettings(
                        miniGestures, currentTrack, navbarAppearance,
                        navbarLayout.effectivePosition(activeTrackSettings.position, activeTrackSettings.style, navbarAvailableWidth),
                        onMiniGesturesChange,
                    )
                    SettingsPage.NavbarGlass ->
                        NavbarGlassSettings(
                            activeTrackSettings,
                            currentTrack,
                            navbarAppearance,
                            navbarLayout,
                            navbarAvailableWidth,
                            onNavbarAppearanceChange,
                        )
                    SettingsPage.Colors ->
                        ColorSettingsScreen(
                            settings = themeSettings,
                            onSettingsChange = onThemeSettingsChange,
                            onEditCustomTheme = onEditCustomTheme,
                        )
                    SettingsPage.CustomTheme ->
                        CustomThemeEditor(
                            themeId = editingCustomThemeId,
                            settings = themeSettings,
                            onSettingsChange = onThemeSettingsChange,
                            onClose = onCloseCustomThemeEditor,
                        )
                }
            }
            if (page != SettingsPage.Language && searchQuery.isNotBlank()) SettingsSearchResults(searchQuery, onNavigate)
        },
    ) { measurables, constraints ->
        val visiblePage = measurables.last().measure(constraints)
        layout(visiblePage.width, visiblePage.height) {
            visiblePage.placeRelative(0, 0)
        }
    }
}

@Composable
private fun SettingsSearchResults(query: String, onNavigate: (SettingsPage) -> Unit) {
    val terms = query.trim().lowercase().replace('ё', 'е').split(Regex("\\s+"))
    val results = mutableListOf<SettingsSearchResult>()
    for (page in SettingsPage.entries) {
        val parent = page.parent ?: continue
        val label = stringResource(page.labelRes)
        val description = if (page == SettingsPage.Language) languageSummary() else page.descriptionRes?.let { stringResource(it) }
        val parentLabel = if (parent != SettingsPage.Main) stringResource(parent.labelRes) else null
        val searchableText = "$label ${description.orEmpty()} ${parentLabel.orEmpty()}".lowercase().replace('ё', 'е')
        if (terms.all { it in searchableText }) {
            results += SettingsSearchResult(page, label, description ?: parentLabel)
        }
    }
    SettingsList {
        if (results.isEmpty()) {
            Text(
                text = stringResource(R.string.search_no_results),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(SeamGap)) {
                results.forEachIndexed { index, result ->
                    SettingsRow(
                        label = result.label,
                        description = result.description,
                        iconRes = result.page.iconRes,
                        iconShape = CircleShape,
                        position = when {
                            results.size == 1 -> ClusterPosition.Single
                            index == 0 -> ClusterPosition.Top
                            index == results.lastIndex -> ClusterPosition.Bottom
                            else -> ClusterPosition.Middle
                        },
                        onClick = { onNavigate(result.page) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsMain(onNavigate: (SettingsPage) -> Unit) {
    val appearanceShape = MaterialShapes.Cookie9Sided.toShape()
    val libraryShape = MaterialShapes.Cookie4Sided.toShape()
    val playbackShape = MaterialShapes.Sunny.toShape()
    SettingsList {
        Column(verticalArrangement = Arrangement.spacedBy(SeamGap)) {
            SettingsRow(
                label = stringResource(R.string.settings_appearance),
                description = stringResource(R.string.settings_appearance_desc),
                iconRes = R.drawable.ic_palette,
                iconShape = appearanceShape,
                position = ClusterPosition.Top,
                onClick = { onNavigate(SettingsPage.Appearance) },
            )
            SettingsRow(
                label = stringResource(SettingsPage.Language.labelRes),
                description = languageSummary(),
                iconRes = SettingsPage.Language.iconRes,
                iconShape = CircleShape,
                position = ClusterPosition.Middle,
                onClick = { onNavigate(SettingsPage.Language) },
            )
            SettingsRow(
                label = stringResource(SettingsPage.Library.labelRes),
                description = stringResource(R.string.settings_library_desc),
                iconRes = SettingsPage.Library.iconRes,
                iconShape = libraryShape,
                position = ClusterPosition.Middle,
                onClick = { onNavigate(SettingsPage.Library) },
            )
            SettingsRow(
                label = stringResource(SettingsPage.Playback.labelRes),
                description = stringResource(R.string.settings_playback_desc),
                iconRes = SettingsPage.Playback.iconRes,
                iconShape = playbackShape,
                position = ClusterPosition.Middle,
                onClick = { onNavigate(SettingsPage.Playback) },
            )
            SettingsRow(
                label = stringResource(R.string.settings_sound),
                description = stringResource(R.string.settings_sound_desc),
                iconRes = SettingsPage.Sound.iconRes,
                iconShape = MaterialShapes.Cookie12Sided.toShape(),
                position = ClusterPosition.Middle,
                onClick = { onNavigate(SettingsPage.Sound) },
            )
            SettingsRow(
                label = stringResource(SettingsPage.History.labelRes),
                description = stringResource(R.string.settings_history_desc),
                iconRes = SettingsPage.History.iconRes,
                iconShape = MaterialShapes.Square.toShape(),
                position = ClusterPosition.Middle,
                onClick = { onNavigate(SettingsPage.History) },
            )
            SettingsRow(
                label = stringResource(SettingsPage.Backup.labelRes),
                description = stringResource(R.string.settings_backup_desc),
                iconRes = SettingsPage.Backup.iconRes,
                iconShape = CircleShape,
                position = ClusterPosition.Middle,
                onClick = { onNavigate(SettingsPage.Backup) },
            )
            SettingsRow(
                label = stringResource(R.string.settings_about),
                description = stringResource(R.string.about_summary),
                iconRes = R.drawable.ic_info,
                iconShape = MaterialShapes.Cookie9Sided.toShape(),
                position = ClusterPosition.Bottom,
                onClick = { onNavigate(SettingsPage.About) },
            )
        }
    }
}

@Composable
private fun SettingsAppearance(onNavigate: (SettingsPage) -> Unit) {
    SettingsList {
        Column(verticalArrangement = Arrangement.spacedBy(SeamGap)) {
            SettingsRow(
                label = stringResource(R.string.settings_player),
                description = stringResource(R.string.settings_player_desc),
                iconRes = R.drawable.ic_music_note,
                iconShape = CircleShape,
                position = ClusterPosition.Top,
                onClick = { onNavigate(SettingsPage.Player) },
            )
            SettingsRow(
                label = stringResource(SettingsPage.Navbar.labelRes),
                description = stringResource(R.string.settings_navbar_desc),
                iconRes = SettingsPage.Navbar.iconRes,
                iconShape = CircleShape,
                position = ClusterPosition.Middle,
                onClick = { onNavigate(SettingsPage.Navbar) },
            )
            SettingsRow(
                label = stringResource(R.string.settings_colors),
                description = stringResource(R.string.settings_colors_desc),
                iconRes = R.drawable.ic_colorize,
                iconShape = CircleShape,
                position = ClusterPosition.Middle,
                onClick = { onNavigate(SettingsPage.Colors) },
            )
            SettingsRow(
                label = stringResource(R.string.settings_font),
                description = stringResource(R.string.settings_font_desc),
                iconRes = R.drawable.ic_text_fields,
                iconShape = CircleShape,
                position = ClusterPosition.Middle,
                onClick = { onNavigate(SettingsPage.Font) },
            )
            SettingsRow(
                label = stringResource(R.string.effects),
                description = stringResource(R.string.effects_desc),
                iconRes = SettingsPage.Effects.iconRes,
                iconShape = CircleShape,
                position = ClusterPosition.Bottom,
                onClick = { onNavigate(SettingsPage.Effects) },
            )
        }
    }
}

@Composable
internal fun SettingsList(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(contentPadding),
    ) {
        content()
        Spacer(Modifier.height(ListBottomPadding + LocalMiniPlayerBottomSpace.current))
    }
}

@Composable
internal fun SettingsRow(
    label: String,
    description: String?,
    iconRes: Int,
    iconShape: Shape,
    position: ClusterPosition,
    onClick: (() -> Unit)?,
    shape: Shape? = null,
    showChevron: Boolean = false,
) {
    ClusterRow(position = position, shape = shape, onClick = onClick) {
        Box(
            modifier =
                Modifier
                    .size(IconPlateSize)
                    .clip(iconShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(RowIconSize),
            )
        }
        Spacer(Modifier.width(IconTextGap))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = if (onClick != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                maxLines = if (description == null) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (showChevron) {
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp).size(20.dp),
            )
        }
    }
}
