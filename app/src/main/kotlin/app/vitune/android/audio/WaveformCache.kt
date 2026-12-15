package app.vitune.android.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.LruCache
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheSpan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt

data class WaveformData(
    val mediaId: String,
    val durationMs: Long,
    val peaks: FloatArray,
    val beatTimesMs: LongArray,
    val zeroCrossingTimesMs: LongArray
) {
    /**
     * Downsamples or samples [peaks] strictly at the requested [barCount] for the visible
     * `[viewStartMs, viewEndMs]` viewport so Canvas drawing stays O(viewportBars).
     */
    fun sampleViewport(viewStartMs: Long, viewEndMs: Long, barCount: Int): FloatArray {
        if (peaks.isEmpty() || durationMs <= 0L || barCount <= 0) return FloatArray(0)
        val out = FloatArray(barCount)
        val spanMs = (viewEndMs - viewStartMs).coerceAtLeast(1L).toDouble()
        val lastIdx = peaks.size - 1
        for (i in 0 until barCount) {
            val t0 = viewStartMs + (i.toDouble() / barCount) * spanMs
            val t1 = viewStartMs + ((i + 1).toDouble() / barCount) * spanMs
            val idx0 = ((t0 / durationMs) * lastIdx).toInt().coerceIn(0, lastIdx)
            val idx1 = ((t1 / durationMs) * lastIdx).toInt().coerceIn(idx0, lastIdx)
            var maxPeak = 0f
            for (j in idx0..idx1) {
                if (peaks[j] > maxPeak) maxPeak = peaks[j]
            }
            out[i] = maxPeak
        }
        return out
    }

    fun snapToZeroCrossing(targetMs: Long, maxWindowMs: Long = 28L): Long {
        return nearestInSorted(zeroCrossingTimesMs, targetMs, maxWindowMs) ?: targetMs
    }

    fun snapToBeat(targetMs: Long, maxWindowMs: Long = 180L): Long {
        return nearestInSorted(beatTimesMs, targetMs, maxWindowMs) ?: targetMs
    }

    private fun nearestInSorted(arr: LongArray, target: Long, maxWindow: Long): Long? {
        if (arr.isEmpty()) return null
        val idx = arr.binarySearch(target)
        if (idx >= 0) return arr[idx]
        val ins = -(idx + 1)
        var best: Long? = null
        var bestDist = maxWindow + 1L
        if (ins > 0) {
            val d = abs(arr[ins - 1] - target)
            if (d < bestDist) {
                bestDist = d
                best = arr[ins - 1]
            }
        }
        if (ins < arr.size) {
            val d = abs(arr[ins] - target)
            if (d < bestDist) {
                best = arr[ins]
            }
        }
        return best
    }
}

object WaveformCache {
    private const val TARGET_BINS = 1024
    private const val DISK_MAGIC = 0x57463031 // "WF01"
    private val memoryCache = LruCache<String, WaveformData>(12)

    fun getMemoryCached(mediaId: String): WaveformData? = memoryCache.get(mediaId)

    suspend fun getOrCompute(
        context: Context,
        cache: Cache?,
        mediaId: String,
        localUri: Uri?,
        contentLength: Long?,
        durationMs: Long
    ): WaveformData? = withContext(Dispatchers.IO) {
        if (durationMs <= 0L) return@withContext null
        memoryCache.get(mediaId)?.let { return@withContext it }

        val diskFile = diskCacheFile(context, mediaId)
        readFromDisk(diskFile, mediaId)?.let {
            memoryCache.put(mediaId, it)
            return@withContext it
        }

        val decoded = runCatching {
            decodeAudio(context, cache, mediaId, localUri, contentLength, durationMs)
        }.getOrNull() ?: return@withContext null

        memoryCache.put(mediaId, decoded)
        runCatching { writeToDisk(diskFile, decoded) }
        decoded
    }

    private fun diskCacheFile(context: Context, mediaId: String): File {
        val dir = File(context.cacheDir, "waveforms").apply { mkdirs() }
        val safe = mediaId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(dir, "$safe.wf")
    }

    private fun readFromDisk(file: File, mediaId: String): WaveformData? {
        if (!file.exists()) return null
        return runCatching {
            DataInputStream(file.inputStream().buffered()).use { dis ->
                if (dis.readInt() != DISK_MAGIC) return null
                val durationMs = dis.readLong()
                val peakCount = dis.readInt().coerceIn(0, 4096)
                val peaks = FloatArray(peakCount) { dis.readFloat() }
                val beatCount = dis.readInt().coerceIn(0, 8192)
                val beats = LongArray(beatCount) { dis.readLong() }
                val zcCount = dis.readInt().coerceIn(0, 16384)
                val zcs = LongArray(zcCount) { dis.readLong() }
                WaveformData(mediaId, durationMs, peaks, beats, zcs)
            }
        }.getOrNull()
    }

    private fun writeToDisk(file: File, data: WaveformData) {
        DataOutputStream(file.outputStream().buffered()).use { dos ->
            dos.writeInt(DISK_MAGIC)
            dos.writeLong(data.durationMs)
            dos.writeInt(data.peaks.size)
            data.peaks.forEach { dos.writeFloat(it) }
            dos.writeInt(data.beatTimesMs.size)
            data.beatTimesMs.forEach { dos.writeLong(it) }
            dos.writeInt(data.zeroCrossingTimesMs.size)
            data.zeroCrossingTimesMs.forEach { dos.writeLong(it) }
        }
    }

