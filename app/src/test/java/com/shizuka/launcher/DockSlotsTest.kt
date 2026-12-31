package com.shizuka.launcher

import com.shizuka.launcher.data.DockSlot
import com.shizuka.launcher.data.DockSlots
import com.shizuka.launcher.ui.DockAction
import org.junit.Assert.assertEquals
import org.junit.Test

class DockSlotsTest {

    private val pinnedA = DockSlot.Pinned("com.a", "com.a.Main", "A")
    private val pinnedB = DockSlot.Pinned("com.b", "com.b.Main", "B")

    @Test
    fun normalizedPadsShortListsAndTruncatesLongLists() {
        val short = listOf(DockSlot.Builtin(DockAction.CAMERA))
        val padded = DockSlots.normalized(short)
        assertEquals(DockSlots.SLOT_COUNT, padded.size)
        assertEquals(DockSlot.Builtin(DockAction.CAMERA), padded[0])
        assertEquals(DockSlots.DEFAULT[1], padded[1])
        assertEquals(DockSlots.DEFAULT[4], padded[4])

        val long = List(8) { DockSlot.Builtin(DockAction.CAMERA) }
        assertEquals(DockSlots.SLOT_COUNT, DockSlots.normalized(long).size)
        assertEquals(DockSlots.normalized(emptyList()), DockSlots.DEFAULT)
    }

    @Test
    fun replaceOnlyTouchesValidSlot() {
        val replaced = DockSlots.replace(DockSlots.DEFAULT, 2, pinnedA)
        assertEquals(DockSlots.SLOT_COUNT, replaced.size)
        assertEquals(pinnedA, replaced[2])
        assertEquals(DockSlots.DEFAULT[0], replaced[0])
        assertEquals(DockSlots.DEFAULT[4], replaced[4])

        assertEquals(DockSlots.DEFAULT, DockSlots.replace(DockSlots.DEFAULT, -1, pinnedA))
        assertEquals(DockSlots.DEFAULT, DockSlots.replace(DockSlots.DEFAULT, 5, pinnedA))
        assertEquals(DockSlots.DEFAULT, DockSlots.replace(emptyList(), 9, pinnedA))
    }

    @Test
    fun moveShiftsSlotsAndRejectsInvalidIndices() {
        val start = DockSlots.replace(DockSlots.DEFAULT, 1, pinnedA)
        val movedRight = DockSlots.move(start, 1, 4)
        assertEquals(DockSlots.DEFAULT[2], movedRight[1])
        assertEquals(DockSlots.DEFAULT[3], movedRight[2])
        assertEquals(DockSlots.DEFAULT[4], movedRight[3])
        assertEquals(pinnedA, movedRight[4])

        val movedLeft = DockSlots.move(start, 4, 0)
        assertEquals(DockSlots.DEFAULT[4], movedLeft[0])
        assertEquals(DockSlots.DEFAULT[0], movedLeft[1])
        assertEquals(pinnedA, movedLeft[2])

        assertEquals(start, DockSlots.move(start, 1, 1))
        assertEquals(start, DockSlots.move(start, -1, 2))
        assertEquals(start, DockSlots.move(start, 2, 5))
    }

    @Test
    fun removePinnedRestoresDefaultBuiltinAtSameSlot() {
        val start = DockSlots.replace(DockSlots.DEFAULT, 2, pinnedB)
        val removed = DockSlots.removePinned(start, 2)
        assertEquals(DockSlots.DEFAULT[2], removed[2])
        assertEquals(start, DockSlots.removePinned(start, 1))
        assertEquals(start, DockSlots.removePinned(start, 8))
    }

    @Test
    fun indexOfPinnedAndRemovePinnedAppHandleDuplicates() {
        val start = DockSlots.replace(
            DockSlots.replace(DockSlots.DEFAULT, 0, pinnedA),
            3,
            pinnedB,
        )
        assertEquals(0, DockSlots.indexOfPinned(start, pinnedA.key))
        assertEquals(3, DockSlots.indexOfPinned(start, pinnedB.key))
        assertEquals(null, DockSlots.indexOfPinned(start, "com.c/com.c.Main"))

        val removed = DockSlots.removePinnedApp(start, pinnedA.key)
        assertEquals(DockSlots.DEFAULT[0], removed[0])
        assertEquals(pinnedB, removed[3])
        assertEquals(null, DockSlots.indexOfPinned(removed, pinnedA.key))
    }

    @Test
    fun pinMovesExistingAppToNewSlotWithoutDuplicates() {
        val start = DockSlots.replace(DockSlots.DEFAULT, 0, pinnedA)
        val moved = DockSlots.pin(start, 4, pinnedA)
        assertEquals(DockSlots.DEFAULT[0], moved[0])
        assertEquals(pinnedA, moved[4])

        val replaced = DockSlots.pin(moved, 2, pinnedB)
        assertEquals(pinnedA, replaced[4])
        assertEquals(pinnedB, replaced[2])
        assertEquals(DockSlots.DEFAULT[2], moved[2])

        assertEquals(start, DockSlots.pin(start, -1, pinnedB))
        assertEquals(start, DockSlots.pin(start, 5, pinnedB))
    }
}
