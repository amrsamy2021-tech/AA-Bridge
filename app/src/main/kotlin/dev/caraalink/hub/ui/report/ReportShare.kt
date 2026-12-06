package dev.caraalink.hub.ui.report

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.text.TextPaint
import android.util.Log
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import dev.caraalink.R
import dev.caraalink.hub.report.DrivingScore
import dev.caraalink.hub.report.MonthReport
import java.io.File
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/**
 * "شارك التقرير صورة" (FEATURES-v3 F6). The car screen cannot share, so the report is drawn as a 1080x1350 picture
 * (a phone post), saved in the app cache, and a phone notification opens the share sheet for it.
 */
object ReportShare {
    const val CHANNEL_ID = "hub_report"
    private const val NOTIFICATION_ID = 4108
    private const val W = 1080
    private const val H = 1350

    /** Draws the picture and posts the notification. Returns false when notifications are not allowed. */
    fun sendToPhone(context: Context, report: MonthReport): Boolean {
        val app = context.applicationContext
        return runCatching {
            val file = save(app, render(app, report), report)
            notify(app, file, report)
        }.onFailure { Log.w("HubReport", "share: ${it.message}", it) }.getOrDefault(false)
    }

    /** From the phone itself: draws the picture and opens the share sheet right away. */
    fun shareNow(context: Context, report: MonthReport) {
        runCatching {
            val file = save(context.applicationContext, render(context, report), report)
            context.startActivity(chooser(context, file))
        }.onFailure { Log.w("HubReport", "share: ${it.message}", it) }
    }

    private fun chooser(context: Context, file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return Intent.createChooser(send, context.getString(R.string.hub_report_share_title)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /** The share picture, drawn with plain Android graphics so it works without a window. */
    fun render(context: Context, r: MonthReport): Bitmap {
        val res = context.resources
        val locale = res.configuration.locales[0] ?: Locale.getDefault()
        fun font(id: Int): Typeface = runCatching { ResourcesCompat.getFont(context, id) }.getOrNull() ?: Typeface.DEFAULT
        val light = font(R.font.cairo_light)
        val bold = font(R.font.cairo_bold)
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bg = Paint().apply { shader = LinearGradient(0f, 0f, 0f, H.toFloat(), 0xFF123044.toInt(), 0xFF070B10.toInt(), Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), bg)
        val rtl = res.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL
        val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); typeface = bold; textAlign = Paint.Align.CENTER }

        val month = r.month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale)
        text.textSize = 64f
        c.drawText(context.getString(R.string.hub_report_title, month) + " · " + r.month.year, W / 2f, 140f, text)

        // Score ring.
        val score = r.score?.score
        val color = scoreColor(score).toArgb()
        val ring = RectF(W / 2f - 230f, 210f, W / 2f + 230f, 670f)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 40f; strokeCap = Paint.Cap.ROUND }
        stroke.color = 0x22FFFFFF
        c.drawArc(ring, 0f, 360f, false, stroke)
        stroke.color = color
        if (score != null && score > 0) c.drawArc(ring, -90f, 360f * score / 100f, false, stroke)
        text.typeface = light
        text.textSize = 190f
        c.drawText(score?.toString() ?: "—", W / 2f, ring.centerY() + 66f, text)
        text.typeface = bold
        text.textSize = 56f
        val grade = score?.let { gradeText(context, DrivingScore.grade(it)) } ?: context.getString(R.string.hub_report_no_score, "30")
        c.drawText(grade, W / 2f, 760f, text)

        // Six numbers in a 3x2 grid.
        val cells = listOf(
            context.getString(R.string.hub_report_km) to "%,d %s".format(Locale.US, r.km.roundToInt(), context.getString(R.string.hub_wallet_km)),
            context.getString(R.string.hub_report_hours) to "%d %s".format(Locale.US, (r.drivingMin / 60f).roundToInt(), context.getString(R.string.hub_report_hours_unit)),
            context.getString(R.string.hub_report_avg) to (r.avgKmh?.let { "%d %s".format(Locale.US, it.roundToInt(), context.getString(R.string.hub_kmh_unit)) } ?: "—"),
            context.getString(R.string.hub_report_fuel) to (r.litersPer100?.let { "%.1f %s".format(Locale.US, it, context.getString(R.string.hub_report_fuel_unit)) } ?: "—"),
            context.getString(R.string.hub_report_brakes) to "%d %s".format(Locale.US, r.hardBrakes, context.getString(R.string.hub_report_times)),
            context.getString(R.string.hub_report_over) to "%d%%".format(Locale.US, r.overLimitPercent.roundToInt()),
        )
        val card = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0x14FFFFFF }
        val cw = (W - 80f * 2 - 30f * 2) / 3f
        cells.forEachIndexed { i, (label, value) ->
            val col = if (rtl) 2 - i % 3 else i % 3
            val x = 80f + col * (cw + 30f)
            val y = 840f + (i / 3) * 190f
            c.drawRoundRect(RectF(x, y, x + cw, y + 165f), 32f, 32f, card)
            text.textSize = 34f
            text.typeface = bold
            text.color = 0xFF9FB3C2.toInt()
            c.drawText(label, x + cw / 2, y + 58f, text)
            text.textSize = 52f
            text.typeface = light
            text.color = 0xFFFFFFFF.toInt()
            c.drawText(value, x + cw / 2, y + 132f, text)
        }
        val earned = r.badges.filter { it.earned }.joinToString("  ·  ") { badgeText(context, it.kind) }
        if (earned.isNotEmpty()) {
            text.textSize = 40f
            text.typeface = bold
            text.color = color
            c.drawText(earned, W / 2f, 1272f, text)
        }
        return bmp
    }

    private fun save(context: Context, bmp: Bitmap, r: MonthReport): File {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, "report-${r.month}.png")
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file
    }

    private fun notify(context: Context, file: File, r: MonthReport): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, context.getString(R.string.hub_report_channel), NotificationManager.IMPORTANCE_DEFAULT))
        }
        val tap = PendingIntent.getActivity(context, NOTIFICATION_ID, chooser(context, file), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val locale = context.resources.configuration.locales[0] ?: Locale.getDefault()
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_car)
            .setContentTitle(context.getString(R.string.hub_report_notif_title, r.month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale)))
            .setContentText(context.getString(R.string.hub_report_notif_text, r.score?.score ?: 0, "%,d".format(Locale.US, r.km.roundToInt())))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, n)
        return true
    }

    private fun gradeText(context: Context, g: DrivingScore.Grade): String = context.getString(
        when (g) {
            DrivingScore.Grade.EXCELLENT -> R.string.hub_grade_excellent
            DrivingScore.Grade.CALM -> R.string.hub_grade_calm
            DrivingScore.Grade.CAREFUL -> R.string.hub_grade_careful
            DrivingScore.Grade.ROUGH -> R.string.hub_grade_rough
        },
    )

    private fun badgeText(context: Context, k: dev.caraalink.hub.report.BadgeKind): String = context.getString(
        when (k) {
            dev.caraalink.hub.report.BadgeKind.KM_1000 -> R.string.hub_badge_km_1000
            dev.caraalink.hub.report.BadgeKind.NIGHT_DRIVER -> R.string.hub_badge_night
            dev.caraalink.hub.report.BadgeKind.SAVER -> R.string.hub_badge_saver
            dev.caraalink.hub.report.BadgeKind.ROAD_TRIP -> R.string.hub_badge_road_trip
            dev.caraalink.hub.report.BadgeKind.SMOOTH -> R.string.hub_badge_smooth
        },
    )
}
