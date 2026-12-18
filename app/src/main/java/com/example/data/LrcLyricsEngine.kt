package com.example.data

import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class LrcWordSpan(
  val text: String,
  val startMs: Long,
)

data class LrcLine(
  val id: Long = nextLrcLineId(),
  val timestampMs: Long? = null,
  val text: String,
  val words: List<LrcWordSpan> = emptyList(),
)

data class LrcDocument(
  val title: String? = null,
  val artist: String? = null,
  val album: String? = null,
  val author: String? = null,
  val offsetMs: Int = 0,
  val lines: List<LrcLine> = emptyList(),
) {
  val hasSyncedLines: Boolean
    get() = lines.any { it.timestampMs != null && it.text.isNotBlank() }

  val syncedCount: Int
    get() = lines.count { it.timestampMs != null && it.text.isNotBlank() }

  val lyricLineCount: Int
    get() = lines.count { it.text.isNotBlank() }
}

data class AudioEnergyProfile(
  val durationMs: Long,
  val frameStepMs: Int,
  val rmsFrames: FloatArray,
  val detectedIntroMs: Long,
  val detectedOutroMs: Long,
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is AudioEnergyProfile) return false
    return durationMs == other.durationMs &&
      frameStepMs == other.frameStepMs &&
      detectedIntroMs == other.detectedIntroMs &&
      detectedOutroMs == other.detectedOutroMs &&
      rmsFrames.contentEquals(other.rmsFrames)
  }

  override fun hashCode(): Int {
    var result = durationMs.hashCode()
    result = 31 * result + frameStepMs
    result = 31 * result + rmsFrames.contentHashCode()
    result = 31 * result + detectedIntroMs.hashCode()
    result = 31 * result + detectedOutroMs.hashCode()
    return result
  }
}

private val lineIdCounter = AtomicLong(1L)
fun nextLrcLineId(): Long = lineIdCounter.getAndIncrement()

object LrcParser {

  private val timeTagRegex = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
  private val metaTagRegex = Regex("""^\[([a-zA-Z]{2,8}):([^\]]*)]$""")
  private val wordTimeTagRegex = Regex("""<\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?>""")

  fun looksLikeLrc(rawText: String): Boolean {
    if (rawText.isBlank()) return false
    return timeTagRegex.containsMatchIn(rawText) ||
      rawText.lineSequence().any { metaTagRegex.matches(it.trim()) }
  }

  fun parse(rawText: String): LrcDocument {
    var title: String? = null
    var artist: String? = null
    var album: String? = null
    var author: String? = null
    var offsetMs = 0

    val parsedLines = mutableListOf<LrcLine>()
    val normalized = rawText.replace("\r\n", "\n").replace('\r', '\n')

    for (rawLine in normalized.split('\n')) {
      val trimmed = rawLine.trim()
      if (trimmed.isEmpty()) {
        // Keep a single blank separator between sections if previous wasn't blank
        if (parsedLines.isNotEmpty() && parsedLines.last().text.isNotBlank()) {
          parsedLines.add(LrcLine(timestampMs = null, text = ""))
        }
        continue
      }

      val timeMatches = timeTagRegex.findAll(trimmed).toList()
      if (timeMatches.isNotEmpty()) {
        val rawBody = timeTagRegex.replace(trimmed, "").trim()
        val cleanText = wordTimeTagRegex
          .replace(rawBody, "")
          .trim()
        for (match in timeMatches) {
          val tsMs = parseTimestampMatch(match)
          val wordSpans = parseWordSpans(rawBody, tsMs)
          parsedLines.add(LrcLine(timestampMs = tsMs, text = cleanText, words = wordSpans))
        }
        continue
      }

      val metaMatch = metaTagRegex.matchEntire(trimmed)
      if (metaMatch != null) {
        val key = metaMatch.groupValues[1].lowercase(Locale.ROOT)
        val value = metaMatch.groupValues[2].trim()
        when (key) {
          "ti" -> if (value.isNotEmpty()) title = value
          "ar" -> if (value.isNotEmpty()) artist = value
          "al" -> if (value.isNotEmpty()) album = value
          "by" -> if (value.isNotEmpty()) author = value
          "offset" -> offsetMs = value.toIntOrNull() ?: 0
          // Skip other technical tags like [length:], [re:], [ve:]
        }
        continue
      }

      // Plain text line without timestamp
      parsedLines.add(LrcLine(timestampMs = null, text = trimmed))
    }

    // Trim trailing blank line
    while (parsedLines.isNotEmpty() && parsedLines.last().text.isBlank() && parsedLines.last().timestampMs == null) {
      parsedLines.removeAt(parsedLines.lastIndex)
    }

    val hasAnyTimestamp = parsedLines.any { it.timestampMs != null }
    val finalLines =
      if (hasAnyTimestamp && parsedLines.all { it.timestampMs != null }) {
        parsedLines.sortedBy { it.timestampMs }
      } else {
        parsedLines
      }

    return LrcDocument(
      title = title,
      artist = artist,
      album = album,
      author = author,
      offsetMs = offsetMs,
      lines = finalLines,
    )
  }

