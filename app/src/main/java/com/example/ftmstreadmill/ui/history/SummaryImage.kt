package com.example.ftmstreadmill.ui.history

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.ftmstreadmill.R
import com.example.ftmstreadmill.data.HistoryStats
import com.example.ftmstreadmill.ui.common.Units
import com.example.ftmstreadmill.workout.model.Session
import com.example.ftmstreadmill.workout.model.WorkoutPlan
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * A 1080 × 1080 card for the share sheet, in the Deck colors: workout name and date, three numbers in the user's
 * units, and the belt strip. Drawn with the platform canvas so it doesn't depend on a visible composable.
 */
object SummaryImage {
    private const val SIZE = 1080
    private const val BELT = 0xFF1C2024.toInt()
    private const val DECK = 0xFF2A2F35.toInt()
    private const val CHALK = 0xFFEEF0F2.toInt()
    private const val MUTED = 0xFFA4ACB5.toInt()
    private const val SPEED = 0xFF5AA9FF.toInt()
    private const val INCLINE = 0xFFF2B33D.toInt()

    /** [speedColor] and [inclineColor] are the theme's speed and incline colors for a dark background. */
    fun render(context: Context, session: Session, imperial: Boolean, speedColor: Int = SPEED, inclineColor: Int = INCLINE): Bitmap {
        val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(BELT)
        val text = ResourcesCompat.getFont(context, R.font.barlow_semibold)
        val numbers = ResourcesCompat.getFont(context, R.font.barlow_semicondensed_semibold)
        val body = ResourcesCompat.getFont(context, R.font.barlow_regular)
        fun paint(color: Int, size: Float, face: android.graphics.Typeface?) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = face
        }
        val pad = 88f
        canvas.drawText(session.workoutName, pad, 190f, paint(CHALK, 76f, text))
        val date = Instant.ofEpochMilli(session.startedAt).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT))
        canvas.drawText(date, pad, 256f, paint(MUTED, 40f, body))

        val distance = session.distanceMeters
        val avgKmh = if (session.activeSec > 0 && (distance ?: 0) > 0) distance!! / 1000.0 / (session.activeSec / 3600.0) else null
        val stats = listOf(
            Triple(Units.formatDuration(session.activeSec), context.getString(R.string.metric_time), CHALK),
            Triple(
                Units.formatDistance(distance, imperial),
                "${context.getString(R.string.metric_distance)}, ${context.getString(if (imperial) R.string.unit_mi else R.string.unit_km)}",
                CHALK,
            ),
            Triple(
                Units.formatElevation(HistoryStats.elevationGainMeters(session.samples), imperial),
                "${context.getString(R.string.climb)}, ${context.getString(if (imperial) R.string.unit_ft else R.string.unit_m)}",
                inclineColor,
            ),
        )
        val colWidth = (SIZE - 2 * pad) / 3
        stats.forEachIndexed { i, (value, label, color) ->
            val x = pad + i * colWidth
            canvas.drawText(value, x, 470f, paint(color, 120f, numbers))
            canvas.drawText(label, x, 530f, paint(MUTED, 36f, body))
        }
        avgKmh?.let {
            val speed = "${Units.formatSpeed(it, imperial)} ${context.getString(if (imperial) R.string.unit_mph else R.string.unit_kmh)}"
            canvas.drawText(speed, pad, 640f, paint(speedColor, 56f, numbers))
            canvas.drawText(context.getString(R.string.avg_speed), pad, 690f, paint(MUTED, 36f, body))
        }

        // The belt strip: amber incline base under blue speed blocks.
        val plan = session.workout?.let { runCatching { WorkoutPlan.of(it) }.getOrNull() }
        val stripTop = 780f
        val stripHeight = 200f
        canvas.drawRoundRect(RectF(pad - 24, stripTop - 24, SIZE - pad + 24, stripTop + stripHeight + 24), 24f, 24f, paint(DECK, 0f, null))
        if (plan != null && plan.totalSec > 0) {
            val width = SIZE - 2 * pad
            val maxSpeed = maxOf(plan.maxSpeedKmh, 8.0)
            val maxIncline = maxOf(plan.maxInclinePercent, 12.0)
            var x = pad
            plan.segments.forEach { s ->
                val w = width * s.durationSec / plan.totalSec
                val incH = (stripHeight * 0.3f * (s.inclinePercent / maxIncline).coerceIn(0.0, 1.0)).toFloat()
                val spH = (stripHeight * 0.7f * (0.18 + 0.82 * (s.speedKmh / maxSpeed).coerceIn(0.0, 1.0))).toFloat() - 4f
                val bottom = stripTop + stripHeight
                if (incH > 0) canvas.drawRect(x, bottom - incH, x + w - 3f, bottom, paint(inclineColor, 0f, null))
                val top = bottom - incH - (if (incH > 0) 3f else 0f) - spH
                canvas.drawRect(x, top, x + w - 3f, top + spH, paint(speedColor, 0f, null))
                x += w
            }
        }
        canvas.drawText(context.getString(R.string.app_name), pad, SIZE - 32f, paint(MUTED, 30f, body))
        return bitmap
    }

    /** Writes the image to the cache and opens the share sheet. */
    fun share(context: Context, session: Session, imperial: Boolean, speedColor: Int = SPEED, inclineColor: Int = INCLINE) {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "summary.png")
        file.outputStream().use { render(context, session, imperial, speedColor, inclineColor).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
