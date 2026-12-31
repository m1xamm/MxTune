package mxtune.app.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class EffectsTest {
    @Test
    fun originalKeepsExistingEasingAndSprings() {
        val settings = MotionSettings()
        val spec = settings.timed<Float>(310, 50, FastOutSlowInEasing)
        assertSame(FastOutSlowInEasing, spec.easing)
        assertEquals(310, spec.durationMillis)
        assertEquals(50, spec.delay)
        val spring = SpringSpec<Float>(0.75f, 320f)
        assertSame(spring, settings.physical(spring, 300))
        val faster = settings.copy(speed = 200).physical(spring, 300) as SpringSpec
        assertEquals(1280f, faster.stiffness, 0f)
    }

    @Test
    fun disablingRemovesBothAnimationAndDelay() {
        val spec = MotionSettings(enabled = false).timed<Float>(400, 45, FastOutSlowInEasing)
        assertEquals(0, spec.durationMillis)
        assertEquals(0, spec.delay)
    }

    @Test
    fun extremeCurvesStayWithinSafeLayoutBounds() {
        for (preset in MotionPreset.entries) {
            val motion = MotionSettings(preset = preset, custom = Curve(1f, -0.4f, 0f, 1.4f))
            val spec = motion.timed<Float>(320, 0, FastOutSlowInEasing)
            for (frame in 0..100) assertTrue(spec.easing.transform(frame / 100f) in 0f..1f)
        }
    }

    @Test
    fun sharedAndIndividualRadiiSurviveSwitching() {
        val shared = BlurSettings(navbar = 32)
        val detailed = shared.withDetail(true).copy(navbar = 4)
        val off = detailed.copy(enabled = false)
        for (target in BlurTarget.entries) {
            assertEquals(0, off.radius(target))
            assertEquals(32, detailed.radius(target))
            assertEquals(4, detailed.withDetail(false).radius(target))
            assertEquals(32, detailed.withDetail(false).withDetail(true).radius(target))
        }
    }
}