    private fun decodeAudio(
        context: Context,
        cache: Cache?,
        mediaId: String,
        localUri: Uri?,
        contentLength: Long?,
        durationMs: Long
    ): WaveformData? {
        val extractor = MediaExtractor()
        var customDataSource: MediaDataSource? = null
        try {
            if (localUri != null && (localUri.scheme == "file" || localUri.scheme == "content")) {
                extractor.setDataSource(context, localUri, null)
            } else if (cache != null && contentLength != null && contentLength > 0L && cache.isCached(mediaId, 0L, contentLength)) {
                val spans = cache.getCachedSpans(mediaId).toList().sortedBy { it.position }
                if (spans.isEmpty()) return null
                customDataSource = CacheSpanMediaDataSource(spans, contentLength)
                extractor.setDataSource(customDataSource)
            } else {
                return null
            }

            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val trackFormat = extractor.getTrackFormat(i)
                val mime = trackFormat.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = trackFormat
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) return null
            extractor.selectTrack(audioTrackIndex)

            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            val sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
            } else 44100
            val channelCount = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
            } else 2

            val codec = MediaCodec.createDecoderByType(mime)
            val binSquares = DoubleArray(TARGET_BINS)
            val binCounts = IntArray(TARGET_BINS)
            val zeroCrossings = ArrayList<Long>(2048)
            var prevSampleSign = 0
            var lastZcMs = -100L

            try {
                codec.configure(format, null, null, 0)
                codec.start()
                val info = MediaCodec.BufferInfo()
                var inputDone = false
                var outputDone = false

                while (!outputDone) {
                    if (!inputDone) {
                        val inIdx = codec.dequeueInputBuffer(5_000L)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)
                            val sampleSize = if (inBuf != null) extractor.readSampleData(inBuf, 0) else -1
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(info, 5_000L)
                    if (outIdx >= 0) {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val totalShorts = shortBuf.remaining()
                            val frames = totalShorts / channelCount
                            val ptsMs = (info.presentationTimeUs / 1_000L).coerceAtLeast(0L)
                            val frameStep = (frames / 64).coerceAtLeast(1)

                            var frame = 0
                            while (frame < frames) {
                                val s = shortBuf.get(frame * channelCount).toInt()
                                val norm = s / 32768.0
                                val tMs = ptsMs + (frame * 1_000L) / sampleRate
                                val bin = ((tMs.toDouble() / durationMs) * (TARGET_BINS - 1)).toInt()
                                    .coerceIn(0, TARGET_BINS - 1)
                                binSquares[bin] += norm * norm
                                binCounts[bin]++

                                val sign = if (s > 128) 1 else if (s < -128) -1 else 0
                                if (sign != 0 && prevSampleSign != 0 && sign != prevSampleSign) {
                                    if (tMs - lastZcMs >= 18L && zeroCrossings.size < 16384) {
                                        zeroCrossings.add(tMs)
                                        lastZcMs = tMs
                                    }
                                }
                                if (sign != 0) prevSampleSign = sign
                                frame += frameStep
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            } finally {
                runCatching { codec.stop() }
                runCatching { codec.release() }
            }

            val peaks = FloatArray(TARGET_BINS)
            var globalMax = 0.001f
            for (i in 0 until TARGET_BINS) {
                val rms = if (binCounts[i] > 0) sqrt(binSquares[i] / binCounts[i]).toFloat() else 0f
                peaks[i] = rms
                if (rms > globalMax) globalMax = rms
            }
            for (i in 0 until TARGET_BINS) {
                peaks[i] = (peaks[i] / globalMax).coerceIn(0.05f, 1f)
            }

            val beats = detectBeats(peaks, durationMs)
            return WaveformData(
                mediaId = mediaId,
                durationMs = durationMs,
                peaks = peaks,
                beatTimesMs = beats,
                zeroCrossingTimesMs = zeroCrossings.toLongArray()
            )
        } finally {
            runCatching { extractor.release() }
            runCatching { customDataSource?.close() }
        }
    }

    private fun detectBeats(peaks: FloatArray, durationMs: Long): LongArray {
        if (peaks.size < 16 || durationMs <= 0L) return LongArray(0)
        val beats = ArrayList<Long>(512)
        var lastBeatMs = -300L
        val window = 6
        for (i in window until peaks.size - window) {
            var avg = 0f
            for (j in (i - window)..(i + window)) avg += peaks[j]
            avg /= (window * 2 + 1)
            val current = peaks[i]
            if (current > avg * 1.24f && current >= peaks[i - 1] && current >= peaks[i + 1]) {
                val tMs = (i.toLong() * durationMs) / (peaks.size - 1)
                if (tMs - lastBeatMs >= 260L) {
                    beats.add(tMs)
                    lastBeatMs = tMs
                }
            }
        }
        return beats.toLongArray()
    }
}

private class CacheSpanMediaDataSource(
    private val spans: List<CacheSpan>,
    private val totalLength: Long
) : MediaDataSource() {
    override fun getSize(): Long = totalLength

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position >= totalLength) return -1
        val span = spans.firstOrNull {
            it.isCached && it.file != null && position >= it.position && position < it.position + it.length
        } ?: return -1
        val file = span.file ?: return -1
        val spanOffset = position - span.position
        val available = (span.length - spanOffset).coerceAtMost(size.toLong()).toInt()
        if (available <= 0) return -1
        return RandomAccessFile(file, "r").use { raf ->
            raf.seek(spanOffset)
            raf.read(buffer, offset, available)
        }
    }

    override fun close() = Unit
}
