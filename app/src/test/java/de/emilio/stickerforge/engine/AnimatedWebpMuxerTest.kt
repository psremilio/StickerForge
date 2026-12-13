package de.emilio.stickerforge.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AnimatedWebpMuxerTest {

    private fun loadFixture(name: String): ByteArray {
        val stream = javaClass.classLoader?.getResourceAsStream(name)
            ?: error("Missing test fixture: $name")
        return stream.use { it.readBytes() }
    }

    @Test
    fun inspectStaticLossyAndLosslessWebpWithAlpha() {
        val lossy = loadFixture("frame_lossy_0.webp")
        val lossyInfo = AnimatedWebpMuxer.inspect(lossy)
        assertNotNull(lossyInfo)
        assertEquals(512, lossyInfo!!.width)
        assertEquals(512, lossyInfo.height)
        assertFalse(lossyInfo.isAnimated)
        assertTrue(lossyInfo.hasAlpha)
        assertEquals(1, lossyInfo.frameCount)

        val lossless = loadFixture("frame_lossless_0.webp")
        val losslessInfo = AnimatedWebpMuxer.inspect(lossless)
        assertNotNull(losslessInfo)
        assertEquals(512, losslessInfo!!.width)
        assertEquals(512, losslessInfo.height)
        assertFalse(losslessInfo.isAnimated)
        assertTrue(losslessInfo.hasAlpha)
        assertEquals(1, losslessInfo.frameCount)
    }

    @Test
    fun muxLossyTransparentFramesIntoValidAnimatedWebp() {
        val f0 = loadFixture("frame_lossy_0.webp")
        val f1 = loadFixture("frame_lossy_1.webp")

        val muxed = AnimatedWebpMuxer.mux(
            frames = listOf(
                EncodedWebpFrame(f0, 120),
                EncodedWebpFrame(f1, 120),
                EncodedWebpFrame(f0, 120),
                EncodedWebpFrame(f1, 120)
            ),
            canvasWidth = 512,
            canvasHeight = 512,
            loopCount = 0
        )

        val info = AnimatedWebpMuxer.inspect(muxed)
        assertNotNull(info)
        assertEquals(512, info!!.width)
        assertEquals(512, info.height)
        assertTrue(info.isAnimated)
        assertTrue(info.hasAlpha)
        assertEquals(4, info.frameCount)
        assertEquals(480, info.totalDurationMs)
        assertEquals(120, info.minFrameDurationMs)
        assertTrue(muxed.size <= AnimatedWebpMuxer.WHATSAPP_ANIMATED_MAX_BYTES)

        // Write artifact so external libwebp/Pillow/ffmpeg validator can also decode it
        val outFile = File("build/test-outputs/muxed_lossy_alpha.webp")
        outFile.parentFile?.mkdirs()
        outFile.writeBytes(muxed)
    }

    @Test
    fun muxLosslessTransparentFramesAndClampShortDuration() {
        val f0 = loadFixture("frame_lossless_0.webp")
        val f1 = loadFixture("frame_lossless_1.webp")

        val muxed = AnimatedWebpMuxer.mux(
            frames = listOf(
                EncodedWebpFrame(f0, 2), // below WhatsApp 8ms min -> must clamp to 8ms
                EncodedWebpFrame(f1, 90)
            )
        )
        val info = AnimatedWebpMuxer.inspect(muxed)
        assertNotNull(info)
        assertTrue(info!!.isAnimated)
        assertTrue(info.hasAlpha)
        assertEquals(2, info.frameCount)
        assertEquals(8, info.minFrameDurationMs)
        assertEquals(98, info.totalDurationMs)

        val outFile = File("build/test-outputs/muxed_lossless_alpha.webp")
        outFile.parentFile?.mkdirs()
        outFile.writeBytes(muxed)
    }

    @Test
    fun inspectRejectsCorruptBytes() {
        assertNull(AnimatedWebpMuxer.inspect(byteArrayOf(1, 2, 3, 4)))
        assertNull(AnimatedWebpMuxer.inspect("NOT_A_WEBP_HEADER_12345678".toByteArray()))
    }
}
