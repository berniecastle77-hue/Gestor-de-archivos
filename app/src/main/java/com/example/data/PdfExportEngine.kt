package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object PdfExportEngine {

  suspend fun renderEditedPdfToTempFile(
    context: Context,
    sourceItem: FileItem,
    pages: List<PdfPageModel>,
  ): Result<File> = withContext(Dispatchers.IO) {
    runCatching {
      require(pages.isNotEmpty()) { "El PDF debe tener al menos una página" }
      val tempOut = File(context.cacheDir, "pdf_edit_${System.currentTimeMillis()}.pdf")
      var pfd: ParcelFileDescriptor? = null
      var renderer: PdfRenderer? = null
      val pdfDocument = PdfDocument()

      try {
        val hasSourcePages = pages.any { it.sourcePageIndex != null }
        if (hasSourcePages) {
          pfd =
            if (sourceItem.isSafUri) {
              context.contentResolver.openFileDescriptor(Uri.parse(sourceItem.path), "r")
            } else {
              ParcelFileDescriptor.open(File(sourceItem.path), ParcelFileDescriptor.MODE_READ_ONLY)
            }
          if (pfd != null) {
            renderer = PdfRenderer(pfd)
          }
        }

        pages.forEachIndexed { outputIdx, pageModel ->
          val sourceIndex = pageModel.sourcePageIndex
          val normRot = ((pageModel.rotationDegrees % 360) + 360) % 360
          val swapDims = normRot == 90 || normRot == 270

          if (sourceIndex != null && renderer != null && sourceIndex in 0 until renderer.pageCount) {
            val srcPage = renderer.openPage(sourceIndex)
            try {
              val origW = srcPage.width.coerceAtLeast(100)
              val origH = srcPage.height.coerceAtLeast(100)
              val outW = if (swapDims) origH else origW
              val outH = if (swapDims) origW else origH

              val renderScale = (1440f / origW.toFloat()).coerceIn(1.5f, 3.0f)
              val bmpW = (origW * renderScale).toInt().coerceAtLeast(200)
              val bmpH = (origH * renderScale).toInt().coerceAtLeast(200)
              val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
              try {
                bitmap.eraseColor(Color.WHITE)
                srcPage.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

                val pageInfo = PdfDocument.PageInfo.Builder(outW, outH, outputIdx + 1).create()
                val docPage = pdfDocument.startPage(pageInfo)
                val canvas = docPage.canvas
                canvas.drawColor(Color.WHITE)

                val matrix = Matrix().apply {
                  postTranslate(-bmpW / 2f, -bmpH / 2f)
                  postRotate(normRot.toFloat())
                  val rotatedW = if (swapDims) bmpH.toFloat() else bmpW.toFloat()
                  val rotatedH = if (swapDims) bmpW.toFloat() else bmpH.toFloat()
                  postScale(outW / rotatedW, outH / rotatedH)
                  postTranslate(outW / 2f, outH / 2f)
                }
                val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                canvas.drawBitmap(bitmap, matrix, bmpPaint)

                drawAnnotationsOnCanvas(canvas, pageModel.annotations, outW.toFloat(), outH.toFloat())
                pdfDocument.finishPage(docPage)
              } finally {
                bitmap.recycle()
              }
            } finally {
              srcPage.close()
            }
          } else {
            val baseW = 595
            val baseH = 842
            val outW = if (swapDims) baseH else baseW
            val outH = if (swapDims) baseW else baseH
            val pageInfo = PdfDocument.PageInfo.Builder(outW, outH, outputIdx + 1).create()
            val docPage = pdfDocument.startPage(pageInfo)
            val canvas = docPage.canvas
            canvas.drawColor(Color.WHITE)
            drawAnnotationsOnCanvas(canvas, pageModel.annotations, outW.toFloat(), outH.toFloat())
            pdfDocument.finishPage(docPage)
          }
        }

        FileOutputStream(tempOut).use { fos ->
          pdfDocument.writeTo(fos)
        }
      } finally {
        runCatching { pdfDocument.close() }
        runCatching { renderer?.close() }
        runCatching { pfd?.close() }
      }
      tempOut
    }
  }

  suspend fun exportPdf(
    context: Context,
    sourceItem: FileItem,
    pages: List<PdfPageModel>,
    overwriteOriginal: Boolean,
    fallbackDir: File,
  ): Result<File> = withContext(Dispatchers.IO) {
    runCatching {
      val tempOut = renderEditedPdfToTempFile(context, sourceItem, pages).getOrThrow()

      val destFile: File =
        if (overwriteOriginal && !sourceItem.isSafUri) {
          val target = File(sourceItem.path)
          FileInputStream(tempOut).use { input ->
            FileOutputStream(target, false).use { output -> input.copyTo(output) }
          }
          tempOut.delete()
          target
        } else if (overwriteOriginal && sourceItem.isSafUri) {
          context.contentResolver.openOutputStream(Uri.parse(sourceItem.path), "wt")?.use { output ->
            FileInputStream(tempOut).use { input -> input.copyTo(output) }
          } ?: error("El archivo externo es de solo lectura; usa 'Guardar copia'")
          tempOut.delete()
          File(sourceItem.name)
        } else {
          val targetDir =
            if (!sourceItem.isSafUri) File(sourceItem.parentPath).takeIf { it.exists() && it.canWrite() } ?: fallbackDir
            else fallbackDir
          targetDir.mkdirs()
          val baseName = sourceItem.name.removeSuffix(".pdf").removeSuffix(".PDF").ifEmpty { "Documento" }
          val outFile = uniquePdfFile(targetDir, "${baseName}_editado.pdf")
          FileInputStream(tempOut).use { input ->
            FileOutputStream(outFile).use { output -> input.copyTo(output) }
          }
          tempOut.delete()
          outFile
        }

      destFile
    }
  }

  private fun uniquePdfFile(dir: File, desiredName: String): File {
    var candidate = File(dir, desiredName)
    if (!candidate.exists()) return candidate
    val base = desiredName.removeSuffix(".pdf")
    var i = 1
    while (candidate.exists()) {
      candidate = File(dir, "$base ($i).pdf")
      i++
    }
    return candidate
  }

  private fun drawAnnotationsOnCanvas(
    canvas: Canvas,
    annotations: List<PdfAnnotation>,
    pageWidth: Float,
    pageHeight: Float,
  ) {
    annotations.forEach { ann ->
      when (ann) {
        is PdfAnnotation.Stroke -> {
          if (ann.points.isEmpty()) return@forEach
          val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ann.colorArgb.toInt()
            if (ann.isHighlighter) alpha = 95
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = (ann.strokeWidthFraction * pageWidth).coerceAtLeast(2f)
          }
          if (ann.points.size == 1) {
            val p = ann.points.first()
            paint.style = Paint.Style.FILL
            canvas.drawCircle(p.first * pageWidth, p.second * pageHeight, paint.strokeWidth / 2f, paint)
          } else {
            val path = Path()
            val first = ann.points.first()
            path.moveTo(first.first * pageWidth, first.second * pageHeight)
            for (i in 1 until ann.points.size) {
              val pt = ann.points[i]
              path.lineTo(pt.first * pageWidth, pt.second * pageHeight)
            }
            canvas.drawPath(path, paint)
          }
        }

        is PdfAnnotation.TextNote -> {
          val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ann.colorArgb.toInt()
            textSize = (ann.fontSizeFraction * pageWidth).coerceAtLeast(10f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
          }
          val lines = ann.text.lines()
          val lineHeight = paint.textSize * 1.25f
          lines.forEachIndexed { idx, line ->
            canvas.drawText(
              line,
              ann.x * pageWidth,
              ann.y * pageHeight + idx * lineHeight,
              paint,
            )
          }
        }

        is PdfAnnotation.Shape -> {
          val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ann.colorArgb.toInt()
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = (ann.strokeWidthFraction * pageWidth).coerceAtLeast(2f)
          }
          val sx = ann.startX * pageWidth
          val sy = ann.startY * pageHeight
          val ex = ann.endX * pageWidth
          val ey = ann.endY * pageHeight
          val rect = RectF(min(sx, ex), min(sy, ey), max(sx, ex), max(sy, ey))
          when (ann.shapeType) {
            PdfShapeType.RECTANGLE -> canvas.drawRect(rect, paint)
            PdfShapeType.CIRCLE -> canvas.drawOval(rect, paint)
            PdfShapeType.ARROW -> {
              canvas.drawLine(sx, sy, ex, ey, paint)
              val angle = atan2((ey - sy).toDouble(), (ex - sx).toDouble())
              val headLen = (paint.strokeWidth * 4.5f).coerceIn(12f, 28f)
              val a1 = angle - Math.toRadians(28.0)
              val a2 = angle + Math.toRadians(28.0)
              canvas.drawLine(ex, ey, (ex - headLen * cos(a1)).toFloat(), (ey - headLen * sin(a1)).toFloat(), paint)
              canvas.drawLine(ex, ey, (ex - headLen * cos(a2)).toFloat(), (ey - headLen * sin(a2)).toFloat(), paint)
            }
          }
        }

        is PdfAnnotation.Signature -> {
          val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ann.colorArgb.toInt()
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = (0.0045f * pageWidth).coerceAtLeast(2f)
          }
          val boxW = ann.widthFraction * pageWidth
          val boxH = ann.heightFraction * pageHeight
          val left = ann.centerX * pageWidth - boxW / 2f
          val top = ann.centerY * pageHeight - boxH / 2f
          ann.strokes.forEach { stroke ->
            if (stroke.size >= 2) {
              val path = Path()
              path.moveTo(left + stroke.first().first * boxW, top + stroke.first().second * boxH)
              for (i in 1 until stroke.size) {
                path.lineTo(left + stroke[i].first * boxW, top + stroke[i].second * boxH)
              }
              canvas.drawPath(path, paint)
            }
          }
        }
      }
    }
  }
}
