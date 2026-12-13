package com.example.platform.export

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.data.model.ExportFormat
import com.example.data.model.ExportTheme
import com.example.data.model.FolioAssets
import com.example.data.model.NoteEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

data class ExportResult(
    val fileName: String,
    val savedLocationLabel: String,
    val shareUri: Uri,
    val mimeType: String
)

object NoteExportEngine {

    suspend fun exportNote(
        context: Context,
        note: NoteEntity,
        theme: ExportTheme,
        fontSizePt: Int,
        format: ExportFormat
    ): Result<ExportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val safeSlug = note.title
                .lowercase()
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .take(28)
                .ifBlank { "folio_note" }
            val fileName = "FOLIO_${safeSlug}_${System.currentTimeMillis() % 10000}.${format.ext}"

            val exportDir = File(context.filesDir, "exports").apply { mkdirs() }
            val localFile = File(exportDir, fileName)

            when (format) {
                ExportFormat.TXT -> {
                    val txtContent = buildString {
                        appendLine(note.title)
                        appendLine("${note.fullDate} · ${note.category} · ${note.wordCount} words · ${note.readTimeLabel}")
                        appendLine("─".repeat(42))
                        appendLine()
                        appendLine(note.body)
                        appendLine()
                        appendLine("— Exported from FOLIO")
                    }
                    localFile.writeText(txtContent, Charsets.UTF_8)
                }

                ExportFormat.PDF -> {
                    renderPdf(context, note, theme, fontSizePt, localFile)
                }

                ExportFormat.PNG -> {
                    val bmp = renderEditorialBitmap(context, note, theme, fontSizePt)
                    FileOutputStream(localFile).use { out ->
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    bmp.recycle()
                }

                ExportFormat.JPG -> {
                    val bmp = renderEditorialBitmap(context, note, theme, fontSizePt)
                    FileOutputStream(localFile).use { out ->
                        bmp.compress(Bitmap.CompressFormat.JPEG, 94, out)
                    }
                    bmp.recycle()
                }
            }

            // Copy to public Downloads/FOLIO/ via MediaStore on API 29+ (zero permissions required)
            var savedLabel = "App Exports"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, format.mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/FOLIO")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { out ->
                        localFile.inputStream().use { inp -> inp.copyTo(out) }
                    }
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    savedLabel = "Downloads/FOLIO"
                }
            }

            val shareUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                localFile
            )

            ExportResult(
                fileName = fileName,
                savedLocationLabel = savedLabel,
                shareUri = shareUri,
                mimeType = format.mimeType
            )
        }
    }

    fun launchShareIntent(context: Context, result: ExportResult) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = result.mimeType
            putExtra(Intent.EXTRA_STREAM, result.shareUri)
            putExtra(Intent.EXTRA_SUBJECT, result.fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "Share ${result.fileName}").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun loadCoverBitmap(context: Context, note: NoteEntity): Bitmap? {
        val customPath = note.customCoverPath
        if (!customPath.isNullOrBlank()) {
            val f = File(customPath)
            if (f.exists()) {
                return BitmapFactory.decodeFile(f.absolutePath)
            }
        }
        val bundled = FolioAssets.coverById(note.coverId)
        return BitmapFactory.decodeResource(context.resources, bundled.drawableRes)
    }

    private fun renderEditorialBitmap(
        context: Context,
        note: NoteEntity,
        theme: ExportTheme,
        fontSizePt: Int
    ): Bitmap {
        val width = 1080
        val pad = 76
        val contentWidth = width - pad * 2
        val bodyTextSize = fontSizePt * 2.55f

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textHex.toInt()
            textSize = 68f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = -0.02f
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textHex.toInt()
            textSize = bodyTextSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        val titleLayout = StaticLayout.Builder
            .obtain(note.title, 0, note.title.length, titlePaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(6f, 1.05f)
            .build()

        val formattedBody = note.body.ifBlank { "—" }
        val bodyLayout = StaticLayout.Builder
            .obtain(formattedBody, 0, formattedBody.length, bodyPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(14f, 1.38f)
            .build()

        val heroHeight = 560
        val topHeaderY = 128
        val heroTop = topHeaderY + 56
        val titleTop = heroTop + heroHeight + 66
        val metaTop = titleTop + titleLayout.height + 24
        val dividerY = metaTop + 56
        val bodyTop = dividerY + 52
        val footerHeight = 140
        val totalHeight = max(1920, bodyTop + bodyLayout.height + footerHeight)

        val bitmap = Bitmap.createBitmap(width, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Base background
        canvas.drawColor(theme.bgHex.toInt())

        // Ambient cover glow at top
        val (r, g, b) = note.coverRgb()
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                width * 0.5f, 0f, width * 0.85f,
                intArrayOf(
                    Color.argb(if (theme.id == "dark") 110 else 55, r, g, b),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), 720f, glowPaint)

        // Top editorial kicker + category pill
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.mutedHex.toInt()
            textSize = 28f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.22f
        }
        canvas.drawText("FOLIO · EDITORIAL", pad.toFloat(), topHeaderY.toFloat(), brandPaint)

        val pillText = note.category.uppercase()
        val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.bgHex.toInt()
            textSize = 24f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val pillTextWidth = pillTextPaint.measureText(pillText)
        val pillW = pillTextWidth + 52f
        val pillH = 54f
        val pillRect = RectF(
            width - pad - pillW,
            topHeaderY - 38f,
            (width - pad).toFloat(),
            topHeaderY - 38f + pillH
        )
        val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.accentHex.toInt()
        }
        canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, pillBgPaint)
        canvas.drawText(
            pillText,
            pillRect.left + 26f,
            pillRect.centerY() + 8f,
            pillTextPaint
        )

        // Hero cover card
        val heroRect = RectF(
            pad.toFloat(),
            heroTop.toFloat(),
            (width - pad).toFloat(),
            (heroTop + heroHeight).toFloat()
        )
        val clipPath = Path().apply { addRoundRect(heroRect, 48f, 48f, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clipPath)
        val coverBmp = loadCoverBitmap(context, note)
        if (coverBmp != null) {
            val srcRect = centerCropRect(coverBmp.width, coverBmp.height, heroRect.width(), heroRect.height())
            canvas.drawBitmap(coverBmp, srcRect, heroRect, Paint(Paint.FILTER_BITMAP_FLAG))
            coverBmp.recycle()
        } else {
            canvas.drawColor(Color.rgb(r, g, b))
        }
        // Soft bottom vignette
        val vigPaint = Paint().apply {
            shader = LinearGradient(
                0f, heroRect.top + heroRect.height() * 0.5f,
                0f, heroRect.bottom,
                Color.TRANSPARENT,
                Color.argb(150, 0, 0, 0),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(heroRect, vigPaint)
        canvas.restore()

        // Title
        canvas.save()
        canvas.translate(pad.toFloat(), titleTop.toFloat())
        titleLayout.draw(canvas)
        canvas.restore()

        // Metadata line
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.mutedHex.toInt()
            textSize = 28f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        val metaLine = "${note.fullDate.uppercase()}  ·  ${note.wordCount} WORDS  ·  ${note.readTimeLabel.uppercase()}"
        canvas.drawText(metaLine, pad.toFloat(), (metaTop + 26).toFloat(), metaPaint)

        // Subtle divider
        val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.mutedHex.toInt()
            alpha = 64
            strokeWidth = 2f
        }
        canvas.drawLine(pad.toFloat(), dividerY.toFloat(), (width - pad).toFloat(), dividerY.toFloat(), divPaint)

        // Body
        canvas.save()
        canvas.translate(pad.toFloat(), bodyTop.toFloat())
        bodyLayout.draw(canvas)
        canvas.restore()

        // Footer
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.mutedHex.toInt()
            textSize = 24f
            letterSpacing = 0.14f
        }
        canvas.drawText(
            "FOLIO NOTES & FOCUS  ·  ${theme.name.uppercase()}  ·  ${fontSizePt}PT",
            pad.toFloat(),
            (totalHeight - 54).toFloat(),
            footerPaint
        )

        return bitmap
    }

    private fun renderPdf(
        context: Context,
        note: NoteEntity,
        theme: ExportTheme,
        fontSizePt: Int,
        outFile: File
    ) {
        val pageWidth = 595
        val pageHeight = 842
        val margin = 46
        val contentWidth = pageWidth - margin * 2

        val pdf = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = pdf.startPage(pageInfo)
        val canvas = page.canvas

        canvas.drawColor(theme.bgHex.toInt())

        // Brand kicker
        val kickerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.mutedHex.toInt()
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.2f
        }
        canvas.drawText("FOLIO · ${note.category.uppercase()}", margin.toFloat(), 54f, kickerPaint)

        // Cover card
        val heroRect = RectF(margin.toFloat(), 72f, (pageWidth - margin).toFloat(), 252f)
        val clipPath = Path().apply { addRoundRect(heroRect, 20f, 20f, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clipPath)
        val coverBmp = loadCoverBitmap(context, note)
        if (coverBmp != null) {
            val src = centerCropRect(coverBmp.width, coverBmp.height, heroRect.width(), heroRect.height())
            canvas.drawBitmap(coverBmp, src, heroRect, Paint(Paint.FILTER_BITMAP_FLAG))
            coverBmp.recycle()
        } else {
            val (r, g, b) = note.coverRgb()
            canvas.drawColor(Color.rgb(r, g, b))
        }
        canvas.restore()

        // Title
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textHex.toInt()
            textSize = 24f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val titleLayout = StaticLayout.Builder
            .obtain(note.title, 0, note.title.length, titlePaint, contentWidth)
            .build()
        val titleY = 276f
        canvas.save()
        canvas.translate(margin.toFloat(), titleY)
        titleLayout.draw(canvas)
        canvas.restore()

        val metaY = titleY + titleLayout.height + 16f
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.mutedHex.toInt()
            textSize = 10f
            letterSpacing = 0.08f
        }
        canvas.drawText(
            "${note.fullDate.uppercase()}  ·  ${note.wordCount} WORDS  ·  ${note.readTimeLabel.uppercase()}",
            margin.toFloat(),
            metaY,
            metaPaint
        )

        val bodyY = metaY + 24f
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textHex.toInt()
            textSize = fontSizePt.toFloat()
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val bodyText = note.body.ifBlank { "—" }
        val bodyLayout = StaticLayout.Builder
            .obtain(bodyText, 0, bodyText.length, bodyPaint, contentWidth)
            .setLineSpacing(4f, 1.35f)
            .build()
        canvas.save()
        canvas.clipRect(margin.toFloat(), bodyY, (pageWidth - margin).toFloat(), (pageHeight - 54).toFloat())
        canvas.translate(margin.toFloat(), bodyY)
        bodyLayout.draw(canvas)
        canvas.restore()

        canvas.drawText(
            "FOLIO  ·  ${theme.name}",
            margin.toFloat(),
            (pageHeight - 26).toFloat(),
            metaPaint
        )

        pdf.finishPage(page)
        FileOutputStream(outFile).use { out -> pdf.writeTo(out) }
        pdf.close()
    }

    private fun centerCropRect(srcW: Int, srcH: Int, dstW: Float, dstH: Float): Rect {
        val srcAspect = srcW.toFloat() / srcH.toFloat()
        val dstAspect = dstW / dstH
        return if (srcAspect > dstAspect) {
            val cropW = (srcH * dstAspect).toInt()
            val left = (srcW - cropW) / 2
            Rect(left, 0, left + cropW, srcH)
        } else {
            val cropH = (srcW / dstAspect).toInt()
            val top = (srcH - cropH) / 2
            Rect(0, top, srcW, top + cropH)
        }
    }
}
