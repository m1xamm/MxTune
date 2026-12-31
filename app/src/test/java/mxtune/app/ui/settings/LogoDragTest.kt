package mxtune.app.ui.settings

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LogoDragTest {
    private val right = Offset(48f, 0f)
    private val bottom = Offset(0f, 48f)
    private val left = Offset(-48f, 0f)
    private val top = Offset(0f, -48f)

    @Test
    fun clockwiseTurnsAccumulatePastOneRevolution() {
        val drag = LogoDrag(right, 48f)
        listOf(bottom, left, top, right, bottom).forEachIndexed { index, next ->
            assertEquals(90f * (index + 1), drag.move(next), 0.01f)
        }
    }

    @Test
    fun crossingTheAngleBoundaryUsesTheShortArc() {
        val drag = LogoDrag(Offset(-45f, -2f), 48f)
        assertTrue(drag.move(Offset(-45f, 2f)) in -6f..-4f)
    }

    @Test
    fun reversesAndPassesThroughTheHubWithoutFlipping() {
        val drag = LogoDrag(right, 48f)
        assertEquals(-90f, drag.move(top), 0.01f)
        assertEquals(0f, drag.move(right), 0.01f)
        assertEquals(0f, drag.move(Offset.Zero), 0.01f)
        assertEquals(0f, drag.move(left), 0.01f)
        assertEquals(0f, drag.move(Offset(100f, 0f)), 0.01f)
    }

    @Test
    fun aSwipeFromTheHubKeepsItsDirection() {
        val drag = LogoDrag(Offset.Zero, 48f)
        assertTrue(drag.move(Offset(-12f, 1f)) < 0f)
        assertEquals(-57.29578f, drag.move(left), 0.01f)
        assertEquals(57.29578f, LogoDrag(Offset.Zero, 48f).move(top), 0.01f)
    }

    @Test
    fun quickFlickAddsMomentumAndHoldingDropsIt() {
        assertEquals(900f, logoFlingSpeed(600f, 400f, 100), 0.01f)
        assertEquals(-900f, logoFlingSpeed(-600f, -400f, 100), 0.01f)
        assertEquals(600f, logoFlingSpeed(600f, -400f, 100), 0.01f)
        assertEquals(600f, logoFlingSpeed(600f, 400f, 450), 0.01f)
        assertEquals(0f, logoFlingSpeed(0f, 400f, 10), 0.01f)
        assertEquals(1800f, logoFlingSpeed(2400f, 400f, 80), 0.01f)
    }
}
