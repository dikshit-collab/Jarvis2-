package com.jarvis.app

import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer

// Turns RGB pictures into an MP4 with the phone's own video encoder. Called from sandbox.py.
class VideoWriter(path: String, private val width: Int, private val height: Int, private val fps: Int) {

    private val codec = MediaCodec.createEncoderByType("video/avc")
    private val muxer = MediaMuxer(path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    private val info = MediaCodec.BufferInfo()
    private var track = -1
    private var frame = 0L

    init {
        val f = MediaFormat.createVideoFormat("video/avc", width, height)
        f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
        f.setInteger(MediaFormat.KEY_BIT_RATE, (width * height * 5).coerceIn(1_000_000, 8_000_000))
        f.setInteger(MediaFormat.KEY_FRAME_RATE, fps)
        f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        codec.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
    }

    private fun inputSlot(): Int {
        var tries = 0
        while (tries++ < 500) {
            val i = codec.dequeueInputBuffer(10000)
            if (i >= 0) return i
            drain(false)
        }
        throw IllegalStateException("the video encoder stopped responding")
    }

    private fun time() = frame * 1_000_000L / fps

    fun addFrame(rgb: ByteArray) {
        require(rgb.size == width * height * 3) { "wrong frame size" }
        val i = inputSlot()
        val image = codec.getInputImage(i) ?: throw IllegalStateException("no encoder image")
        fill(image, rgb)
        codec.queueInputBuffer(i, 0, width * height * 3 / 2, time(), 0)
        frame++
        drain(false)
    }

    private fun fill(image: Image, rgb: ByteArray) {
        val planes = image.planes
        val y = planes[0].buffer
        val u = planes[1].buffer
        val v = planes[2].buffer
        for (row in 0 until height) {
            for (col in 0 until width) {
                val p = (row * width + col) * 3
                val r = rgb[p].toInt() and 255
                val g = rgb[p + 1].toInt() and 255
                val b = rgb[p + 2].toInt() and 255
                y.put(row * planes[0].rowStride + col * planes[0].pixelStride, (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).toByte())
                if (row % 2 == 0 && col % 2 == 0) {
                    u.put(row / 2 * planes[1].rowStride + col / 2 * planes[1].pixelStride, (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).toByte())
                    v.put(row / 2 * planes[2].rowStride + col / 2 * planes[2].pixelStride, (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).toByte())
                }
            }
        }
    }

    private fun drain(end: Boolean) {
        var waits = 0
        while (true) {
            val o = codec.dequeueOutputBuffer(info, if (end) 10000 else 0)
            if (o == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!end || waits++ > 500) return
            } else if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                track = muxer.addTrack(codec.outputFormat)
                muxer.start()
            } else if (o >= 0) {
                val buffer = codec.getOutputBuffer(o)!!
                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                if (info.size > 0 && track >= 0) muxer.writeSampleData(track, buffer, info)
                codec.releaseOutputBuffer(o, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
            }
        }
    }

    fun close() {
        val i = inputSlot()
        codec.queueInputBuffer(i, 0, 0, time(), MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        drain(true)
        codec.stop()
        codec.release()
        muxer.stop()
        muxer.release()
    }
}
