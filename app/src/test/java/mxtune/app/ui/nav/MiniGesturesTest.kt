package mxtune.app.ui.nav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MiniGesturesTest {
    private val settings = MiniGestures()

    @Test fun forwardSwipeGoesRightAndSingleTapStaysImmediate() {
        assertEquals(MiniAction.Next, settings[MiniGesture.direction(32f, 0f)].action)
        assertEquals(MiniAction.Previous, settings[MiniGesture.direction(-32f, 0f)].action)
        assertEquals(MiniAction.Open, settings[MiniGesture.Up].action)
        assertEquals(MiniAction.Hide, settings[MiniGesture.Down].action)
        assertEquals(MiniAction.Off, settings[MiniGesture.DoubleTap].action)
        assertEquals(MiniAction.Off, settings[MiniGesture.Hold].action)
    }

    @Test fun migratingOldPairKeepsThresholdsAndCustomActions() {
        val old = settings.bind(MiniGesture.Left, MiniBinding(MiniAction.Next, 58))
            .bind(MiniGesture.Right, MiniBinding(MiniAction.Previous, 22))
        val migrated = old.migrateSwipeDefaults()
        assertEquals(MiniBinding(MiniAction.Previous, 58), migrated[MiniGesture.Left])
        assertEquals(MiniBinding(MiniAction.Next, 22), migrated[MiniGesture.Right])
        val custom = old.bind(MiniGesture.Right, MiniBinding(MiniAction.PlayPause, 29))
        assertEquals(custom, custom.migrateSwipeDefaults())
    }

    @Test fun openActionHasNoHintRegardlessOfGesture() {
        val feedback = MiniGestureFeedback()
        for (gesture in MiniGesture.entries) {
            feedback.hint = MiniHint(MiniAction.Next, 0.5f, gesture)
            assertEquals(gesture, feedback.hint?.swipe)
            feedback.hint = MiniHint(MiniAction.Open, 1f, gesture)
            assertEquals(null, feedback.hint)
        }
    }

    @Test fun reverseDragCannotTriggerOppositeDirection() {
        val gesture = MiniGesture.direction(-25f, 4f)
        assertEquals(MiniGesture.Left, gesture)
        assertEquals(-40f, gesture.distance(40f, 2f), 0f)
        assertFalse(settings[gesture].triggers(gesture.distance(40f, 2f), 1100f, true, true))
        assertFalse(settings[gesture].triggers(30f, 1100f, true, true))
    }

    @Test fun hideAlwaysNeedsFullDistanceRegardlessOfDirection() {
        val changed = settings.bind(MiniGesture.Left, MiniBinding(MiniAction.Hide, 62))
        assertFalse(changed[MiniGesture.Left].triggers(61f, 1400f, true, false))
        assertTrue(changed[MiniGesture.Left].triggers(62f, 0f, false, true))
        assertEquals(32, changed[MiniGesture.Down].threshold)
    }

    @Test fun fastSwipeNeedsSpeedAndDistanceAndCanBeDisabled() {
        val next = settings[MiniGesture.Right]
        assertTrue(next.triggers(14f, 650f, true, false))
        assertFalse(next.triggers(14f, 650f, false, false))
        assertFalse(next.triggers(13f, 750f, true, false))
        assertFalse(next.triggers(16f, -750f, true, false))
        assertFalse(next.copy(action = MiniAction.Off).triggers(100f, 900f, true, false))
    }

    @Test fun thresholdsAreIndependentAndBounded() {
        val changed = settings.bind(MiniGesture.DoubleTap, MiniBinding(MiniAction.Next, 10))
            .bind(MiniGesture.Hold, MiniBinding(MiniAction.Previous, 1400))
            .bind(MiniGesture.Up, MiniBinding(MiniAction.Off, 200))
        assertEquals(150, changed[MiniGesture.DoubleTap].threshold)
        assertEquals(1000, changed[MiniGesture.Hold].threshold)
        assertEquals(96, changed[MiniGesture.Up].threshold)
        assertEquals(32, settings[MiniGesture.Up].threshold)
    }
}
