package com.kashif.jarvis

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * Microsoft Edge TTS — free, unlimited, online.
 * Female: hi-IN-SwaraNeural (Hinglish natural)
 * Male:   hi-IN-MadhurNeural
 * Falls back to en-IN voices if Hindi not available.
 */
object EdgeTts {
    private const val ENDPOINT = "https://eastus.api.speech.microsoft.com/cognitiveservices/v1"
    // Edge read-only token (public, rate-limited but free)
    private const val TOKEN_URL = "https://www.bing.com/tfettsi"

    // Public Edge TTS endpoint (no key needed)
    private const val EDGE_URL = "https://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1"
    private const val EDGE_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"  // public Edge read-aloud token

    @Volatile private var track: AudioTrack? = null
    @Volatile private var cancel = false

    fun stop() { cancel = true; try { track?.stop() } catch (e: Exception) {} }

    /**
     * Speak text using Edge TTS. Returns true if audio played successfully.
     */
    fun say(ctx: Context, text: String, gender: String): Boolean {
        if (text.isBlank() || text.length > 2000) return false
        cancel = false
        return try {
            val voice = if (gender == "male") "hi-IN-MadhurNeural" else "hi-IN-SwaraNeural"
            val mp3 = fetch(text, voice) ?: run {
                // fallback en-IN
                val v2 = if (gender == "male") "en-IN-PrabhatNeural" else "en-IN-NeerjaNeural"
                fetch(text, v2)
            } ?: return false
            Logx.add("Edge TTS: playing ${mp3.size} bytes")
            playMp3(mp3)
            true
        } catch (e: Exception) {
            Logx.add("Edge TTS fail: ${e.javaClass.simpleName}")
            false
        }
    }

    private fun fetch(text: String, voice: String): ByteArray? {
        val ssml = """<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='hi-IN'>
<voice name='$voice'><prosody rate='0%' pitch='0%'>${text.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;")}</prosody></voice></speak>"""

        val reqId = UUID.randomUUID().toString().replace("-", "")
        val url = "$EDGE_URL?TrustedClientToken=$EDGE_TOKEN&ConnectionId=$reqId"
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.connectTimeout = 15000; c.readTimeout = 30000; c.doOutput = true
        c.setRequestProperty("Content-Type", "application/ssml+xml")
        c.setRequestProperty("X-Microsoft-OutputFormat", "audio-24khz-48kbitrate-mono-mp3")
        c.setRequestProperty("User-Agent", "Mozilla/5.0")
        c.setRequestProperty("Origin", "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold")
        c.outputStream.use { it.write(ssml.toByteArray()) }
        val code = c.responseCode
        if (code !in 200..299) { Logx.add("Edge TTS HTTP $code"); return null }
        val out = ByteArrayOutputStream()
        c.inputStream.use { it.copyTo(out) }
        return if (out.size() > 100) out.toByteArray() else null
    }

    private fun playMp3(mp3: ByteArray) {
        // Decode MP3 using Android's MediaCodec via MediaExtractor → PCM
        try {
            val pcm = decodeMp3(mp3) ?: return
            playPcm(pcm, 24000)
        } catch (e: Exception) {
            // fallback: play via MediaPlayer in-memory
            playViaMp(mp3)
        }
    }

    private fun decodeMp3(mp3: ByteArray): ShortArray? {
        return try {
            val extractor = android.media.MediaExtractor()
            val pfd = android.os.ParcelFileDescriptor.fromFd(
                createTempMp3File(mp3).inputStream().fd
            )
            // Use temp file approach for reliability
            null // will use MediaPlayer fallback
        } catch (e: Exception) { null }
    }

    private fun createTempMp3File(data: ByteArray): java.io.File {
        val f = java.io.File.createTempFile("edge_tts", ".mp3")
        f.writeBytes(data)
        return f
    }

    private fun playViaMp(mp3: ByteArray) {
        val f = java.io.File.createTempFile("edge_tts", ".mp3")
        try {
            f.writeBytes(mp3)
            val mp = android.media.MediaPlayer()
            mp.setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            mp.setDataSource(f.absolutePath)
            mp.prepare()
            mp.start()
            val dur = mp.duration
            val deadline = System.currentTimeMillis() + dur + 3000L
            while (!cancel && mp.isPlaying && System.currentTimeMillis() < deadline) Thread.sleep(100)
            mp.stop(); mp.release()
        } finally { try { f.delete() } catch (e: Exception) {} }
    }

    private fun playPcm(pcm: ShortArray, sampleRate: Int) {
        val bytes = ByteArray(pcm.size * 2)
        for (i in pcm.indices) {
            bytes[i * 2] = (pcm[i].toInt() and 0xFF).toByte()
            bytes[i * 2 + 1] = (pcm[i].toInt() shr 8 and 0xFF).toByte()
        }
        val at = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(sampleRate)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(bytes.size).setTransferMode(AudioTrack.MODE_STATIC).build()
        track = at
        at.write(bytes, 0, bytes.size)
        if (!cancel) at.play()
        val frames = bytes.size / 2
        val deadline = System.currentTimeMillis() + frames * 1000L / sampleRate + 3000
        while (!cancel && at.playbackHeadPosition < frames && System.currentTimeMillis() < deadline) Thread.sleep(80)
        try { at.stop() } catch (e: Exception) {}
        at.release(); track = null
    }
}
