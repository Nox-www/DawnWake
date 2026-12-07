package com.dawnwake.app.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * 仅耳机媒体通道闹钟播放器
 *
 * 1. 严格使用 AudioAttributes.USAGE_MEDIA（媒体通道），绝不使用 USAGE_ALARM（系统闹钟通道会强制外放）。
 * 2. 启动前、播放循环中、以及耳机断开回调中三重校验，耳机一旦拔出或蓝牙断开立即零延迟停播。
 * 3. 内置纯合成「晨曦五声风铃」温和旋律，无需外部音频文件，支持平滑淡入。
 */
class HeadphoneOnlyAlarmPlayer(
    private val context: Context,
    private val routeGuard: HeadphoneRouteGuard
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var playJob: Job? = null
    @Volatile
    private var audioTrack: AudioTrack? = null
    private var focusRequest: AudioFocusRequest? = null

    fun start(scope: CoroutineScope, fadeInSeconds: Int = 25) {
        stop()
        if (!routeGuard.isConnectedNow()) {
            Log.i(TAG, "No headphones detected; suppressing alarm audio completely.")
            return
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

        playJob = scope.launch(Dispatchers.Default) {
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
                // 再次确认耳机在线再启动播放
                if (!routeGuard.isConnectedNow()) return@launch
                track.play()

                // 温和的 C 大调五声音阶风铃循环（4 秒一个呼吸周期）
                val cycleSamples = sampleRate * 4
                val basePcm = synthesizeDawnChimeCycle(sampleRate, cycleSamples)
                val chunkSize = 2048
                val outBuf = ShortArray(chunkSize)

                var totalWrittenSamples = 0L
                val fadeSamples = (fadeInSeconds.coerceAtLeast(1) * sampleRate).toDouble()
                var offset = 0

                while (isActive) {
                    // 每次写入前都检查耳机路由，防止任何外放泄漏
                    if (!routeGuard.isConnectedNow()) {
                        Log.i(TAG, "Headphones lost during playback; stopping immediately.")
                        break
                    }

                    val count = minOf(chunkSize, cycleSamples - offset)
                    for (i in 0 until count) {
                        val fadeGain = ((totalWrittenSamples + i).toDouble() / fadeSamples)
                            .coerceIn(0.05, 1.0)
                        val scaled = (basePcm[offset + i] * fadeGain).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        outBuf[i] = scaled.toShort()
                    }

                    val written = track.write(outBuf, 0, count)
                    if (written < 0) break

                    offset = (offset + count) % cycleSamples
                    totalWrittenSamples += count
                }
            } catch (e: Exception) {
                Log.e(TAG, "Audio playback error", e)
            } finally {
                releaseTrack(track)
            }
        }
    }

    fun stop() {
        playJob?.cancel()
        playJob = null
        val track = audioTrack
        audioTrack = null
        if (track != null) {
            releaseTrack(track)
        }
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

    /**
     * 合成柔和的晨曦五声和弦（C5 - E5 - G5 - D6，带自然衰减包络）
     */
    private fun synthesizeDawnChimeCycle(sampleRate: Int, totalSamples: Int): ShortArray {
        val pcm = ShortArray(totalSamples)
        // (起始秒, 频率Hz, 增益)
        val notes = listOf(
            Triple(0.0, 523.25, 0.28),  // C5
            Triple(0.55, 659.25, 0.24), // E5
            Triple(1.10, 783.99, 0.22), // G5
            Triple(1.85, 587.33, 0.20), // D5
            Triple(2.40, 1046.50, 0.14) // C6 轻泛音
        )

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            var mix = 0.0
            for ((startSec, freq, gain) in notes) {
                val localT = t - startSec
                if (localT >= 0.0 && localT < 2.2) {
                    val attack = (localT / 0.035).coerceAtMost(1.0)
                    val decay = exp(-localT * 2.1)
                    val fundamental = sin(2.0 * PI * freq * localT)
                    val softOvertone = 0.22 * sin(2.0 * PI * freq * 2.0 * localT)
                    mix += (fundamental + softOvertone) * attack * decay * gain
                }
            }
            // 留出柔和余量，避免刺耳
            val sample = (mix * Short.MAX_VALUE * 0.68).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            pcm[i] = sample.toShort()
        }
        return pcm
    }

    companion object {
        private const val TAG = "HeadphoneAlarmPlayer"
    }
}
