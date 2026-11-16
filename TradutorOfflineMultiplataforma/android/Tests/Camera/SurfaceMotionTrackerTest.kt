package br.edu.tradutoroffline.features.camera

import org.junit.Assert.*
import org.junit.Test

class SurfaceMotionTrackerTest {
    private val width = 160
    private val height = 128
    private fun texture(): IntArray {
        val random = java.util.Random(42)
        return IntArray(width*height) { random.nextInt(256) }
    }
    private fun frame(pixels: IntArray) = SurfaceMotionTracker.Frame(width,height,pixels)
    @Test fun followsSurfaceTranslationWithoutAnyOcr() {
        val tracker = SurfaceMotionTracker()
        val pixels = texture()
        assertNull(tracker.update(frame(pixels)))
        val shifted = IntArray(pixels.size) { i ->
            val x=i%width-4; val y=i/width-3
            if(x in 0 until width && y in 0 until height) pixels[y*width+x] else 0
        }
        val motion = requireNotNull(tracker.update(frame(shifted)))
        val result = motion.map(Vertex(70f,60f))
        assertEquals(74f,result.x,0.5f)
        assertEquals(63f,result.y,0.5f)
    }
    @Test fun staticSurfaceKeepsItsPosition() {
        val tracker=SurfaceMotionTracker(); val pixels=texture()
        tracker.update(frame(pixels))
        val result=requireNotNull(tracker.update(frame(pixels))).map(Vertex(70f,60f))
        assertEquals(70f,result.x,0.1f); assertEquals(60f,result.y,0.1f)
    }
    @Test fun blankOrUnrelatedSceneDoesNotInventAnAnchor() {
        val tracker=SurfaceMotionTracker()
        tracker.update(frame(texture()))
        assertNull(tracker.update(frame(IntArray(width*height))))
        assertNull(tracker.update(frame(IntArray(width*height))))
        tracker.reset()
        assertNull(tracker.update(frame(texture())))
    }
}
