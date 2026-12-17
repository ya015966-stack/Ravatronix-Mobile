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
import java.io.Closeable
import java.io.FileDescriptor
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Encodes incoming camera bitmaps as H.264 and stores the MP4 locally through MediaStore.
 * Frames are expected to be delivered serially by the camera WebSocket callback.
 */
class LocalMp4Recorder(
    private val context: Context,
    private val width: Int,
    private val height: Int
) : Closeable {
    private val lock = Any()
    private val stopped = AtomicBoolean(false)
    private var codec: MediaCodec? = null
    private var muxer: MediaMuxer? = null
    private var outputUri: Uri? = null
    private var fileDescriptor: android.os.ParcelFileDescriptor? = null
    private var trackIndex = -1
    private var muxerStarted = false
    private var startTimeNs = 0L
    private var lastPresentationTimeUs = -1L
    private var outputFinalized = false

    fun start(): LocalMp4Recorder = synchronized(lock) {
        check(codec == null) { "ضبط‌کننده قبلاً شروع شده است." }
        require(width > 0 && height > 0 && width % 2 == 0 && height % 2 == 0) {
            "ابعاد تصویر باید مثبت و زوج باشند."
        }

        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "Ravatronix_${System.currentTimeMillis()}.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Ravatronix")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val uri = requireNotNull(
            context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
        ) { "ساخت فایل ویدئو در حافظه گوشی ممکن نشد." }
        outputUri = uri

        try {
            val descriptor = requireNotNull(context.contentResolver.openFileDescriptor(uri, "w")) {
                "باز کردن فایل ویدئو ممکن نشد."
            }
            fileDescriptor = descriptor
            val encoder = createAvcEncoder()
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, 2_000_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, 15)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
            }
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()
            codec = encoder
            muxer = MediaMuxer(descriptor.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            startTimeNs = System.nanoTime()
            this
        } catch (error: Throwable) {
            cleanup(deleteIncomplete = true)
            throw error
        }
    }

    fun writeFrame(bitmap: Bitmap, timestampNs: Long = System.nanoTime()) = synchronized(lock) {
        val encoder = codec ?: return@synchronized
        check(!stopped.get()) { "ضبط ویدئو پایان یافته است." }
        require(bitmap.width == width && bitmap.height == height) {
            "ابعاد فریم با تنظیمات ضبط سازگار نیست."
        }

        val inputIndex = encoder.dequeueInputBuffer(10_000)
        if (inputIndex < 0) return@synchronized

        val image = encoder.getInputImage(inputIndex)
        if (image == null) {
            encoder.queueInputBuffer(inputIndex, 0, 0, presentationTime(timestampNs), 0)
            return@synchronized
        }

        try {
            val i420 = Yuv420Converter.fromBitmap(bitmap)
            val planes = image.planes
            copyPlane(i420, 0, planes[0].buffer, planes[0].rowStride, planes[0].pixelStride, width, height)
            val chromaSize = width * height / 4
            copyPlane(i420, width * height, planes[1].buffer, planes[1].rowStride, planes[1].pixelStride, width / 2, height / 2)
            copyPlane(i420, width * height + chromaSize, planes[2].buffer, planes[2].rowStride, planes[2].pixelStride, width / 2, height / 2)
            val pts = presentationTime(timestampNs)
            image.close()
            encoder.queueInputBuffer(inputIndex, 0, width * height * 3 / 2, pts, 0)
        } catch (error: Throwable) {
            image.close()
            encoder.queueInputBuffer(inputIndex, 0, 0, presentationTime(timestampNs), 0)
            throw error
        }
        drainEncoder(encoder, endOfStream = false)
    }

    fun stop(): Uri? = synchronized(lock) {
        if (!stopped.compareAndSet(false, true)) return@synchronized outputUri
        val encoder = codec
        if (encoder != null) {
            try {
                var inputIndex = encoder.dequeueInputBuffer(10_000)
                var attempts = 0
                while (inputIndex < 0 && attempts++ < 50) inputIndex = encoder.dequeueInputBuffer(10_000)
                if (inputIndex >= 0) {
                    encoder.queueInputBuffer(
                        inputIndex, 0, 0,
                        if (lastPresentationTimeUs < 0) 0 else lastPresentationTimeUs + 1,
                        MediaCodec.BUFFER_FLAG_END_OF_STREAM
                    )
                }
                drainEncoder(encoder, endOfStream = true)
                encoder.stop()
            } finally {
                encoder.release()
                codec = null
            }
        }
        finalizeOutput()
        outputUri
    }

    override fun close() {
        stop()
    }

    private fun presentationTime(timestampNs: Long): Long {
        val candidate = ((timestampNs - startTimeNs).coerceAtLeast(0L)) / 1_000L
        val next = maxOf(candidate, lastPresentationTimeUs + 1L)
        lastPresentationTimeUs = next
        return next
    }

    private fun drainEncoder(encoder: MediaCodec, endOfStream: Boolean) {
        val info = MediaCodec.BufferInfo()
        var attempts = 0
        while (true) {
            val outputIndex = encoder.dequeueOutputBuffer(info, if (endOfStream) 10_000 else 0)
            when {
                outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream || attempts++ > 50) return
                }
                outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    check(!muxerStarted) { "قالب خروجی رمزگذار دوباره تغییر کرد." }
                    trackIndex = requireNotNull(muxer).addTrack(encoder.outputFormat)
                    requireNotNull(muxer).start()
                    muxerStarted = true
                }
                outputIndex >= 0 -> {
                    val output = encoder.getOutputBuffer(outputIndex)
                    if (output != null && info.size > 0 && muxerStarted &&
                        info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0
                    ) {
                        output.position(info.offset)
                        output.limit(info.offset + info.size)
                        requireNotNull(muxer).writeSampleData(trackIndex, output, info)
                    }
                    val eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    encoder.releaseOutputBuffer(outputIndex, false)
                    if (eos) return
                }
            }
        }
    }

    private fun finalizeOutput() {
        try {
            if (muxerStarted) {
                muxer?.stop()
                outputFinalized = true
            }
        } finally {
            muxer?.release()
            muxer = null
            fileDescriptor?.close()
            fileDescriptor = null
            if (outputFinalized) {
                val values = ContentValues().apply {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                context.contentResolver.update(requireNotNull(outputUri), values, null, null)
            } else {
                cleanup(deleteIncomplete = true)
            }
        }
    }

    private fun cleanup(deleteIncomplete: Boolean) {
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        codec = null
        runCatching { muxer?.release() }
        muxer = null
        runCatching { fileDescriptor?.close() }
        fileDescriptor = null
        if (deleteIncomplete) outputUri?.let { runCatching { context.contentResolver.delete(it, null, null) } }
    }

    private fun createAvcEncoder(): MediaCodec {
        val info = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.firstOrNull { codecInfo ->
            codecInfo.isEncoder &&
                codecInfo.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true) } &&
                codecInfo.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).colorFormats
                    .contains(MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
        } ?: throw IllegalStateException("رمزگذار H.264 سازگار روی گوشی پیدا نشد.")
        return MediaCodec.createByCodecName(info.name)
    }

    private fun copyPlane(
        source: ByteArray,
        sourceOffset: Int,
        destination: java.nio.ByteBuffer,
        rowStride: Int,
        pixelStride: Int,
        planeWidth: Int,
        planeHeight: Int
    ) {
        for (row in 0 until planeHeight) {
            for (column in 0 until planeWidth) {
                val sourceIndex = sourceOffset + row * planeWidth + column
                destination.put(row * rowStride + column * pixelStride, source[sourceIndex])
            }
        }
    }
}
