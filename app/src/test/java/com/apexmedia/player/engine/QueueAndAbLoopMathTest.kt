package com.apexmedia.player.engine

import com.apexmedia.player.core.model.AbLoopState
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.MediaType
import com.apexmedia.player.core.model.StorageSource
import com.apexmedia.player.engine.playback.QueueMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class QueueAndAbLoopMathTest {

    private fun sampleTrack(idx: Int): MediaItem = MediaItem(
        id = "track_$idx",
        uri = "content://media/external/audio/media/$idx",
        title = "Track $idx",
        displayName = "track_$idx.flac",
        mediaType = MediaType.AUDIO,
        storageSource = StorageSource.MEDIA_STORE,
        durationMs = 180_000L
    )

    @Test
    fun abLoopState_enforcesValidBoundsAndLoopTriggers() {
        var ab = AbLoopState()
        assertFalse(ab.isActive)

        ab = ab.setPointA(10_000L)
        assertFalse(ab.isActive)
        assertEquals(10_000L, ab.pointAMs)

        // Setting B <= A automatically expands to A + 500ms so loop never deadlocks
        val guarded = ab.setPointB(8_000L)
        assertTrue(guarded.isActive)
        assertEquals(10_500L, guarded.pointBMs)

        ab = ab.setPointB(25_000L)
        assertTrue(ab.isActive)
        assertFalse(ab.shouldLoopAt(24_999L))
        assertTrue(ab.shouldLoopAt(25_000L))
        assertTrue(ab.shouldLoopAt(25_200L))

        val cleared = ab.clear()
        assertFalse(cleared.isActive)
        assertFalse(cleared.shouldLoopAt(25_000L))
    }

    @Test
    fun queueMath_playNextMoveRemoveAndShuffleKeepActivePointerConsistent() {
        val base = (1..5).map { sampleTrack(it) }

        // Play Next inserts right after currentIndex (1 -> index 2)
        val extra = sampleTrack(99)
        val (withNext, idxAfterNext) = QueueMath.insertPlayNext(base, currentIndex = 1, item = extra)
        assertEquals(1, idxAfterNext)
        assertEquals("track_99", withNext[2].id)
        assertEquals(6, withNext.size)

        // Move active item (1 -> 4): active index tracks moved item to 4
        val (movedActive, idxAfterMoveActive) = QueueMath.moveItem(base, currentIndex = 1, fromIndex = 1, toIndex = 4)
        assertEquals(4, idxAfterMoveActive)
        assertEquals("track_2", movedActive[4].id)

        // Move item before active to after active (0 -> 3): active index shifts left (2 -> 1)
        val (movedAcross, idxAcross) = QueueMath.moveItem(base, currentIndex = 2, fromIndex = 0, toIndex = 3)
        assertEquals(1, idxAcross)
        assertEquals("track_3", movedAcross[idxAcross].id)

        // Remove item before active shifts active index down
        val (afterRemove, idxAfterRemove) = QueueMath.removeItem(base, currentIndex = 3, removeIndex = 1)
        assertEquals(2, idxAfterRemove)
        assertEquals("track_4", afterRemove[idxAfterRemove].id)

        // Shuffle keeps currently playing track at index 0 and preserves exact multiset
        val (shuffled, shufIdx) = QueueMath.shuffleKeepingCurrentFirst(base, currentIndex = 2, random = Random(42))
        assertEquals(0, shufIdx)
        assertEquals("track_3", shuffled[0].id)
        assertEquals(base.map { it.id }.toSet(), shuffled.map { it.id }.toSet())
    }

    @Test
    fun frameStepAndZoomPanClamp_behaveAccurately() {
        // 24fps = 42ms per frame
        assertEquals(10_042L, QueueMath.computeFrameStepPosition(10_000L, 60_000L, 24f, forward = true))
        assertEquals(9_958L, QueueMath.computeFrameStepPosition(10_000L, 60_000L, 24f, forward = false))

        // Unknown fps defaults to 30fps (33ms) and clamps at [0, duration]
        assertEquals(0L, QueueMath.computeFrameStepPosition(10L, 60_000L, 0f, forward = false))
        assertEquals(60_000L, QueueMath.computeFrameStepPosition(59_990L, 60_000L, 0f, forward = true))

        // Zoom clamped to [0.5x, 4.0x]; pan resets to 0 when zoom <= 1.0x and clamps when zoomed in
        val (z1, px1, py1) = QueueMath.clampZoomAndPan(0.8f, 500f, -500f, 1920f, 1080f)
        assertEquals(0.8f, z1, 0.001f)
        assertEquals(0f, px1, 0.001f)
        assertEquals(0f, py1, 0.001f)

        // At 2.0x on 1920x1080 -> maxPanX = 960, maxPanY = 540
        val (z2, px2, py2) = QueueMath.clampZoomAndPan(2.0f, 2000f, -2000f, 1920f, 1080f)
        assertEquals(2.0f, z2, 0.001f)
        assertEquals(960f, px2, 0.001f)
        assertEquals(-540f, py2, 0.001f)
    }
}
