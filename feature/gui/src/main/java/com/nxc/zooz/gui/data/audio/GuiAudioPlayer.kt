package com.nxc.zooz.gui.data.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean

class GuiAudioPlayer(
    private val scope: CoroutineScope
) {
    private var playJob: Job? = null
    private var activeSocket: Socket? = null
    private val isRunning = AtomicBoolean(false)

    fun start(host: String = "127.0.0.1", port: Int = DEFAULT_PCM_PORT) {
        if (!isRunning.compareAndSet(false, true)) return

        playJob = scope.launch(Dispatchers.IO) {
            val sampleRate = 44100
            val minBuffer = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)
            val bufferSize = maxOf(minBuffer * 2, 8192)

            val audioTrack = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(bufferSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            val pcmBuffer = ByteArray(bufferSize)

            try {
                audioTrack.play()

                while (isActive && isRunning.get()) {
                    try {
                        val socket = Socket()
                        activeSocket = socket
                        socket.connect(InetSocketAddress(host, port), 2000)
                        socket.tcpNoDelay = true

                        socket.getInputStream().use { input ->
                            while (isActive && isRunning.get()) {
                                val read = input.read(pcmBuffer)
                                if (read == -1) break
                                if (read > 0) {
                                    audioTrack.write(pcmBuffer, 0, read)
                                }
                            }
                        }
                    } catch (_: IOException) {
                        if (isActive && isRunning.get()) {
                            delay(800)
                        }
                    } finally {
                        runCatching { activeSocket?.close() }
                        activeSocket = null
                    }
                }
            } finally {
                runCatching {
                    audioTrack.pause()
                    audioTrack.flush()
                    audioTrack.release()
                }
            }
        }
    }

    fun stop() {
        isRunning.set(false)
        runCatching { activeSocket?.close() }
        activeSocket = null
        playJob?.cancel()
        playJob = null
    }

    companion object {
        const val DEFAULT_PCM_PORT = 4713
        const val DEFAULT_PULSE_PORT = 4714
    }
}
