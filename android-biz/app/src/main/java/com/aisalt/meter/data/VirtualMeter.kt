package com.aisalt.meter.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.zip.CRC32
import kotlin.math.max

/**
 * Debug-only stand-in for the SalinityMeterApp firmware, so the whole app can be exercised on
 * an emulator (no Bluetooth). It answers the same text commands with the same JSON events and
 * sends photos through the real image-chunk path, so parsing, analysis and the guided flow run
 * exactly as with the device. The soup reacts to the salt or water the app says was added.
 */
class VirtualMeter(
    private val scope: CoroutineScope,
    private val emit: (String) -> Unit,
    private val emitImage: (ByteArray) -> Unit,
) {
    // Simulated pot: the default 86/66/88 mm cup in AppSettings, ~300 mL of broth at 0.62 %.
    private var brothMl = 300.0
    private var saltG = 0.0
    private var floorMm = 250.0
    private var target = 0.8
    private var imageId = 0
    private var seq = 0L
    var probeInLiquid = true

    init {
        saltG = pctToSalt(0.62)
    }

    private fun pctToSalt(pct: Double) = pct / 100.0 * brothMl
    private val pct: Double get() = saltG / brothMl * 100.0

    /** Called by the view model when the user confirms an addition (salt g / water mL). */
    fun applyAddition(kind: String, amount: Double) {
        when (kind) {
            "SALT" -> saltG += amount
            // Ladle broth out and top up with unsalted base: volume unchanged, salt scales down.
            "REPLACE" -> saltG *= ((brothMl - amount) / brothMl).coerceAtLeast(0.0)
            else -> brothMl += amount
        }
    }

    /** A fresh bowl (franchise QC): fixed broth volume at a given salinity. */
    fun prepare(ml: Double, pct: Double) {
        brothMl = ml
        saltG = pct / 100.0 * ml
    }

    fun hello() {
        emit("""{"type":"hello","fw":"VIRTUAL_R8_1","name":"SaltMeter-DEMO","cal":"REF_4P_20261124_V2","adc":true,"tempSensor":true,"oled":true,"tof":true,"camera":true,"psram":true,"timeSet":true,"records":0}""")
        emit("""{"type":"settings","floorMm":${f(floorMm)},"targetPct":${f(target)}}""")
    }

    fun handle(command: String) {
        val parts = command.trim().split(Regex("\\s+"))
        when (parts.firstOrNull()) {
            "measure", "m", "recheck" -> scope.launch {
                if (parts[0] == "recheck") { delay(400); tof() }
                delay(4_500)
                salinity()
            }
            "tof" -> scope.launch { delay(700); tof() }
            "scan" -> scope.launch { delay(700); tof(); delay(300); photo() }
            "photo" -> scope.launch { delay(500); photo() }
            "floor" -> {
                if (parts.size == 1) floorMm = 250.0 else parts[1].toDoubleOrNull()?.let { floorMm = it }
                emit("""{"type":"settings","floorMm":${f(floorMm)},"targetPct":${f(target)}}""")
            }
            "target" -> { parts.getOrNull(1)?.toDoubleOrNull()?.let { target = it }; ack(parts[0]) }
            "status", "settings" -> hello()
            else -> ack(parts[0])
        }
    }

    private fun ack(cmd: String) = emit("""{"type":"ack","cmd":"$cmd"}""")

    private fun salinity() {
        seq++
        if (!probeInLiquid) {
            emit("""{"type":"salinity","seq":$seq,"index":0.02,"tempC":24.1,"span":"NO_CONTACT","unstable":false,"trials":[0.02,0.02,0.02]}""")
            return
        }
        val p = pct
        val idx = 60 + (p - 0.6) * 40
        val span = if (p < 0.5) "BELOW_REFERENCE_SPAN" else if (p > 2.0) "ABOVE_REFERENCE_SPAN" else "IN_REFERENCE_SPAN"
        emit("""{"type":"salinity","seq":$seq,"pct":${f(p, 3)},"tablePct":${f(p, 3)},"index":${f(idx, 3)},"tempC":24.1,"span":"$span","unstable":false,"trials":[${f(idx - 0.1, 3)},${f(idx, 3)},${f(idx + 0.1, 3)}],"temperatureCompensated":false}""")
    }

    /** Flat surface; fill height follows the broth volume in the default cup (≈4.6 mL per mm). */
    private fun tof() {
        val fill = (brothMl / 4.6).coerceIn(5.0, 85.0)
        val surface = floorMm - fill
        val grid = (0 until 64).joinToString(",") { i ->
            val r = i / 8; val c = i % 8
            if ((r == 0 || r == 7) && (c == 0 || c == 7)) "-1" else (surface + ((i * 7) % 5) - 2).toInt().toString()
        }
        emit("""{"type":"tof","surfaceMm":${f(surface)},"spreadMm":2,"validZones":60,"floorMm":${f(floorMm)},"fillMm":${f(fill)},"grid":[$grid]}""")
    }

    /** Top view of a pot of broth with a few pieces of tofu and greens, sent in BLE-sized chunks. */
    private suspend fun photo() {
        val w = 640; val h = 480
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        cv.drawColor(Color.rgb(43, 37, 32))
        p.color = Color.rgb(154, 160, 166); cv.drawCircle(w / 2f, h / 2f, 220f, p)
        p.color = Color.rgb(138, 90, 43); cv.drawCircle(w / 2f, h / 2f, 200f, p)
        p.color = Color.rgb(233, 223, 200)
        cv.drawRect(230f, 150f, 290f, 195f, p); cv.drawRect(340f, 260f, 395f, 310f, p)
        p.color = Color.rgb(62, 122, 59); cv.drawRoundRect(360f, 150f, 440f, 172f, 11f, 11f, p)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 80, out)
        val bytes = out.toByteArray()
        val crc = CRC32().apply { update(bytes) }.value
        val chunk = 240
        val chunks = (bytes.size + chunk - 1) / chunk
        imageId = (imageId + 1) and 0xFFFF
        emit(String.format(Locale.US, """{"type":"image_begin","id":%d,"format":"jpeg","bytes":%d,"crc32":"%08x","width":%d,"height":%d,"chunkBytes":%d,"chunks":%d,"ble":true}""", imageId, bytes.size, crc, w, h, chunk, chunks))
        for (i in 0 until chunks) {
            val n = minOf(chunk, bytes.size - i * chunk)
            val packet = ByteArray(4 + n)
            packet[0] = (imageId and 0xFF).toByte(); packet[1] = (imageId shr 8).toByte()
            packet[2] = (i and 0xFF).toByte(); packet[3] = (i shr 8).toByte()
            System.arraycopy(bytes, i * chunk, packet, 4, n)
            emitImage(packet)
            if (i % 20 == 19) delay(15)
        }
        emit("""{"type":"image_end","id":$imageId,"sent":$chunks,"requested":$chunks,"complete":true}""")
    }

    private fun f(v: Double, digits: Int = 1) = String.format(Locale.US, "%.${max(0, digits)}f", v)
}
