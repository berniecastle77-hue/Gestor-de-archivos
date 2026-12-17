package com.example.data

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.File
import java.nio.ByteOrder
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object AudioEnergyAnalyzer {

  private const val FRAME_STEP_MS = 50
  private const val TIMEOUT_US = 10_000L

  suspend fun analyzeAudioEnergy(
    context: Context,
    item: FileItem,
    knownDurationMs: Long = 0L,
  ): Result<AudioEnergyProfile> = withContext(Dispatchers.IO) {
    runCatching {
      val extractor = MediaExtractor()
      var codec: MediaCodec? = null
      try {
        if (item.isSafUri) {
          extractor.setDataSource(context, Uri.parse(item.path), null)
        } else {
          val f = File(item.path)
          require(f.exists() && f.canRead()) { "No se puede leer el archivo de audio" }
          extractor.setDataSource(f.absolutePath)
        }

        var audioTrackIdx = -1
        var audioFormat: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
          val format = extractor.getTrackFormat(i)
          val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
          if (mime.startsWith("audio/")) {
            audioTrackIdx = i
            audioFormat = format
            break
          }
        }
        require(audioTrackIdx >= 0 && audioFormat != null) { "Pista de audio no encontrada" }
        extractor.selectTrack(audioTrackIdx)

        val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: error("Formato MIME desconocido")
        var sampleRate = audioFormat.getIntegerOrNull(MediaFormat.KEY_SAMPLE_RATE) ?: 44_100
        var channels = audioFormat.getIntegerOrNull(MediaFormat.KEY_CHANNEL_COUNT) ?: 2
        val formatDurationUs = audioFormat.getLongOrNull(MediaFormat.KEY_DURATION) ?: 0L
        val totalDurationMs =
          when {
            knownDurationMs > 0L -> knownDurationMs
            formatDurationUs > 0L -> formatDurationUs / 1000L
            else -> 180_000L
          }

        val frameSamplesPerChannel = (sampleRate * FRAME_STEP_MS / 1000).coerceAtLeast(1)
        val expectedFrames = ((totalDurationMs / FRAME_STEP_MS).toInt() + 16).coerceIn(1, 30_000)
        val frameRmsList = ArrayList<Float>(expectedFrames)

        var accumSumSq = 0.0
        var accumCount = 0L

        codec = MediaCodec.createDecoderByType(mime)
        codec.configure(audioFormat, null, null, 0)
        codec.start()

        val bufferInfo = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false
        var iterationGuard = 0

        while (!outputDone && iterationGuard < 250_000) {
          iterationGuard++
          if (!inputDone) {
            val inIdx = codec.dequeueInputBuffer(TIMEOUT_US)
            if (inIdx >= 0) {
              val inputBuffer = codec.getInputBuffer(inIdx)
              if (inputBuffer != null) {
                val sampleSize = extractor.readSampleData(inputBuffer, 0)
                if (sampleSize < 0) {
                  codec.queueInputBuffer(
                    inIdx,
                    0,
                    0,
                    0L,
                    MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                  )
                  inputDone = true
                } else {
                  codec.queueInputBuffer(
                    inIdx,
                    0,
                    sampleSize,
                    extractor.sampleTime,
                    0,
                  )
                  extractor.advance()
                }
              }
            }
          }

          val outIdx = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
          when {
            outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
              val newFormat = codec.outputFormat
              sampleRate = newFormat.getIntegerOrNull(MediaFormat.KEY_SAMPLE_RATE) ?: sampleRate
              channels = newFormat.getIntegerOrNull(MediaFormat.KEY_CHANNEL_COUNT) ?: channels
            }
            outIdx >= 0 -> {
              val outBuf = codec.getOutputBuffer(outIdx)
              if (outBuf != null && bufferInfo.size > 0) {
                outBuf.position(bufferInfo.offset)
                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                val samplesPerFrameAllChannels =
                  (sampleRate * FRAME_STEP_MS / 1000).coerceAtLeast(1) * channels.coerceAtLeast(1)

                while (shortBuf.hasRemaining()) {
                  val s = shortBuf.get().toDouble() / 32768.0
                  accumSumSq += s * s
                  accumCount++
                  if (accumCount >= samplesPerFrameAllChannels) {
                    val rms = sqrt(accumSumSq / accumCount.toDouble()).toFloat().coerceIn(0f, 1f)
                    frameRmsList.add(rms)
                    accumSumSq = 0.0
                    accumCount = 0L
                  }
                }
              }
              codec.releaseOutputBuffer(outIdx, false)
              if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                outputDone = true
              }
            }
          }
        }

        if (accumCount > 0) {
          val rms = sqrt(accumSumSq / accumCount.toDouble()).toFloat().coerceIn(0f, 1f)
          frameRmsList.add(rms)
        }

        val frames = frameRmsList.toFloatArray()
        require(frames.isNotEmpty()) { "Sin datos de energía de audio" }

        val measuredDurationMs = (frames.size.toLong() * FRAME_STEP_MS).coerceAtLeast(totalDurationMs)
        val (introMs, outroMs) = detectIntroAndOutro(frames, FRAME_STEP_MS, measuredDurationMs)

        AudioEnergyProfile(
          durationMs = knownDurationMs.takeIf { it > 0L } ?: measuredDurationMs,
          frameStepMs = FRAME_STEP_MS,
          rmsFrames = frames,
          detectedIntroMs = introMs,
          detectedOutroMs = outroMs,
        )
      } finally {
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        runCatching { extractor.release() }
      }
    }
  }

  fun detectIntroAndOutro(
    frames: FloatArray,
    frameStepMs: Int,
    durationMs: Long,
  ): Pair<Long, Long> {
    if (frames.isEmpty()) return 0L to durationMs
    val sorted = frames.sortedArray()
    val medianRms = sorted[sorted.size / 2].coerceAtLeast(0.01f)
    val peakRms = sorted[(sorted.size * 0.95).toInt().coerceAtMost(sorted.lastIndex)].coerceAtLeast(0.02f)
    val activeThreshold = (medianRms * 0.45f).coerceIn(0.012f, peakRms * 0.45f)

    // Detect intro: first window of 5 consecutive frames above activeThreshold,
    // capped at 35% of the track so long ambient songs still start within reason.
    val maxIntroFrame = ((durationMs * 0.35).toLong() / frameStepMs).toInt().coerceIn(0, frames.lastIndex)
    var introFrame = 0
    var consecutive = 0
    for (i in 0..maxIntroFrame) {
      if (frames[i] >= activeThreshold) {
        consecutive++
        if (consecutive >= 5) {
          introFrame = (i - 4).coerceAtLeast(0)
          break
        }
      } else {
        consecutive = 0
      }
    }

    // Detect outro: last frame above activeThreshold
    val minOutroFrame = ((durationMs * 0.55).toLong() / frameStepMs).toInt().coerceIn(0, frames.lastIndex)
    var outroFrame = frames.lastIndex
    for (i in frames.lastIndex downTo minOutroFrame) {
      if (frames[i] >= activeThreshold) {
        outroFrame = i
        break
      }
    }

    val introMs = (introFrame.toLong() * frameStepMs).coerceIn(0L, (durationMs * 0.4f).toLong())
    val outroMs = (outroFrame.toLong() * frameStepMs).coerceIn(introMs + 1000L, durationMs)
    return introMs to outroMs
  }

  private fun MediaFormat.getIntegerOrNull(key: String): Int? =
    if (containsKey(key)) runCatching { getInteger(key) }.getOrNull() else null

  private fun MediaFormat.getLongOrNull(key: String): Long? =
    if (containsKey(key)) runCatching { getLong(key) }.getOrNull() else null
}
