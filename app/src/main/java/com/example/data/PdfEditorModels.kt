package com.example.data

import java.util.UUID
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

enum class PdfTool(val label: String) {
  VIEW_PAN("Navegar"),
  PEN("Lápiz"),
  HIGHLIGHTER("Resaltar"),
  TEXT("Texto"),
  RECTANGLE("Recuadro"),
  ARROW("Flecha"),
  CIRCLE("Círculo"),
  SIGNATURE("Firma"),
  ERASER("Borrador"),
}

enum class PdfShapeType {
  RECTANGLE,
  CIRCLE,
  ARROW,
}

sealed interface PdfAnnotation {
  val id: String
  val colorArgb: Long

  data class Stroke(
    override val id: String = UUID.randomUUID().toString(),
    val points: List<Pair<Float, Float>>,
    override val colorArgb: Long,
    val strokeWidthFraction: Float,
    val isHighlighter: Boolean,
  ) : PdfAnnotation

  data class TextNote(
    override val id: String = UUID.randomUUID().toString(),
    val x: Float,
    val y: Float,
    val text: String,
    override val colorArgb: Long,
    val fontSizeFraction: Float = 0.032f,
  ) : PdfAnnotation

  data class Shape(
    override val id: String = UUID.randomUUID().toString(),
    val shapeType: PdfShapeType,
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    override val colorArgb: Long,
    val strokeWidthFraction: Float = 0.005f,
  ) : PdfAnnotation

  data class Signature(
    override val id: String = UUID.randomUUID().toString(),
    val strokes: List<List<Pair<Float, Float>>>, // normalized 0..1 inside signature bounding box
    val centerX: Float,
    val centerY: Float,
    val widthFraction: Float = 0.28f,
    val heightFraction: Float = 0.12f,
    override val colorArgb: Long,
  ) : PdfAnnotation
}

data class PdfPageModel(
  val id: String = UUID.randomUUID().toString(),
  val sourcePageIndex: Int?, // null = newly inserted blank page
  val rotationDegrees: Int = 0,
  val annotations: List<PdfAnnotation> = emptyList(),
  val redoStack: List<PdfAnnotation> = emptyList(),
)

object PdfAnnotationGeometry {

  fun rotatePointClockwise(x: Float, y: Float): Pair<Float, Float> =
    (1f - y).coerceIn(0f, 1f) to x.coerceIn(0f, 1f)

  fun rotateAnnotationClockwise(annotation: PdfAnnotation): PdfAnnotation =
    when (annotation) {
      is PdfAnnotation.Stroke -> annotation.copy(
        points = annotation.points.map { (x, y) -> rotatePointClockwise(x, y) },
      )
      is PdfAnnotation.TextNote -> {
        val (nx, ny) = rotatePointClockwise(annotation.x, annotation.y)
        annotation.copy(x = nx, y = ny)
      }
      is PdfAnnotation.Shape -> {
        val (sx, sy) = rotatePointClockwise(annotation.startX, annotation.startY)
        val (ex, ey) = rotatePointClockwise(annotation.endX, annotation.endY)
        annotation.copy(startX = sx, startY = sy, endX = ex, endY = ey)
      }
      is PdfAnnotation.Signature -> {
        val (cx, cy) = rotatePointClockwise(annotation.centerX, annotation.centerY)
        annotation.copy(
          centerX = cx,
          centerY = cy,
          widthFraction = annotation.heightFraction,
          heightFraction = annotation.widthFraction,
          strokes = annotation.strokes.map { s -> s.map { (px, py) -> rotatePointClockwise(px, py) } },
        )
      }
    }

