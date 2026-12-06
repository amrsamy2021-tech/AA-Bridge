package dev.caraalink.hub.ui.aa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AaBarPositionTest {

    private val room = AaBarPosition.Room.of(areaWidth = 1280, areaHeight = 720, viewWidth = 800, viewHeight = 130, safeRightPx = 28)

    @Test
    fun roomLeavesTheOverscanFree() {
        assertEquals(AaBarPosition.Room(452, 590), room)
        assertEquals(AaBarPosition.Room(0, 0), AaBarPosition.Room.of(100, 50, 200, 80, 28))
    }

    @Test
    fun offsetAndBackAreTheSamePlace() {
        val p = AaBarPosition(0.5f, 0.25f)
        val (left, top) = p.offsetPx(room)
        assertEquals(226 to 148, left to top)
        assertEquals(p.x, AaBarPosition.fromOffset(left.toFloat(), top.toFloat(), room).x, 0.01f)
    }

    @Test
    fun dragsAreClampedToTheScreen() {
        assertEquals(AaBarPosition(0f, 1f), AaBarPosition.fromOffset(-90f, 2000f, room))
        assertEquals(AaBarPosition(1f, 0f), AaBarPosition.fromOffset(5000f, -1f, room))
    }

    @Test
    fun flipSnapsToTheOtherSideAtTheSameHeight() {
        assertEquals(AaBarPosition(1f, 0.4f), AaBarPosition(0.2f, 0.4f).flipped())
        assertEquals(AaBarPosition(0f, 0.4f), AaBarPosition(0.8f, 0.4f).flipped())
        assertEquals(AaBarSide.RIGHT, AaBarPosition(0.8f, 0f).side)
    }

    @Test
    fun aResizedBarKeepsTheEdgeOnItsSide() {
        assertEquals("left side: the left edge stays", 300f, AaBarPosition.keepEdge(300f, 800, 860, AaBarSide.LEFT), 0f)
        assertEquals("right side: the right edge stays", 240f, AaBarPosition.keepEdge(300f, 800, 860, AaBarSide.RIGHT), 0f)
        assertEquals("folding to a chip on the right moves it right", 1000f,
            AaBarPosition.keepEdge(300f, 800, 100, AaBarSide.RIGHT), 0f)
    }

    @Test
    fun savedTextRoundTripsAndBadTextIsIgnored() {
        assertEquals(AaBarPosition(0.3f, 0.7f), AaBarPosition.decode(AaBarPosition(0.3f, 0.7f).encode()))
        assertEquals(AaBarPosition(1f, 0f), AaBarPosition.decode("4,-2"))
        assertNull(AaBarPosition.decode("left"))
        assertNull(AaBarPosition.decode(null))
    }
}
