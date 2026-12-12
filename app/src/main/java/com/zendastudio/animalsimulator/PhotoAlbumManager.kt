package com.zendastudio.animalsimulator

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Captures crisp Polaroid-framed snapshots of the game scene into internal app storage
 * (`filesDir/cat_photos/`) so players can browse real visual memories inside the Cat Album!
 */
object PhotoAlbumManager {
    private const val DIR_NAME = "cat_photos"
    private const val MAX_PHOTOS = 12

    private fun photoDir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { if (!exists()) mkdirs() }

    fun capturePolaroid(
        context: Context,
        targetView: View,
        caption: String
    ): File? {
        if (targetView.width <= 0 || targetView.height <= 0) return null
        return runCatching {
            val raw = Bitmap.createBitmap(targetView.width, targetView.height, Bitmap.Config.ARGB_8888)
            val rawCanvas = Canvas(raw)
            targetView.draw(rawCanvas)

            val outW = 640
            val pad = 22
            val footerH = 62
            val imgW = outW - pad * 2
            val imgH = (imgW * targetView.height / targetView.width.coerceAtLeast(1)).coerceIn(260, 440)
            val outH = pad + imgH + footerH

            val framed = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val c = Canvas(framed)
            c.drawColor(0xFFFFFDF7.toInt())

            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            c.drawBitmap(raw, Rect(0, 0, raw.width, raw.height), RectF(pad.toFloat(), pad.toFloat(), (pad + imgW).toFloat(), (pad + imgH).toFloat()), p)
            raw.recycle()

            // Crisp soft frame inner border
            p.style = Paint.Style.STROKE
            p.color = 0x3314423A
            p.strokeWidth = 2f
            c.drawRect(pad.toFloat(), pad.toFloat(), (pad + imgW).toFloat(), (pad + imgH).toFloat(), p)

            // Polaroid handwritten caption + date
            val dateStr = SimpleDateFormat("dd/MM/yyyy • HH:mm", Locale.getDefault()).format(Date())
            p.style = Paint.Style.FILL
            p.textAlign = Paint.Align.LEFT
            p.typeface = Typeface.DEFAULT_BOLD
            p.color = MintUi.TEXT_PRIMARY
            p.textSize = 22f
            c.drawText(caption, pad.toFloat() + 4f, (pad + imgH + 34).toFloat(), p)

            p.textAlign = Paint.Align.RIGHT
            p.typeface = Typeface.DEFAULT
            p.color = MintUi.TEXT_SECONDARY
            p.textSize = 16f
            c.drawText(dateStr, (outW - pad - 4).toFloat(), (pad + imgH + 34).toFloat(), p)

            val file = File(photoDir(context), "snap_${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { out ->
                framed.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            framed.recycle()

            pruneOldPhotos(context)
            file
        }.getOrNull()
    }

    fun loadSavedPhotos(context: Context): List<File> {
        val files = photoDir(context).listFiles { f -> f.isFile && f.name.endsWith(".jpg") } ?: return emptyList()
        return files.sortedByDescending { it.lastModified() }
    }

    private fun pruneOldPhotos(context: Context) {
        val all = loadSavedPhotos(context)
        if (all.size > MAX_PHOTOS) {
            all.drop(MAX_PHOTOS).forEach { it.delete() }
        }
    }
}
