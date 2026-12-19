package com.xnotes.platform

import android.content.Context
import android.graphics.Bitmap
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/** Files for the share sheet, written alone into the cache directory the FileProvider exposes. */
object ShareFiles {

    /** [bmp] as `[stem].png`, or null when it could not be written. */
    fun png(context: Context, bmp: Bitmap, stem: String): File? = runCatching {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        File(dir, "$stem.png").also { file -> FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }.getOrNull()

    /** A uniquely named AI handoff image, kept apart from other share jobs until the chooser reads it. */
    fun aiPng(context: Context, bmp: Bitmap): File? = runCatching {
        val dir = File(context.cacheDir, "share/ai").apply { mkdirs() }
        val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
        dir.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
        val file = File(dir, "region-${UUID.randomUUID()}.png")
        val written = FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (written) file else {
            file.delete()
            null
        }
    }.getOrNull()
}