  private val wordTagCaptureRegex = Regex("""<(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?>""")

  private fun parseWordSpans(rawBody: String, lineTimestampMs: Long): List<LrcWordSpan> {
    val matches = wordTagCaptureRegex.findAll(rawBody).toList()
    if (matches.isEmpty()) return emptyList()
    val spans = mutableListOf<LrcWordSpan>()
    val firstTagStart = matches[0].range.first
    if (firstTagStart > 0) {
      val leading = rawBody.substring(0, firstTagStart)
      if (leading.isNotEmpty()) {
        spans.add(LrcWordSpan(text = leading, startMs = lineTimestampMs))
      }
    }
    for (i in matches.indices) {
      val current = matches[i]
      val startIdx = current.range.last + 1
      val endIdx = if (i + 1 < matches.size) matches[i + 1].range.first else rawBody.length
      val segment = rawBody.substring(startIdx, endIdx)
      if (segment.isNotEmpty()) {
        val ts = parseTimestampValues(
          current.groupValues[1],
          current.groupValues[2],
          current.groupValues[3],
        )
        spans.add(LrcWordSpan(text = segment, startMs = ts))
      }
    }
    return spans
  }

  private fun parseTimestampMatch(match: MatchResult): Long =
    parseTimestampValues(match.groupValues[1], match.groupValues[2], match.groupValues[3])

  private fun parseTimestampValues(minRaw: String, secRaw: String, fracRaw: String): Long {
    val min = minRaw.toLongOrNull() ?: 0L
    val sec = secRaw.toLongOrNull() ?: 0L
    val millis = when (fracRaw.length) {
      0 -> 0L
      1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
      2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
      else -> fracRaw.take(3).toLongOrNull() ?: 0L
    }
    return ((min * 60L + sec) * 1000L + millis).coerceAtLeast(0L)
  }

  fun formatTimestamp(ms: Long): String {
    val clamped = ms.coerceAtLeast(0L)
    val totalSeconds = clamped / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val centis = (clamped % 1000L) / 10L
    return String.format(Locale.US, "[%02d:%02d.%02d]", minutes, seconds, centis)
  }

  fun formatTimestampShort(ms: Long): String {
    val clamped = ms.coerceAtLeast(0L)
    val totalSeconds = clamped / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val centis = (clamped % 1000L) / 10L
    return String.format(Locale.US, "%02d:%02d.%02d", minutes, seconds, centis)
  }

  fun serialize(doc: LrcDocument): String {
    val sb = StringBuilder()
    doc.title?.trim()?.takeIf { it.isNotEmpty() }?.let { sb.append("[ti:$it]\n") }
    doc.artist?.trim()?.takeIf { it.isNotEmpty() }?.let { sb.append("[ar:$it]\n") }
    doc.album?.trim()?.takeIf { it.isNotEmpty() }?.let { sb.append("[al:$it]\n") }
    doc.author?.trim()?.takeIf { it.isNotEmpty() }?.let { sb.append("[by:$it]\n") }
    if (doc.offsetMs != 0) {
      val sign = if (doc.offsetMs > 0) "+" else ""
      sb.append("[offset:$sign${doc.offsetMs}]\n")
    }
    if (sb.isNotEmpty() && doc.lines.isNotEmpty()) {
      sb.append('\n')
    }
    for (line in doc.lines) {
      val ts = line.timestampMs
      if (ts != null) {
        sb.append(formatTimestamp(ts)).append(line.text).append('\n')
      } else {
        sb.append(line.text).append('\n')
      }
    }
    return sb.toString().trimEnd() + if (doc.lines.isNotEmpty() || sb.isNotEmpty()) "\n" else ""
  }

