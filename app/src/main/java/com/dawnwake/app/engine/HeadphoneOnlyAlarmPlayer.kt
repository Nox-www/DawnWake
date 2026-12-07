package com.dawnwake.app.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.net.Uri
import android.util.Log
import com.dawnwake.app.data.AlarmSoundPreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * 仅耳机媒体通道闹钟播放器（支持 5 种内置柔和音色 + 自定义 MP3 导入 + 实时旋律能量输出）
 *
 * 1. 严格使用 AudioAttributes.USAGE_MEDIA（绝不使用 USAGE_ALARM，杜绝手机扬声器外放）。
 * 2. 启动前、播放循环中、耳机断开回调中三重校验，耳机一旦拔出或断开立即停播。
 * 3. 通过 onMelodyEnergy(0f..1f) 实时输出当前音频的旋律能量，驱动线性马达随旋律频率律动。
 */
class HeadphoneOnlyAlarmPlayer(
    private val context: Context,
    private val routeGuard: HeadphoneRouteGuard
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var playJob: Job? = null
    @Volatile
    private var audioTrack: AudioTrack? = null
    @Volatile
    private var mediaPlayer: MediaPlayer? = null
    private var focusRequest: AudioFocusRequest? = null

    fun isPlaying(): Boolean = playJob?.isActive == true

    /**
     * 获取当前媒体通道音量百分比（0..100），用于 UI 防呆提醒
     */
    fun currentMediaVolumePercent(): Int {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        return (cur * 100 / max).coerceIn(0, 100)
    }

    fun start(
        scope: CoroutineScope,
        preset: AlarmSoundPreset = AlarmSoundPreset.DAWN_CHIME,
        customAudioUri: String? = null,
        fadeInSeconds: Int = 25,
        autoVolumePercent: Int = 0,
        onMelodyEnergy: ((Float) -> Unit)? = null
    ) {
        stop()
        if (!routeGuard.isConnectedNow()) {
            Log.i(TAG, "No headphones detected; suppressing alarm audio completely.")
            return
        }

        // 若用户开启了仅耳机自动校准媒体音量，则在确认已连耳机后安全调整 STREAM_MUSIC
        if (autoVolumePercent > 0 && routeGuard.isConnectedNow()) {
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

        if (preset == AlarmSoundPreset.CUSTOM_MP3 && !customAudioUri.isNullOrBlank()) {
            startCustomAudio(
                scope = scope,
                uriString = customAudioUri,
                mediaAttributes = mediaAttributes,
                fadeInSeconds = fadeInSeconds,
                onMelodyEnergy = onMelodyEnergy
            )
        } else {
            val effectivePreset = if (preset == AlarmSoundPreset.CUSTOM_MP3) {
                AlarmSoundPreset.DAWN_CHIME
            } else {
                preset
            }
            startSynthesizedPreset(
                scope = scope,
                preset = effectivePreset,
                mediaAttributes = mediaAttributes,
                fadeInSeconds = fadeInSeconds,
                onMelodyEnergy = onMelodyEnergy
            )
        }
    }

    private fun startCustomAudio(
        scope: CoroutineScope,
        uriString: String,
        mediaAttributes: AudioAttributes,
        fadeInSeconds: Int,
        onMelodyEnergy: ((Float) -> Unit)?
    ) {
        playJob = scope.launch(Dispatchers.Default) {
            val uri = runCatching { Uri.parse(uriString) }.getOrNull()
            if (uri == null || !routeGuard.isConnectedNow()) return@launch

            // 异步预提取 MP3 旋律能量包络（免录音权限），失败时自动使用温和律动回落
            val envelope = if (onMelodyEnergy != null) {
                extractAudioEnvelope(uri)
            } else {
                null
            }

            val player = MediaPlayer()
            mediaPlayer = player
            try {
                player.setAudioAttributes(mediaAttributes)
                player.setDataSource(context, uri)
                player.isLooping = true
                player.prepare()

                if (!routeGuard.isConnectedNow()) return@launch
                player.setVolume(0.06f, 0.06f)
                player.start()

                val startMs = System.currentTimeMillis()
                val fadeMs = (fadeInSeconds.coerceAtLeast(1) * 1000L).toFloat()

                while (isActive && player.isPlaying) {
                    if (!routeGuard.isConnectedNow()) {
                        Log.i(TAG, "Headphones lost during MP3 playback; stopping immediately.")
                        break
                    }

                    val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
                    val gain = (elapsed / fadeMs).coerceIn(0.06f, 1f)
                    player.setVolume(gain, gain)

                    if (onMelodyEnergy != null) {
                        val posMs = runCatching { player.currentPosition }.getOrDefault(elapsed.toInt())
                        val energy = sampleEnvelopeAt(envelope, posMs)
                        onMelodyEnergy(energy)
                    }
                    delay(65L)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Custom MP3 playback failed, falling back to Dawn Chime", e)
                releaseMediaPlayer(player)
                mediaPlayer = null
                if (isActive && routeGuard.isConnectedNow()) {
                    playSynthesizedLoop(
                        preset = AlarmSoundPreset.DAWN_CHIME,
                        mediaAttributes = mediaAttributes,
                        fadeInSeconds = fadeInSeconds,
                        onMelodyEnergy = onMelodyEnergy
                    )
                }
            } finally {
                onMelodyEnergy?.invoke(0f)
                releaseMediaPlayer(player)
                if (mediaPlayer === player) mediaPlayer = null
            }
        }
    }

    private fun startSynthesizedPreset(
        scope: CoroutineScope,
        preset: AlarmSoundPreset,
        mediaAttributes: AudioAttributes,
        fadeInSeconds: Int,
        onMelodyEnergy: ((Float) -> Unit)?
    ) {
        playJob = scope.launch(Dispatchers.Default) {
            playSynthesizedLoop(preset, mediaAttributes, fadeInSeconds, onMelodyEnergy)
        }
    }

    private suspend fun playSynthesizedLoop(
        preset: AlarmSoundPreset,
        mediaAttributes: AudioAttributes,
        fadeInSeconds: Int,
        onMelodyEnergy: ((Float) -> Unit)?
    ) {
        val sampleRate = 44100
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val track = AudioTrack.Builder()
            .setAudioAttributes(mediaAttributes)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        audioTrack = track
        try {
            if (!routeGuard.isConnectedNow()) return
            track.play()

            val basePcm = synthesizePresetCycle(preset, sampleRate)
            val cycleSamples = basePcm.size
            val chunkSize = 2205 // 约 50ms 一个块，实时输出旋律能量给震动引擎
            val outBuf = ShortArray(chunkSize)

            var totalWrittenSamples = 0L
            val fadeSamples = (fadeInSeconds.coerceAtLeast(1) * sampleRate).toDouble()
            var offset = 0

            while (kotlinx.coroutines.currentCoroutineContext()[Job]?.isActive == true) {
                if (!routeGuard.isConnectedNow()) {
                    Log.i(TAG, "Headphones lost during synthesized playback; stopping immediately.")
                    break
                }

                val count = minOf(chunkSize, cycleSamples - offset)
                var sumSq = 0.0
                for (i in 0 until count) {
                    val raw = basePcm[offset + i]
                    val fadeGain = ((totalWrittenSamples + i).toDouble() / fadeSamples)
                        .coerceIn(0.06, 1.0)
                    val scaled = (raw * fadeGain).toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    outBuf[i] = scaled.toShort()
                    val norm = raw.toDouble() / Short.MAX_VALUE.toDouble()
                    sumSq += norm * norm
                }

                if (onMelodyEnergy != null && count > 0) {
                    val rms = sqrt(sumSq / count).toFloat()
                    // 放大到 [0, 1] 便于驱动马达随音符清晰起伏
                    val normalizedEnergy = (rms * 3.2f).coerceIn(0f, 1f)
                    onMelodyEnergy(normalizedEnergy)
                }

                val written = track.write(outBuf, 0, count)
                if (written < 0) break

                offset = (offset + count) % cycleSamples
                totalWrittenSamples += count
            }
        } catch (e: Exception) {
            Log.e(TAG, "Synthesized playback error", e)
        } finally {
            onMelodyEnergy?.invoke(0f)
            releaseTrack(track)
            if (audioTrack === track) audioTrack = null
        }
    }

    fun stop() {
        playJob?.cancel()
        playJob = null

        val track = audioTrack
        audioTrack = null
        if (track != null) releaseTrack(track)

        val mp = mediaPlayer
        mediaPlayer = null
        if (mp != null) releaseMediaPlayer(mp)

        focusRequest?.let { req ->
            runCatching { audioManager.abandonAudioFocusRequest(req) }
        }
        focusRequest = null
    }

    private fun releaseTrack(track: AudioTrack) {
        runCatching {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.pause()
                track.flush()
                track.stop()
            }
            track.release()
        }
    }

    private fun releaseMediaPlayer(player: MediaPlayer) {
        runCatching {
            if (player.isPlaying) player.stop()
            player.reset()
            player.release()
        }
    }

    /**
     * 免录音权限：用 MediaExtractor + MediaCodec 快速提取前 35 秒 MP3 的 20Hz 能量包络
     */
    private fun extractAudioEnvelope(uri: Uri): FloatArray? {
        val extractor = MediaExtractor()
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

            val samplesPerBucket = (sampleRate * channels / 20).coerceAtLeast(256) // 50ms 一格
            val maxBuckets = 700 // 最多分析 35 秒循环包络，控制在 ~200ms 内完成
            val buckets = ArrayList<Float>(maxBuckets)
            var bucketSumSq = 0.0
            var bucketCount = 0
            val bufInfo = MediaCodec.BufferInfo()
            var inputDone = false

            while (buckets.size < maxBuckets) {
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
                        val shortBuf = outBuf.asShortBuffer()
                        while (shortBuf.hasRemaining() && buckets.size < maxBuckets) {
                            val s = shortBuf.get().toDouble() / Short.MAX_VALUE.toDouble()
                            bucketSumSq += s * s
                            bucketCount++
                            if (bucketCount >= samplesPerBucket) {
                                buckets.add(sqrt(bucketSumSq / bucketCount).toFloat())
                                bucketSumSq = 0.0
                                bucketCount = 0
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
        } catch (e: Exception) {
            Log.w(TAG, "Envelope extraction skipped: ${e.message}")
            null
        } finally {
            runCatching { codec?.stop(); codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun sampleEnvelopeAt(envelope: FloatArray?, positionMs: Int): Float {
        if (envelope != null && envelope.isNotEmpty()) {
            val idx = ((positionMs / 50) % envelope.size).coerceIn(0, envelope.lastIndex)
            return envelope[idx]
        }
        // 兜底：温和的 100 BPM 旋律脉冲
        val phase = (positionMs % 600) / 600f
        return ((1f - phase) * (1f - phase)).coerceIn(0.1f, 1f)
    }

    private fun synthesizePresetCycle(preset: AlarmSoundPreset, sampleRate: Int): ShortArray {
        return when (preset) {
            AlarmSoundPreset.DAWN_CHIME -> synthesizeDawnChime(sampleRate)
            AlarmSoundPreset.FOREST_BIRDS -> synthesizeForestBirds(sampleRate)
            AlarmSoundPreset.WARM_PIANO -> synthesizeWarmPiano(sampleRate)
            AlarmSoundPreset.OCEAN_BREEZE -> synthesizeOceanBreeze(sampleRate)
            AlarmSoundPreset.SOFT_CLASSIC -> synthesizeSoftClassic(sampleRate)
            AlarmSoundPreset.CUSTOM_MP3 -> synthesizeDawnChime(sampleRate)
        }
    }

    private fun synthesizeDawnChime(sampleRate: Int): ShortArray {
        val total = sampleRate * 4
        val pcm = ShortArray(total)
        val notes = listOf(
            Triple(0.0, 523.25, 0.30),
            Triple(0.55, 659.25, 0.26),
            Triple(1.10, 783.99, 0.24),
            Triple(1.85, 587.33, 0.22),
            Triple(2.40, 1046.50, 0.16)
        )
        for (i in 0 until total) {
            val t = i.toDouble() / sampleRate
            var mix = 0.0
            for ((startSec, freq, gain) in notes) {
                val lt = t - startSec
                if (lt in 0.0..2.2) {
                    val env = (lt / 0.03).coerceAtMost(1.0) * exp(-lt * 2.1)
                    mix += (sin(2 * PI * freq * lt) + 0.22 * sin(4 * PI * freq * lt)) * env * gain
                }
            }
            pcm[i] = (mix * Short.MAX_VALUE * 0.72).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return pcm
    }

    private fun synthesizeForestBirds(sampleRate: Int): ShortArray {
        val total = sampleRate * 4
        val pcm = ShortArray(total)
        val chirps = listOf(
            Triple(0.20, 2400.0, 0.22),
            Triple(0.45, 2900.0, 0.18),
            Triple(1.30, 2100.0, 0.24),
            Triple(1.52, 2650.0, 0.20),
            Triple(1.74, 3150.0, 0.16),
            Triple(2.80, 2500.0, 0.20)
        )
        for (i in 0 until total) {
            val t = i.toDouble() / sampleRate
            var mix = 0.0
            for ((start, baseFreq, gain) in chirps) {
                val lt = t - start
                if (lt in 0.0..0.18) {
                    val env = sin(PI * lt / 0.18)
                    val glideFreq = baseFreq + 480.0 * sin(PI * lt / 0.18)
                    mix += sin(2 * PI * glideFreq * lt) * env * gain
                }
            }
            // 极轻的清晨暖风底衬
            mix += 0.03 * sin(2 * PI * 329.63 * t) * (0.5 + 0.5 * sin(2 * PI * 0.25 * t))
            pcm[i] = (mix * Short.MAX_VALUE * 0.75).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return pcm
    }

    private fun synthesizeWarmPiano(sampleRate: Int): ShortArray {
        val total = sampleRate * 4
        val pcm = ShortArray(total)
        // Fmaj7 -> G6 分解和弦
        val notes = listOf(
            Triple(0.00, 349.23, 0.28), // F4
            Triple(0.38, 440.00, 0.25), // A4
            Triple(0.76, 523.25, 0.24), // C5
            Triple(1.14, 659.25, 0.22), // E5
            Triple(2.00, 392.00, 0.28), // G4
            Triple(2.38, 493.88, 0.25), // B4
            Triple(2.76, 587.33, 0.24), // D5
            Triple(3.14, 659.25, 0.20)  // E5
        )
        for (i in 0 until total) {
            val t = i.toDouble() / sampleRate
            var mix = 0.0
            for ((start, freq, gain) in notes) {
                val lt = t - start
                if (lt in 0.0..1.8) {
                    val env = (lt / 0.018).coerceAtMost(1.0) * exp(-lt * 2.5)
                    val tone = sin(2 * PI * freq * lt) +
                        0.32 * sin(4 * PI * freq * lt) * exp(-lt * 3.0) +
                        0.10 * sin(6 * PI * freq * lt) * exp(-lt * 5.0)
                    mix += tone * env * gain
                }
            }
            pcm[i] = (mix * Short.MAX_VALUE * 0.65).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return pcm
    }

    private fun synthesizeOceanBreeze(sampleRate: Int): ShortArray {
        val total = sampleRate * 5
        val pcm = ShortArray(total)
        val rng = Random(42)
        var lowpass = 0.0
        for (i in 0 until total) {
            val t = i.toDouble() / sampleRate
            val white = rng.nextDouble(-1.0, 1.0)
            lowpass = 0.94 * lowpass + 0.06 * white
            // 5 秒一次温和海浪潮汐起伏
            val waveEnv = 0.25 + 0.75 * (0.5 - 0.5 * kotlin.math.cos(2 * PI * t / 5.0))
            val shimmer = 0.12 * sin(2 * PI * 392.0 * t) * waveEnv
            val sample = (lowpass * 1.6 * waveEnv + shimmer) * 0.55
            pcm[i] = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return pcm
    }

    private fun synthesizeSoftClassic(sampleRate: Int): ShortArray {
        val total = sampleRate * 2
        val pcm = ShortArray(total)
        // 柔和版四连轻滴答（880Hz 带圆润包络）
        val pulses = listOf(0.0, 0.20, 0.40, 0.60)
        for (i in 0 until total) {
            val t = i.toDouble() / sampleRate
            var mix = 0.0
            for (start in pulses) {
                val lt = t - start
                if (lt in 0.0..0.11) {
                    val env = sin(PI * lt / 0.11)
                    mix += sin(2 * PI * 880.0 * lt) * env * 0.35
                }
            }
            pcm[i] = (mix * Short.MAX_VALUE * 0.72).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return pcm
    }

    companion object {
        private const val TAG = "HeadphoneAlarmPlayer"
    }
}
