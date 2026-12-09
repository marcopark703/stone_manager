package com.pantech.stonemanager.nfc

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.nfc.NdefMessage
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

data class StoneNfcTagResult(
    val detectedMac: String?,
    val payloadSummary: String
)

/**
 * Standard Android `NfcAdapter` handler replacing Pantech's proprietary
 * `com.pantech.intent.action.alpha.nfc.request` intent.
 * Parses Bluetooth OOB (`application/vnd.bluetooth.ep.oob`), NDEF text/URI MAC addresses,
 * or raw STONE NFC tag taps.
 */
object StoneNfcHandler {

    private val MAC_REGEX = Regex("([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}")

    fun isNfcAvailable(context: Context): Boolean =
        NfcAdapter.getDefaultAdapter(context) != null

    fun isNfcEnabled(context: Context): Boolean =
        NfcAdapter.getDefaultAdapter(context)?.isEnabled == true

    fun enableForegroundDispatch(activity: Activity) {
        val adapter = NfcAdapter.getDefaultAdapter(activity) ?: return
        if (!adapter.isEnabled) return
        val intent = Intent(activity, activity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        val pendingIntent = PendingIntent.getActivity(activity, 0, intent, flags)
        val filters = arrayOf(
            IntentFilter(NfcAdapter.ACTION_NDEF_DISCOVERED).apply {
                try {
                    addDataType("*/*")
                } catch (_: IntentFilter.MalformedMimeTypeException) {
                }
            },
            IntentFilter(NfcAdapter.ACTION_TECH_DISCOVERED),
            IntentFilter(NfcAdapter.ACTION_TAG_DISCOVERED)
        )
        try {
            adapter.enableForegroundDispatch(activity, pendingIntent, filters, null)
        } catch (_: IllegalStateException) {
        }
    }

    fun disableForegroundDispatch(activity: Activity) {
        val adapter = NfcAdapter.getDefaultAdapter(activity) ?: return
        try {
            adapter.disableForegroundDispatch(activity)
        } catch (_: IllegalStateException) {
        }
    }

    fun isNfcIntent(intent: Intent?): Boolean {
        val action = intent?.action ?: return false
        return action == NfcAdapter.ACTION_NDEF_DISCOVERED ||
            action == NfcAdapter.ACTION_TECH_DISCOVERED ||
            action == NfcAdapter.ACTION_TAG_DISCOVERED
    }

    fun parseIntent(intent: Intent): StoneNfcTagResult? {
        if (!isNfcIntent(intent)) return null

        val messages: List<NdefMessage> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES, NdefMessage::class.java)
                ?.toList()
                .orEmpty()
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES)
                ?.mapNotNull { it as? NdefMessage }
                .orEmpty()
        }

        val parsedFromIntent = extractFromMessages(messages)
        if (parsedFromIntent != null) return parsedFromIntent

        val tag: Tag? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(NfcAdapter.EXTRA_TAG)
        }

        if (tag != null) {
            val ndef = Ndef.get(tag)
            if (ndef != null) {
                try {
                    ndef.connect()
                    val cached = ndef.cachedNdefMessage
                    ndef.close()
                    if (cached != null) {
                        extractFromMessages(listOf(cached))?.let { return it }
                    }
                } catch (_: Exception) {
                }
            }
            val uidHex = tag.id?.joinToString(":") { "%02X".format(it) } ?: "TAG"
            return StoneNfcTagResult(detectedMac = null, payloadSummary = "NFC Tag UID: $uidHex")
        }

        return StoneNfcTagResult(detectedMac = null, payloadSummary = "NFC Tag Detected")
    }

    private fun extractFromMessages(messages: List<NdefMessage>): StoneNfcTagResult? {
        for (msg in messages) {
            for (record in msg.records) {
                val mime = String(record.type, StandardCharsets.US_ASCII)
                val payload = record.payload
                // Standard Bluetooth Simple Pairing OOB NDEF record:
                // payload[0..1] = OOB Data Length (little endian), payload[2..7] = BD_ADDR (little endian)
                if (mime.equals("application/vnd.bluetooth.ep.oob", ignoreCase = true) && payload.size >= 8) {
                    val mac = (7 downTo 2).joinToString(":") { idx -> "%02X".format(payload[idx]) }
                    return StoneNfcTagResult(detectedMac = mac, payloadSummary = "BT OOB ($mac)")
                }
                val asText = String(payload, StandardCharsets.UTF_8)
                val match = MAC_REGEX.find(asText)
                if (match != null) {
                    val mac = match.value.uppercase()
                    return StoneNfcTagResult(detectedMac = mac, payloadSummary = "NDEF MAC ($mac)")
                }
            }
        }
        return null
    }

    /**
     * Synthesizes a clean, warm Apple-like ascending welcome chime when NFC triggers.
     */
    suspend fun playWelcomeChime() = withContext(Dispatchers.IO) {
        val sampleRate = 44100
        val notes = listOf(523.25, 659.25, 783.99, 1046.50) // C5 - E5 - G5 - C6
        val totalSamples = (sampleRate * 1.15).toInt()
        val pcm = ShortArray(totalSamples)

        notes.forEachIndexed { idx, freq ->
            val startSample = (idx * 0.14 * sampleRate).toInt()
            val durationSamples = (0.55 * sampleRate).toInt()
            for (i in 0 until durationSamples) {
                val pos = startSample + i
                if (pos >= totalSamples) break
                val t = i.toDouble() / sampleRate
                val env = (1.0 - exp(-t * 60.0)) * exp(-t * 5.5)
                val wave = (sin(2.0 * PI * freq * t) * 0.7 +
                    sin(2.0 * PI * freq * 2.0 * t) * 0.15) * env
                val mixed = pcm[pos] + (wave * 7500).toInt()
                pcm[pos] = mixed.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
        }

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(pcm.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        try {
            track.write(pcm, 0, pcm.size)
            track.play()
            kotlinx.coroutines.delay(1200)
        } finally {
            try {
                track.stop()
                track.release()
            } catch (_: Exception) {
            }
        }
    }
}