  fun translateAnnotation(annotation: PdfAnnotation, dx: Float, dy: Float): PdfAnnotation =
    when (annotation) {
      is PdfAnnotation.TextNote -> annotation.copy(
        x = (annotation.x + dx).coerceIn(0.02f, 0.92f),
        y = (annotation.y + dy).coerceIn(0.03f, 0.97f),
      )
      is PdfAnnotation.Signature -> annotation.copy(
        centerX = (annotation.centerX + dx).coerceIn(0.08f, 0.92f),
        centerY = (annotation.centerY + dy).coerceIn(0.05f, 0.95f),
      )
      is PdfAnnotation.Shape -> annotation.copy(
        startX = (annotation.startX + dx).coerceIn(0f, 1f),
        startY = (annotation.startY + dy).coerceIn(0f, 1f),
        endX = (annotation.endX + dx).coerceIn(0f, 1f),
        endY = (annotation.endY + dy).coerceIn(0f, 1f),
      )
      is PdfAnnotation.Stroke -> annotation.copy(
        points = annotation.points.map { (px, py) -> (px + dx).coerceIn(0f, 1f) to (py + dy).coerceIn(0f, 1f) },
      )
    }

  fun hitTest(annotation: PdfAnnotation, x: Float, y: Float, threshold: Float = 0.045f): Boolean =
    when (annotation) {
      is PdfAnnotation.Stroke -> {
        if (annotation.points.isEmpty()) false
        else if (annotation.points.size == 1) {
          val p = annotation.points.first()
          hypot(x - p.first, y - p.second) <= threshold
        } else {
          annotation.points.zipWithNext().any { (a, b) ->
            distanceToSegment(x, y, a.first, a.second, b.first, b.second) <= threshold
          }
        }
      }
      is PdfAnnotation.TextNote -> {
        val approxWidth = (annotation.text.length * annotation.fontSizeFraction * 0.52f).coerceIn(0.10f, 0.55f)
        val approxHeight = (annotation.fontSizeFraction * 1.4f).coerceAtLeast(0.045f)
        x in (annotation.x - 0.03f)..(annotation.x + approxWidth + 0.03f) &&
          y in (annotation.y - approxHeight - 0.02f)..(annotation.y + 0.03f)
      }
      is PdfAnnotation.Shape -> {
        val left = min(annotation.startX, annotation.endX) - threshold
        val right = max(annotation.startX, annotation.endX) + threshold
        val top = min(annotation.startY, annotation.endY) - threshold
        val bottom = max(annotation.startY, annotation.endY) + threshold
        when (annotation.shapeType) {
          PdfShapeType.ARROW ->
            distanceToSegment(x, y, annotation.startX, annotation.startY, annotation.endX, annotation.endY) <= threshold
          PdfShapeType.RECTANGLE, PdfShapeType.CIRCLE ->
            x in left..right && y in top..bottom && (
              abs(x - min(annotation.startX, annotation.endX)) <= threshold ||
                abs(x - max(annotation.startX, annotation.endX)) <= threshold ||
                abs(y - min(annotation.startY, annotation.endY)) <= threshold ||
                abs(y - max(annotation.startY, annotation.endY)) <= threshold ||
                (abs(annotation.endX - annotation.startX) < 0.12f && abs(annotation.endY - annotation.startY) < 0.12f)
              )
        }
      }
      is PdfAnnotation.Signature -> {
        val halfW = annotation.widthFraction / 2f + 0.02f
        val halfH = annotation.heightFraction / 2f + 0.02f
        x in (annotation.centerX - halfW)..(annotation.centerX + halfW) &&
          y in (annotation.centerY - halfH)..(annotation.centerY + halfH)
      }
    }

  private fun distanceToSegment(
    px: Float,
    py: Float,
    x1: Float,
    y1: Float,
    x2: Float,
    y2: Float,
  ): Float {
    val dx = x2 - x1
    val dy = y2 - y1
    val lenSq = dx * dx + dy * dy
    if (lenSq <= 1e-7f) return hypot(px - x1, py - y1)
    val t = (((px - x1) * dx + (py - y1) * dy) / lenSq).coerceIn(0f, 1f)
    val projX = x1 + t * dx
    val projY = y1 + t * dy
    return hypot(px - projX, py - projY)
  }
}