  fun findActiveLineIndex(
    lines: List<LrcLine>,
    positionMs: Long,
    offsetMs: Int = 0,
  ): Int {
    if (lines.isEmpty()) return -1
    val effectiveMs = (positionMs + offsetMs).coerceAtLeast(0L)
    var bestIdx = -1
    var bestTs = Long.MIN_VALUE
    for (i in lines.indices) {
      val ts = lines[i].timestampMs ?: continue
      if (ts <= effectiveMs && ts >= bestTs) {
        bestTs = ts
        bestIdx = i
      }
    }
    return bestIdx
  }

  fun computeLineProgress(
    lines: List<LrcLine>,
    activeIndex: Int,
    positionMs: Long,
    durationMs: Long,
    offsetMs: Int = 0,
  ): Float {
    if (activeIndex !in lines.indices) return 0f
    val line = lines[activeIndex]
    val startMs = line.timestampMs ?: return 0f
    val effectiveMs = (positionMs + offsetMs).coerceAtLeast(0L)
    if (effectiveMs <= startMs) return 0f

    val nextSyncedTs = ((activeIndex + 1) until lines.size)
      .firstOrNull { lines[it].timestampMs != null && lines[it].text.isNotBlank() }
      ?.let { lines[it].timestampMs }

    val fallbackEnd = (startMs + (line.text.length * 110L).coerceIn(2800L, 8500L))
      .let { est -> if (durationMs > startMs) min(durationMs, est) else est }

    val lineEndMs = when {
      nextSyncedTs != null && nextSyncedTs > startMs -> {
        val gap = nextSyncedTs - startMs
        if (gap > 11_000L) min(nextSyncedTs, fallbackEnd) else nextSyncedTs
      }
      else -> fallbackEnd
    }.coerceAtLeast(startMs + 250L)

    if (line.words.size >= 2 && line.words.all { it.startMs >= startMs }) {
      val words = line.words
      val totalChars = words.sumOf { it.text.length }.coerceAtLeast(1)
      var charAcc = 0
      for (i in words.indices) {
        val wStart = words[i].startMs
        val wEnd = if (i + 1 < words.size) words[i + 1].startMs else lineEndMs
        val wLen = words[i].text.length
        if (effectiveMs < wStart) {
          return (charAcc.toFloat() / totalChars).coerceIn(0f, 1f)
        }
        if (effectiveMs <= wEnd || i == words.lastIndex) {
          val wSpan = (wEnd - wStart).coerceAtLeast(120L)
          val wFrac = ((effectiveMs - wStart).toFloat() / wSpan.toFloat()).coerceIn(0f, 1f)
          return ((charAcc + wLen * wFrac) / totalChars).coerceIn(0f, 1f)
        }
        charAcc += wLen
      }
    }

    val span = (lineEndMs - startMs).coerceAtLeast(200L)
    return ((effectiveMs - startMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
  }
}

object LrcSyncEngine {

  fun createFromInputText(
    rawInput: String,
    trackMetadata: AudioTrackMetadata?,
    fallbackTitle: String,
  ): LrcDocument {
    val parsed = LrcParser.parse(rawInput)
    return parsed.copy(
      title = parsed.title ?: trackMetadata?.title ?: fallbackTitle,
      artist = parsed.artist ?: trackMetadata?.artist,
      album = parsed.album ?: trackMetadata?.album,
    )
  }

  fun fillTrackTags(
    doc: LrcDocument,
    trackMetadata: AudioTrackMetadata?,
    fallbackTitle: String,
  ): LrcDocument = doc.copy(
    title = doc.title?.takeIf { it.isNotBlank() } ?: trackMetadata?.title ?: fallbackTitle,
    artist = doc.artist?.takeIf { it.isNotBlank() } ?: trackMetadata?.artist,
    album = doc.album?.takeIf { it.isNotBlank() } ?: trackMetadata?.album,
  )

  fun stampLine(
    doc: LrcDocument,
    index: Int,
    positionMs: Long,
  ): LrcDocument {
    if (index !in doc.lines.indices) return doc
    val updated = doc.lines.toMutableList()
    updated[index] = updated[index].copy(timestampMs = positionMs.coerceAtLeast(0L))
    return doc.copy(lines = updated)
  }

  fun updateLineText(
    doc: LrcDocument,
    index: Int,
    newText: String,
  ): LrcDocument {
    if (index !in doc.lines.indices) return doc
    val updated = doc.lines.toMutableList()
    updated[index] = updated[index].copy(text = newText)
    return doc.copy(lines = updated)
  }

  fun shiftLineTimestamp(
    doc: LrcDocument,
    index: Int,
    deltaMs: Long,
  ): LrcDocument {
    if (index !in doc.lines.indices) return doc
    val target = doc.lines[index]
    val cur = target.timestampMs ?: return doc
    val updated = doc.lines.toMutableList()
    updated[index] = target.copy(timestampMs = (cur + deltaMs).coerceAtLeast(0L))
    return doc.copy(lines = updated)
  }

  fun clearLineTimestamp(
    doc: LrcDocument,
    index: Int,
  ): LrcDocument {
    if (index !in doc.lines.indices) return doc
    val updated = doc.lines.toMutableList()
    updated[index] = updated[index].copy(timestampMs = null)
    return doc.copy(lines = updated)
  }

  fun clearAllTimestamps(doc: LrcDocument): LrcDocument =
    doc.copy(
      offsetMs = 0,
      lines = doc.lines.map { it.copy(timestampMs = null) },
    )

  fun shiftAllTimestamps(doc: LrcDocument, deltaMs: Long): LrcDocument =
    doc.copy(
      lines = doc.lines.map { line ->
        val ts = line.timestampMs
        if (ts != null) line.copy(timestampMs = (ts + deltaMs).coerceAtLeast(0L)) else line
      },
    )

  fun applyOffsetToTimestamps(doc: LrcDocument): LrcDocument {
    if (doc.offsetMs == 0) return doc
    val delta = -doc.offsetMs.toLong()
    return shiftAllTimestamps(doc, delta).copy(offsetMs = 0)
  }

  fun sortByTimestamp(doc: LrcDocument): LrcDocument {
    val synced = doc.lines.filter { it.timestampMs != null }.sortedBy { it.timestampMs }
    val unsynced = doc.lines.filter { it.timestampMs == null }
    return doc.copy(lines = synced + unsynced)
  }

  /**
   * Distributes lyric lines across [startMs, endMs] weighted by sung text length
   * plus extra breathing room on blank stanza breaks.
   */
  fun autoSyncProportional(
    doc: LrcDocument,
    durationMs: Long,
    introMs: Long? = null,
    outroMs: Long? = null,
  ): LrcDocument {
    if (doc.lines.isEmpty() || durationMs <= 1000L) return doc
    val effectiveIntro = (introMs ?: (durationMs * 0.06).toLong().coerceIn(0L, 12_000L))
      .coerceIn(0L, (durationMs * 0.45).toLong())
    val effectiveOutro = (outroMs ?: (durationMs - (durationMs * 0.05).toLong().coerceIn(1000L, 10_000L)))
      .coerceIn(effectiveIntro + 1000L, durationMs)
    val spanMs = (effectiveOutro - effectiveIntro).coerceAtLeast(1000L)

    val weights = computeLineWeights(doc.lines)
    val totalWeight = weights.sum().coerceAtLeast(1.0)
    var accumulated = 0.0
    val updated = ArrayList<LrcLine>(doc.lines.size)

    for (i in doc.lines.indices) {
      val line = doc.lines[i]
      if (line.text.isBlank()) {
        updated.add(line.copy(timestampMs = null))
        accumulated += weights[i]
        continue
      }
      val ratio = accumulated / totalWeight
      val ts = (effectiveIntro + (ratio * spanMs).toLong()).coerceIn(0L, durationMs - 200L)
      updated.add(line.copy(timestampMs = ts))
      accumulated += weights[i]
    }
    return doc.copy(offsetMs = 0, lines = updated)
  }

  /**
   * Aligns lyric lines against real PCM RMS energy frames from AudioEnergyAnalyzer.
   * Snaps each weighted line timestamp toward the strongest local energy onset
   * (vocal/musical entrance) inside a monotonic search window.
   */
  fun autoSyncWithEnergyProfile(
    doc: LrcDocument,
    energyProfile: AudioEnergyProfile,
    customIntroMs: Long? = null,
  ): LrcDocument {
    val durationMs = energyProfile.durationMs
    if (doc.lines.isEmpty() || durationMs <= 1000L || energyProfile.rmsFrames.isEmpty()) {
      return autoSyncProportional(doc, durationMs, introMs = customIntroMs)
    }

    val startMs = (customIntroMs ?: energyProfile.detectedIntroMs)
      .coerceIn(0L, (durationMs * 0.45).toLong())
    val endMs = energyProfile.detectedOutroMs
      .coerceIn(startMs + 1000L, durationMs)
    val spanMs = (endMs - startMs).coerceAtLeast(1000L)

    val weights = computeLineWeights(doc.lines)
    val totalWeight = weights.sum().coerceAtLeast(1.0)
    val step = energyProfile.frameStepMs.coerceAtLeast(10)
    val frames = energyProfile.rmsFrames

    // Precompute local positive energy rise score per frame (onset strength)
    val onsetScores = FloatArray(frames.size)
    for (f in 1 until frames.size) {
      val prevAvg = ((frames.getOrElse(f - 1) { 0f } + frames.getOrElse(f - 2) { 0f }) * 0.5f)
      val nextAvg = ((frames[f] + frames.getOrElse(f + 1) { frames[f] }) * 0.5f)
      val rise = (nextAvg - prevAvg).coerceAtLeast(0f)
      // Favor frames with real vocal energy plus a positive onset jump
      onsetScores[f] = rise * 2.2f + nextAvg * 0.35f
    }

    var accumulated = 0.0
    var lastAssignedMs = -500L
    val updated = ArrayList<LrcLine>(doc.lines.size)

    for (i in doc.lines.indices) {
      val line = doc.lines[i]
      if (line.text.isBlank()) {
        updated.add(line.copy(timestampMs = null))
        accumulated += weights[i]
        continue
      }

      val targetRatio = accumulated / totalWeight
      val targetMs = startMs + (targetRatio * spanMs).toLong()
      val avgLineSlotMs = ((weights[i] / totalWeight) * spanMs).toLong()
      val windowRadiusMs = min(1800L, max(450L, avgLineSlotMs / 2))

      val minAllowedMs = max(0L, max(lastAssignedMs + 420L, targetMs - windowRadiusMs))
      val maxAllowedMs = min(durationMs - 200L, max(minAllowedMs, targetMs + windowRadiusMs))

      val startFrame = (minAllowedMs / step).toInt().coerceIn(0, frames.lastIndex)
      val endFrame = (maxAllowedMs / step).toInt().coerceIn(startFrame, frames.lastIndex)

      var bestFrame = ((targetMs / step).toInt()).coerceIn(startFrame, endFrame)
      var bestCombinedScore = Float.NEGATIVE_INFINITY
      val radiusFloat = windowRadiusMs.toFloat().coerceAtLeast(1f)

      for (f in startFrame..endFrame) {
        val candidateMs = f.toLong() * step
        val distPenalty = abs(candidateMs - targetMs) / radiusFloat * 0.25f
        val score = onsetScores[f] - distPenalty
        if (score > bestCombinedScore) {
          bestCombinedScore = score
          bestFrame = f
        }
      }

      val snappedMs = (bestFrame.toLong() * step).coerceIn(minAllowedMs, maxAllowedMs)
      updated.add(line.copy(timestampMs = snappedMs))
      lastAssignedMs = snappedMs
      accumulated += weights[i]
    }

    return doc.copy(offsetMs = 0, lines = updated)
  }

  private fun computeLineWeights(lines: List<LrcLine>): DoubleArray {
    val weights = DoubleArray(lines.size)
    for (i in lines.indices) {
      val text = lines[i].text.trim()
      if (text.isEmpty()) {
        // Stanza gap pause
        weights[i] = 14.0
      } else {
        // Syllable/character heuristic + base line breath weight
        val charCount = text.count { it.isLetterOrDigit() }
        val wordCount = text.split(Regex("""\s+""")).count { it.isNotBlank() }
        weights[i] = 10.0 + charCount * 0.85 + wordCount * 1.4
      }
    }
    return weights
  }
}
