package com.xnotes.platform

import android.util.AtomicFile
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Atomic persistence for the private recovery copy of the currently open document.
 * AtomicFile keeps the previous complete generation until the new one is finished,
 * and restores that generation if the process stops in the middle of a write.
 */
internal class AtomicSessionFile(file: File) {
    private val atomicFile = AtomicFile(file)

    fun write(writer: (FileOutputStream) -> Unit) {
        var stream: FileOutputStream? = null
        try {
            stream = atomicFile.startWrite()
            writer(stream)
            atomicFile.finishWrite(stream)
            stream = null
        } catch (failure: Throwable) {
            stream?.let { atomicFile.failWrite(it) }
            throw failure
        }
    }

    fun openRead(): FileInputStream = atomicFile.openRead()

    fun delete() = atomicFile.delete()
}
