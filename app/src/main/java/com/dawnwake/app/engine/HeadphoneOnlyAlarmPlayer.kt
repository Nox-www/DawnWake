package com.dawnwake.app.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import com.dawnwake.app.R
import com.dawnwake.app.data.AlarmSoundPreset
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.sqrt

/**
 * 10 首高品质内置 WAV + 自定义 MP3 媒体通道播放器
 *
 * - 正式闹钟模式（allowSpeakerForPreview = false）：严格校验耳机在线，绝不通过手机扬声器外放；
 * - 试听模式（allowSpeakerForPreview = true）：无需连接耳机，方便直接选曲试听；
 * - 均通过 USAGE_MEDIA 播放，并提取音频能量包络实时驱动线性马达随旋律震动。
 */
class HeadphoneOnlyAlarmPlayer(
    private val context: Context,
    private val routeGuard: HeadphoneRouteGuard
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var playJob: Job? = null
    @Volatile
    private var mediaPlayer: MediaPlayer? = null
    private var focusRequest: AudioFocusRequest? = null

    fun currentMediaVolumePercent(): Int {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        return (cur * 100 / max).coerceIn(0, 100)
    }

    fun start(
        scope: CoroutineScope,
        preset: AlarmSoundPreset = AlarmSoundPreset.RHODES_DAWN,
        customAudioUri: String? = null,
        fadeInSeconds: Int = 25,
        autoVolumePercent: Int = 0,
        allowSpeakerForPreview: Boolean = false,
        onMelodyEnergy: ((Float) -> Unit)? = null
    ) {
        stop()
        if (!allowSpeakerForPreview && !routeGuard.isConnectedNow()) {
            Log.i(TAG, "No headphones detected; suppressing alarm audio completely.")
            return
        }

        if (!allowSpeakerForPreview && autoVolumePercent > 0 && routeGuard.isConnectedNow()) {
            runCatching {
                val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                val targetVol = (maxVol * autoVolumePercent / 100f).toInt().coerceIn(1, maxVol)
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
            }
        }

        val mediaAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(mediaAttributes)
            .setAcceptsDelayedFocusGain(false)
            .build()
        focusRequest = request
        audioManager.requestAudioFocus(request)

        playJob = scope.launch(Dispatchers.IO) {
            val useCustom = preset == AlarmSoundPreset.CUSTOM_MP3 && !customAudioUri.isNullOrBlank()
            val customUri = if (useCustom) runCatching { Uri.parse(customAudioUri) }.getOrNull() else null
            val rawRes = preset.rawResId ?: R.raw.sound_01_rhodes_dawn

            val player = MediaPlayer()
            var analysis: Job? = null
            mediaPlayer = player
            try {
                fun prepareSource(uri: Uri?) {
                    player.setAudioAttributes(mediaAttributes)
                    if (uri != null) {
                        player.setDataSource(context, uri)
                    } else {
                        context.resources.openRawResourceFd(rawRes).use {
                            player.setDataSource(it.fileDescriptor, it.startOffset, it.length)
                        }
                    }
                    player.isLooping = true
                    player.prepare()
                }

                val playingUri = try {
                    prepareSource(customUri)
                    customUri
                } catch (e: Exception) {
                    ensureActive()
                    if (customUri == null || allowSpeakerForPreview) throw e
                    Log.w(TAG, "Custom track unavailable; using built-in alarm.")
                    player.reset()
                    prepareSource(null)
                    null
                }
                ensureActive()
                if (!allowSpeakerForPreview && !routeGuard.isConnectedNow()) return@launch
                val initGain = if (allowSpeakerForPreview) 0.9f else alarmPlaybackGain(fadeInSeconds, 0L)
                player.setVolume(initGain, initGain)
                player.start()
                val startMs = SystemClock.elapsedRealtime()
                if (!allowSpeakerForPreview) Log.i(TAG, "Playback started at ${System.currentTimeMillis()}, fadeSeconds=$fadeInSeconds")

                // Analysis only enhances vibration. Never make playback wait for a decoder.
                val envelope = AtomicReference<FloatArray?>(null)
                if (onMelodyEnergy != null) {
                    analysis = launch(Dispatchers.IO) {
                        val values = withTimeoutOrNull(5_000L) {
                            if (playingUri != null) extractUriEnvelope(playingUri) else extractRawEnvelope(rawRes)
                        }
                        envelope.set(values)
                    }
                }

                while (isActive && player.isPlaying) {
                    if (!allowSpeakerForPreview && !routeGuard.isConnectedNow()) {
                        Log.i(TAG, "Headphones lost during alarm; stopping immediately.")
                        break
                    }
                    if (!allowSpeakerForPreview && fadeInSeconds > 0) {
                        val elapsed = SystemClock.elapsedRealtime() - startMs
                        val gain = alarmPlaybackGain(fadeInSeconds, elapsed)
                        player.setVolume(gain, gain)
                    }
                    if (onMelodyEnergy != null) {
                        val posMs = runCatching { player.currentPosition }.getOrDefault(0)
                        onMelodyEnergy(sampleEnvelopeAt(envelope.get(), posMs))
                    }
                    delay(60L)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Audio playback error", e)
            } finally {
                analysis?.cancel()
                onMelodyEnergy?.invoke(0f)
                releasePlayer(player)
                if (mediaPlayer === player) mediaPlayer = null
            }
        }
    }

    fun stop() {
        playJob?.cancel()
        playJob = null
        val mp = mediaPlayer
        mediaPlayer = null
        if (mp != null) releasePlayer(mp)
        focusRequest?.let { runCatching { audioManager.abandonAudioFocusRequest(it) } }
        focusRequest = null
    }

    private fun releasePlayer(player: MediaPlayer) {
        runCatching {
            if (player.isPlaying) player.stop()
            player.reset()
            player.release()
        }
    }

    private suspend fun extractRawEnvelope(rawRes: Int): FloatArray? {
        return try {
            val bytes = context.resources.openRawResource(rawRes).use { it.readBytes() }
            if (bytes.size <= 44) return null
            // 24kHz 16-bit mono WAV -> 50ms = 1200 samples = 2400 bytes
            val samplesPerBucket = 1200
            val totalSamples = (bytes.size - 44) / 2
            val bucketCount = (totalSamples / samplesPerBucket).coerceIn(1, 700)
            val result = FloatArray(bucketCount)
            var peak = 0.05f
            for (b in 0 until bucketCount) {
                currentCoroutineContext().ensureActive()
                var sumSq = 0.0
                val base = 44 + b * samplesPerBucket * 2
                for (i in 0 until samplesPerBucket) {
                    val idx = base + i * 2
                    if (idx + 1 >= bytes.size) break
                    val lo = bytes[idx].toInt() and 0xFF
                    val hi = bytes[idx + 1].toInt()
                    val sample = ((hi shl 8) or lo).toDouble() / 32768.0
                    sumSq += sample * sample
                }
                val rms = sqrt(sumSq / samplesPerBucket).toFloat()
                result[b] = rms
                if (rms > peak) peak = rms
            }
            FloatArray(bucketCount) { i -> (result[i] / peak).coerceIn(0f, 1f) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun extractUriEnvelope(uri: Uri): FloatArray? {
        val extractor = runCatching { MediaExtractor() }.getOrNull() ?: return null
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(context, uri, null)
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = f
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) return null
            extractor.selectTrack(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
            val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(format, null, null, 0)
                start()
            }

            val samplesPerBucket = (sampleRate * channels / 20).coerceAtLeast(256)
            val maxBuckets = 700
            val buckets = ArrayList<Float>(maxBuckets)
            var sumSq = 0.0
            var count = 0
            val bufInfo = MediaCodec.BufferInfo()
            var inputDone = false

            while (buckets.size < maxBuckets) {
                currentCoroutineContext().ensureActive()
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val size = extractor.readSampleData(inBuf, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(bufInfo, 5_000)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && bufInfo.size > 0) {
                        outBuf.position(bufInfo.offset)
                        outBuf.limit(bufInfo.offset + bufInfo.size)
                        val sb = outBuf.asShortBuffer()
                        while (sb.hasRemaining() && buckets.size < maxBuckets) {
                            val s = sb.get().toDouble() / 32768.0
                            sumSq += s * s
                            count++
                            if (count >= samplesPerBucket) {
                                buckets.add(sqrt(sumSq / count).toFloat())
                                sumSq = 0.0
                                count = 0
                            }
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((bufInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && inputDone) {
                    break
                }
            }
            if (buckets.isEmpty()) return null
            val peak = buckets.maxOrNull()?.coerceAtLeast(0.05f) ?: 1f
            FloatArray(buckets.size) { i -> (buckets[i] / peak).coerceIn(0f, 1f) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun sampleEnvelopeAt(envelope: FloatArray?, positionMs: Int): Float {
        if (envelope != null && envelope.isNotEmpty()) {
            val idx = ((positionMs / 50) % envelope.size).coerceIn(0, envelope.lastIndex)
            return envelope[idx]
        }
        val phase = (positionMs % 600) / 600f
        return ((1f - phase) * (1f - phase)).coerceIn(0.1f, 1f)
    }

    companion object {
        private const val TAG = "HeadphoneAlarmPlayer"
    }
}
