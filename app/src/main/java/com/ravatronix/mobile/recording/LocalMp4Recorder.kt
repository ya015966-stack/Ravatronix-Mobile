package com.ravatronix.mobile.recording

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

class LocalMp4Recorder(private val context: Context) {
    private var codec: MediaCodec? = null
    private var muxer: MediaMuxer? = null
    private var muxerStarted = false
    private var trackIndex = -1
    private var outputUri: Uri? = null
    private var outputFile: File? = null
    private var descriptor: android.os.ParcelFileDescriptor? = null
    private var recording = false
    private var width = 0
    private var height = 0
    private var lastPresentationTimeUs = -1L
    private val bufferInfo = MediaCodec.BufferInfo()

    @Synchronized
    fun start(frameWidth: Int, frameHeight: Int) {
        check(!recording) { "ضبط از قبل فعال است." }
        require(frameWidth > 0 && frameHeight > 0 && frameWidth % 2 == 0 && frameHeight % 2 == 0) {
            "ابعاد ویدئو باید مثبت و زوج باشند."
        }
        width = frameWidth
        height = frameHeight
        try {
            createOutput()
            val encoderInfo = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.firstOrNull { info ->
                info.isEncoder && info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, true) } &&
                    info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).colorFormats
                        .contains(MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            } ?: throw IOException("کدک H.264 سازگار روی این گوشی پیدا نشد.")

            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, 1_800_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, 15)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
            }
            codec = MediaCodec.createByCodecName(encoderInfo.name).also {
                it.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                it.start()
            }
            recording = true
            lastPresentationTimeUs = -1L
        } catch (error: Throwable) {
            releaseResources(deleteOutput = true)
            throw error
        }
    }

    @Synchronized
    fun offerFrame(bitmap: Bitmap, presentationTimeUs: Long) {
        if (!recording) return
        if (bitmap.width != width || bitmap.height != height) return
        val encoder = codec ?: return
        val inputIndex = encoder.dequeueInputBuffer(10_000)
        if (inputIndex < 0) return

        val image = encoder.getInputImage(inputIndex)
        if (image == null || image.planes.size < 3) {
            encoder.queueInputBuffer(inputIndex, 0, 0, presentationTimeUs, 0)
            throw IOException("ورودی تصویری کدک H.264 در دسترس نیست.")
        }

        val i420 = Yuv420Converter.fromBitmap(bitmap)
        writePlane(image.planes[0], i420, 0, width, height)
        val chromaSize = width * height / 4
        writePlane(image.planes[1], i420, width * height, width / 2, height / 2)
        writePlane(image.planes[2], i420, width * height + chromaSize, width / 2, height / 2)
        image.close()

        val safePts = presentationTimeUs.coerceAtLeast(lastPresentationTimeUs + 1L)
        lastPresentationTimeUs = safePts
        encoder.queueInputBuffer(inputIndex, 0, 0, safePts, 0)
        drainEncoder(endOfStream = false)
    }

    @Synchronized
    fun stop(): Uri? {
        if (!recording) return null
        recording = false
        try {
            val encoder = codec ?: throw IOException("کدک ضبط فعال نیست.")
            val inputIndex = encoder.dequeueInputBuffer(10_000)
            if (inputIndex >= 0) {
                encoder.queueInputBuffer(
                    inputIndex, 0, 0,
                    (lastPresentationTimeUs + 1L).coerceAtLeast(0L),
                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                )
            }
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
            while (System.nanoTime() < deadline) {
                if (drainEncoder(endOfStream = true)) break
            }
            if (!muxerStarted) throw IOException("هیچ فریم ویدئویی برای ذخیره دریافت نشد.")
            muxer?.stop()
            muxerStarted = false
            val result = outputUri
            if (Build.VERSION.SDK_INT >= 29 && result != null) {
                val values = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
                context.contentResolver.update(result, values, null, null)
            }
            releaseResources(deleteOutput = false)
            return result
        } catch (error: Throwable) {
            releaseResources(deleteOutput = true)
            throw error
        }
    }

    @Synchronized
    fun cancel() {
        recording = false
        releaseResources(deleteOutput = true)
    }

    private fun createOutput() {
        val name = "Ravatronix_${System.currentTimeMillis()}.mp4"
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Ravatronix")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            outputUri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("ساخت فایل ویدئو در حافظه گوشی ممکن نشد.")
            descriptor = context.contentResolver.openFileDescriptor(outputUri!!, "w")
                ?: throw IOException("باز کردن فایل ویدئو ممکن نشد.")
            muxer = MediaMuxer(descriptor!!.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        } else {
            val directory = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "Ravatronix")
            if (!directory.exists() && !directory.mkdirs()) throw IOException("ساخت پوشه ویدئو ممکن نشد.")
            outputFile = File(directory, name)
            muxer = MediaMuxer(outputFile!!.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        }
    }

    private fun writePlane(
        plane: android.media.Image.Plane,
        source: ByteArray,
        sourceOffset: Int,
        planeWidth: Int,
        planeHeight: Int
    ) {
        val target = plane.buffer
        target.clear()
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        for (row in 0 until planeHeight) {
            for (column in 0 until planeWidth) {
                val targetIndex = row * rowStride + column * pixelStride
                if (targetIndex < target.capacity()) {
                    target.put(targetIndex, source[sourceOffset + row * planeWidth + column])
                }
            }
        }
    }

    /** Returns true after an end-of-stream buffer is drained. */
    private fun drainEncoder(endOfStream: Boolean): Boolean {
        val encoder = codec ?: return false
        while (true) {
            when (val index = encoder.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000 else 0)) {
                MediaCodec.INFO_TRY_AGAIN_LATER -> return false
                MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    check(!muxerStarted) { "فرمت خروجی کدک دوباره تغییر کرد." }
                    trackIndex = muxer!!.addTrack(encoder.outputFormat)
                    muxer!!.start()
                    muxerStarted = true
                }
                else -> if (index >= 0) {
                    val encoded = encoder.getOutputBuffer(index)
                    if (bufferInfo.size > 0 && muxerStarted && encoded != null) {
                        encoded.position(bufferInfo.offset)
                        encoded.limit(bufferInfo.offset + bufferInfo.size)
                        muxer!!.writeSampleData(trackIndex, encoded, bufferInfo)
                    }
                    val eos = bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    encoder.releaseOutputBuffer(index, false)
                    if (eos) return true
                }
            }
        }
    }

    private fun releaseResources(deleteOutput: Boolean) {
        try { codec?.stop() } catch (_: Throwable) {}
        try { codec?.release() } catch (_: Throwable) {}
        codec = null
        if (muxerStarted) {
            try { muxer?.stop() } catch (_: Throwable) {}
        }
        try { muxer?.release() } catch (_: Throwable) {}
        muxer = null
        muxerStarted = false
        try { descriptor?.close() } catch (_: Throwable) {}
        descriptor = null
        if (deleteOutput) {
            outputUri?.let { context.contentResolver.delete(it, null, null) }
            outputFile?.delete()
        }
        outputUri = null
        outputFile = null
        trackIndex = -1
    }
}
