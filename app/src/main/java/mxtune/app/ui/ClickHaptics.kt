package mxtune.app.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
fun PressHaptics(interactionSource: InteractionSource) {
    val vibrateClick = rememberClickHaptics()
    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect { interaction ->
            if (interaction is PressInteraction.Press) vibrateClick()
        }
    }
}

private fun systemVibrator(context: Context): Vibrator? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
            ?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

@Composable
fun rememberClickHaptics(): () -> Unit {
    val context = LocalContext.current
    val vibrator = remember(context) { systemVibrator(context) }
    val effect =
        remember {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
            } else {
                VibrationEffect.createOneShot(16, VibrationEffect.DEFAULT_AMPLITUDE)
            }
        }
    return remember(vibrator, effect) {
        {
            vibrator?.vibrate(effect)
        }
    }
}

@Composable
fun rememberTickHaptics(): () -> Unit {
    val context = LocalContext.current
    val vibrator = remember(context) { systemVibrator(context) }
    val effect =
        remember {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
            } else {
                VibrationEffect.createOneShot(8, 64)
            }
        }
    return remember(vibrator, effect) {
        {
            vibrator?.vibrate(effect)
        }
    }
}
