package com.example.ftmstreadmill.data.export

import com.example.ftmstreadmill.workout.model.Session
import com.example.ftmstreadmill.workout.model.SpeedSample
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

/** File types a finished workout can be exported as. */
enum class ExportFormat(val extension: String, val mimeType: String) {
    TCX("tcx", "application/vnd.garmin.tcx+xml"),
    FIT("fit", "application/vnd.ant.fit"),
    CSV("csv", "text/csv"),
}

/** The track a session's samples describe: seconds since start, meters so far, speed and incline at each point. */
internal data class TrackPoint(val time: Long, val elapsedSec: Double, val meters: Double, val speedKmh: Double, val inclinePercent: Double?)

/** Gaps longer than this between samples are pauses: the clock and the odometer don't move across them. */
private const val MAX_SAMPLE_GAP_MS = 30_000L

internal fun track(samples: List<SpeedSample>): List<TrackPoint> {
    if (samples.isEmpty()) return emptyList()
    val out = ArrayList<TrackPoint>(samples.size)
    var t = 0.0
    var d = 0.0
    out += TrackPoint(samples[0].time, 0.0, 0.0, samples[0].speedKmh, samples[0].inclinePercent)
    samples.zipWithNext().forEach { (a, b) ->
        val dt = b.time - a.time
        if (dt in 1..MAX_SAMPLE_GAP_MS) {
            t += dt / 1000.0
            d += a.speedKmh / 3.6 * dt / 1000.0
        }
        out += TrackPoint(b.time, t, d, b.speedKmh, b.inclinePercent)
    }
    return out
}

/** File name for an export: "Rolling Hills 2026-11-23.tcx". */
fun exportFileName(session: Session, format: ExportFormat): String {
    val date = DateTimeFormatter.ISO_LOCAL_DATE.format(Instant.ofEpochMilli(session.startedAt).atZone(java.time.ZoneId.systemDefault()))
    val name = session.workoutName.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim().ifEmpty { "Workout" }
    return "$name $date.${format.extension}"
}

/**
 * Garmin Training Center XML, which Strava, Garmin Connect and most training apps import. TCX is metric by
 * definition, whatever the app's unit setting.
 */
object TcxWriter {
    fun write(session: Session): String {
        val iso = DateTimeFormatter.ISO_INSTANT
        val start = iso.format(Instant.ofEpochMilli(session.startedAt))
        val points = track(session.samples)
        val distance = session.distanceMeters?.toDouble() ?: points.lastOrNull()?.meters ?: 0.0
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8"?>""").append('\n')
        sb.append(
            """<TrainingCenterDatabase xmlns="http://www.garmin.com/xmlschemas/TrainingCenterDatabase/v2" """ +
                """xmlns:ns3="http://www.garmin.com/xmlschemas/ActivityExtension/v2">""",
        ).append('\n')
        sb.append("  <Activities>\n")
        sb.append("""    <Activity Sport="Running">""").append('\n')
        sb.append("      <Id>").append(start).append("</Id>\n")
        sb.append("""      <Lap StartTime="$start">""").append('\n')
        sb.append("        <TotalTimeSeconds>").append(session.activeSec).append("</TotalTimeSeconds>\n")
        sb.append("        <DistanceMeters>").append(fmt(distance)).append("</DistanceMeters>\n")
        sb.append("        <Calories>").append(session.kcal ?: 0).append("</Calories>\n")
        sb.append("        <Intensity>Active</Intensity>\n")
        sb.append("        <TriggerMethod>Manual</TriggerMethod>\n")
        sb.append("        <Track>\n")
        points.forEach { p ->
            sb.append("          <Trackpoint>\n")
            sb.append("            <Time>").append(iso.format(Instant.ofEpochMilli(p.time))).append("</Time>\n")
            sb.append("            <DistanceMeters>").append(fmt(p.meters)).append("</DistanceMeters>\n")
            sb.append("            <Extensions><ns3:TPX><ns3:Speed>").append(fmt(p.speedKmh / 3.6)).append("</ns3:Speed></ns3:TPX></Extensions>\n")
            sb.append("          </Trackpoint>\n")
        }
        sb.append("        </Track>\n")
        sb.append("      </Lap>\n")
        sb.append("      <Notes>").append(escape(session.workoutName)).append("</Notes>\n")
        sb.append("    </Activity>\n")
        sb.append("  </Activities>\n")
        sb.append("</TrainingCenterDatabase>\n")
        return sb.toString()
    }

    private fun fmt(v: Double) = String.format(Locale.US, "%.2f", v)

    private fun escape(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}

