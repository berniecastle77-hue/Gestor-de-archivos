package com.example.shizuku

import android.os.Process
import androidx.annotation.Keep
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import kotlin.system.exitProcess
import org.json.JSONArray
import org.json.JSONObject

@Keep
class ShizukuFileService : IShizukuFileService.Stub() {

  override fun getUid(): Int = Process.myUid()

  override fun listDirectoryJson(path: String, showHidden: Boolean): String {
    val dir = File(path)
    if (!dir.exists() || !dir.isDirectory) return "[]"
    val children = dir.listFiles() ?: return "[]"
    val array = JSONArray()
    for (child in children) {
      val name = child.name
      if (!showHidden && name.startsWith(".")) continue
      val isDir = child.isDirectory
      val childCount =
        if (isDir) {
          child.listFiles()?.count { showHidden || !it.name.startsWith(".") } ?: 0
        } else {
          0
        }
      val obj = JSONObject()
      obj.put("name", name)
      obj.put("path", child.absolutePath)
      obj.put("parentPath", child.parentFile?.absolutePath ?: "")
      obj.put("isDir", isDir)
      obj.put("size", if (isDir) 0L else child.length())
      obj.put("lastModified", child.lastModified())
      obj.put("childCount", childCount)
      array.put(obj)
    }
    return array.toString()
  }

  override fun exists(path: String): Boolean = File(path).exists()

  override fun isDirectory(path: String): Boolean = File(path).isDirectory

  override fun fileSize(path: String): Long {
    val f = File(path)
    return if (f.exists() && !f.isDirectory) f.length() else 0L
  }

  override fun mkdirs(path: String): Boolean {
    val dir = File(path)
    return dir.exists() && dir.isDirectory || dir.mkdirs()
  }

  override fun renameOrMove(srcPath: String, dstPath: String): Boolean {
    val src = File(srcPath)
    val dst = File(dstPath)
    if (!src.exists()) return false
    dst.parentFile?.mkdirs()
    if (src.renameTo(dst)) return true
    if (copyRecursively(src, dst)) {
      return if (src.isDirectory) src.deleteRecursively() else src.delete()
    }
    return false
  }

  override fun copyPath(srcPath: String, dstPath: String): Boolean {
    val src = File(srcPath)
    val dst = File(dstPath)
    if (!src.exists()) return false
    return copyRecursively(src, dst)
  }

  override fun deleteRecursively(path: String): Boolean {
    val target = File(path)
    if (!target.exists()) return true
    return if (target.isDirectory) target.deleteRecursively() else target.delete()
  }

  override fun readChunk(path: String, offset: Long, length: Int): ByteArray {
    val file = File(path)
    if (!file.exists() || file.isDirectory || length <= 0) return ByteArray(0)
    val cappedLen = length.coerceAtMost(256 * 1024)
    return RandomAccessFile(file, "r").use { raf ->
      if (offset >= raf.length()) return@use ByteArray(0)
      raf.seek(offset)
      val buf = ByteArray(cappedLen)
      val read = raf.read(buf)
      if (read <= 0) ByteArray(0)
      else if (read == buf.size) buf
      else buf.copyOf(read)
    }
  }

  override fun writeChunk(path: String, data: ByteArray, append: Boolean): Boolean {
    return runCatching {
      val target = File(path)
      target.parentFile?.mkdirs()
      FileOutputStream(target, append).use { fos ->
        if (data.isNotEmpty()) {
          fos.write(data)
        }
      }
      true
    }.getOrDefault(false)
  }

  override fun installApk(path: String): String {
    return runCatching {
      val file = File(path)
      if (!file.exists() || !file.isFile) return "ERROR: Archivo APK no encontrado"
      val size = file.length()
      val process = ProcessBuilder("pm", "install", "-r", "-S", size.toString())
        .redirectErrorStream(true)
        .start()
      file.inputStream().use { input ->
        process.outputStream.use { out ->
          input.copyTo(out)
        }
      }
      val output = process.inputStream.bufferedReader().readText().trim()
      val code = process.waitFor()
      if (code == 0 && output.contains("Success", ignoreCase = true)) {
        "SUCCESS"
      } else {
        "ERROR: ${output.ifBlank { "Código $code" }}"
      }
    }.getOrElse { "ERROR: ${it.message ?: "Error de instalación"}" }
  }

  override fun destroy() {
    exitProcess(0)
  }

  private fun copyRecursively(src: File, dst: File): Boolean {
    return runCatching {
      if (src.isDirectory) {
        if (!dst.exists() && !dst.mkdirs()) return@runCatching false
        val children = src.listFiles() ?: emptyArray()
        for (child in children) {
          if (!copyRecursively(child, File(dst, child.name))) return@runCatching false
        }
        true
      } else {
        dst.parentFile?.mkdirs()
        src.inputStream().use { input ->
          FileOutputStream(dst, false).use { output ->
            input.copyTo(output)
          }
        }
        true
      }
    }.getOrDefault(false)
  }
}
