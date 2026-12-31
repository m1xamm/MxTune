package mxtune.app.ui

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import mxtune.app.R
import mxtune.app.data.AlbumArt
import mxtune.app.data.Track
import mxtune.app.theme.GradientArea
import mxtune.app.theme.LocalThemeColorEffect
import mxtune.app.theme.themeColorEffect
import mxtune.app.theme.themedBackground

@Composable
fun TrackArtwork(
    track: Track?,
    modifier: Modifier,
    iconSize: Dp = 32.dp,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    val context = LocalContext.current
    val artworkUri = track?.uri
    val loaded by
        produceState(
            initialValue = artworkUri?.let(AlbumArt::peek),
            artworkUri,
        ) {
            value = artworkUri?.let { AlbumArt.load(context, it) }
        }

    Crossfade(
        targetState = loaded,
        modifier = modifier,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "track-artwork",
    ) { artwork ->
        if (artwork != null) {
            Image(
                bitmap = artwork,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .themeColorEffect(LocalThemeColorEffect.current, inverse = true),
            )
        } else {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .themedBackground(
                            MaterialTheme.colorScheme.surfaceContainerHighest,
                            GradientArea.Surfaces,
                        ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_music_note),
                    contentDescription = null,
                    modifier = Modifier.size(iconSize),
                    tint = iconTint,
                )
            }
        }
    }
}