/** One row per sample, with headers and values in the user's units only. */
object CsvWriter {
    fun write(session: Session, imperial: Boolean): String {
        val speedUnit = if (imperial) "mph" else "km/h"
        val distUnit = if (imperial) "mi" else "km"
        val sb = StringBuilder("elapsed_seconds,speed_$speedUnit,incline_percent,distance_$distUnit\n")
        track(session.samples).forEach { p ->
            val speed = if (imperial) p.speedKmh / 1.609344 else p.speedKmh
            val distance = if (imperial) p.meters / 1609.344 else p.meters / 1000.0
            sb.append(String.format(Locale.US, "%.0f,%.2f,%s,%.3f\n", p.elapsedSec, speed, p.inclinePercent?.let { String.format(Locale.US, "%.1f", it) } ?: "", distance))
        }
        return sb.toString()
    }
}

/**
 * A minimal Garmin FIT activity file: file_id, one record per sample, one lap, one session (running, treadmill)
 * and the activity message, with the header and file CRCs. Everything is little-endian.
 */
object FitWriter {
    /** FIT timestamps count seconds from 1989-12-31T00:00:00Z. */
    private const val FIT_EPOCH_OFFSET = 631_065_600L

    private const val ENUM = 0x00
    private const val UINT16 = 0x84
    private const val UINT32 = 0x86

    fun write(session: Session): ByteArray {
        val data = ByteArrayOutputStream()
        val points = track(session.samples)
        val start = fitTime(session.startedAt)
        val end = fitTime(session.endedAt)
        val distance = session.distanceMeters?.toDouble() ?: points.lastOrNull()?.meters ?: 0.0
        val timerMs = session.activeSec * 1000L
        val elapsedMs = (session.endedAt - session.startedAt).coerceAtLeast(timerMs)

        // file_id (global 0): type, manufacturer, product, time_created
        data.define(0, 0, listOf(Triple(0, 1, ENUM), Triple(1, 2, UINT16), Triple(2, 2, UINT16), Triple(4, 4, UINT32)))
        data.record(0) { u8(4); u16(255); u16(0); u32(start) }

        // record (global 20): timestamp, distance (cm), speed (mm/s)
        data.define(1, 20, listOf(Triple(253, 4, UINT32), Triple(5, 4, UINT32), Triple(6, 2, UINT16)))
        points.forEach { p ->
            data.record(1) {
                u32(fitTime(p.time))
                u32((p.meters * 100).toLong())
                u16((p.speedKmh / 3.6 * 1000).toInt())
            }
        }

        // lap (global 19): timestamp, start_time, total_elapsed_time, total_timer_time, total_distance, event, event_type
        data.define(
            2, 19,
            listOf(
                Triple(253, 4, UINT32), Triple(2, 4, UINT32), Triple(7, 4, UINT32), Triple(8, 4, UINT32),
                Triple(9, 4, UINT32), Triple(0, 1, ENUM), Triple(1, 1, ENUM),
            ),
        )
        data.record(2) { u32(end); u32(start); u32(elapsedMs); u32(timerMs); u32((distance * 100).toLong()); u8(9); u8(1) }

        // session (global 18): ... plus sport running, sub_sport treadmill, laps and calories
        data.define(
            3, 18,
            listOf(
                Triple(253, 4, UINT32), Triple(2, 4, UINT32), Triple(7, 4, UINT32), Triple(8, 4, UINT32),
                Triple(9, 4, UINT32), Triple(0, 1, ENUM), Triple(1, 1, ENUM), Triple(5, 1, ENUM), Triple(6, 1, ENUM),
                Triple(25, 2, UINT16), Triple(26, 2, UINT16), Triple(11, 2, UINT16),
            ),
        )
        data.record(3) {
            u32(end); u32(start); u32(elapsedMs); u32(timerMs); u32((distance * 100).toLong())
            u8(8); u8(1); u8(1); u8(1); u16(0); u16(1); u16(session.kcal ?: 0)
        }

        // activity (global 34): timestamp, total_timer_time, num_sessions, type, event, event_type
        data.define(4, 34, listOf(Triple(253, 4, UINT32), Triple(0, 4, UINT32), Triple(1, 2, UINT16), Triple(2, 1, ENUM), Triple(3, 1, ENUM), Triple(4, 1, ENUM)))
        data.record(4) { u32(end); u32(timerMs); u16(1); u8(0); u8(26); u8(1) }

        val body = data.toByteArray()
        val header = ByteArrayOutputStream().apply {
            write(14)
            write(0x10) // protocol 1.0
            le(2093L, 2) // profile 20.93
            le(body.size.toLong(), 4)
            write(".FIT".toByteArray(Charsets.US_ASCII))
        }.toByteArray()
        val headerCrc = crc(header)
        val out = ByteArrayOutputStream()
        out.write(header)
        out.le(headerCrc.toLong(), 2)
        out.write(body)
        val fileCrc = crc(out.toByteArray())
        out.le(fileCrc.toLong(), 2)
        return out.toByteArray()
    }

