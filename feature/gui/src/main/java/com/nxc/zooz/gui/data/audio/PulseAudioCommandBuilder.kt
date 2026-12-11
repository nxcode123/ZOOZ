package com.nxc.zooz.gui.data.audio

object PulseAudioCommandBuilder {

    fun buildStartSnippet(
        pcmPort: Int = GuiAudioPlayer.DEFAULT_PCM_PORT,
        pulsePort: Int = GuiAudioPlayer.DEFAULT_PULSE_PORT
    ): String {
        return """
            if command -v pulseaudio >/dev/null 2>&1; then
              pkill -x pulseaudio 2>/dev/null || true
              cat <<'EOF' > /tmp/zooz_pulse.pa
            load-module module-null-sink sink_name=zooz_sink sink_properties=device.description=ZOOZ_Audio
            set-default-sink zooz_sink
            load-module module-native-protocol-tcp auth-anonymous=1 port=$pulsePort listen=127.0.0.1
            load-module module-simple-protocol-tcp rate=44100 format=s16le channels=2 source=zooz_sink.monitor record=true port=$pcmPort listen=127.0.0.1
            EOF
              pulseaudio --disable-shm=yes --exit-idle-time=-1 -n -F /tmp/zooz_pulse.pa >/tmp/zooz_pulse.log 2>&1 &
            fi
        """.trimIndent()
    }
}