    private fun fitTime(epochMs: Long) = epochMs / 1000 - FIT_EPOCH_OFFSET

    private fun ByteArrayOutputStream.define(local: Int, global: Int, fields: List<Triple<Int, Int, Int>>) {
        write(0x40 or local)
        write(0) // reserved
        write(0) // little-endian
        le(global.toLong(), 2)
        write(fields.size)
        fields.forEach { (num, size, type) ->
            write(num)
            write(size)
            write(type)
        }
    }

    private class Fields(val out: ByteArrayOutputStream) {
        fun u8(v: Int) = out.write(v and 0xFF)
        fun u16(v: Int) = out.le(v.toLong().coerceIn(0, 0xFFFE), 2)
        fun u32(v: Long) = out.le(v.coerceIn(0, 0xFFFFFFFEL), 4)
    }

    private fun ByteArrayOutputStream.record(local: Int, fields: Fields.() -> Unit) {
        write(local and 0x0F)
        Fields(this).fields()
    }

    private fun ByteArrayOutputStream.le(value: Long, bytes: Int) {
        for (i in 0 until bytes) write(((value shr (8 * i)) and 0xFF).toInt())
    }

    private val CRC_TABLE = intArrayOf(
        0x0000, 0xCC01, 0xD801, 0x1400, 0xF001, 0x3C00, 0x2800, 0xE401,
        0xA001, 0x6C00, 0x7800, 0xB401, 0x5000, 0x9C01, 0x8801, 0x4400,
    )

    /** The FIT CRC-16. */
    fun crc(bytes: ByteArray): Int {
        var crc = 0
        for (b in bytes) {
            val byte = b.toInt() and 0xFF
            var tmp = CRC_TABLE[crc and 0xF]
            crc = (crc shr 4) and 0x0FFF
            crc = crc xor tmp xor CRC_TABLE[byte and 0xF]
            tmp = CRC_TABLE[crc and 0xF]
            crc = (crc shr 4) and 0x0FFF
            crc = crc xor tmp xor CRC_TABLE[(byte shr 4) and 0xF]
        }
        return crc
    }
}
