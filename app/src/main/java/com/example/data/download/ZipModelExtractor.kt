package com.example.data.download

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

object ZipModelExtractor {
    /**
     * Safely extracts a Vosk zip archive into [targetDir], protecting against Zip Slip traversal
     * and flattening a single top-level archive folder if present so `Model(targetDir)` loads directly.
     */
    fun extractSafely(zipFile: File, targetDir: File): File {
        if (targetDir.exists()) targetDir.deleteRecursively()
        targetDir.mkdirs()

        val tempExtractDir = File(targetDir.parentFile, "${targetDir.name}_tmp")
        if (tempExtractDir.exists()) tempExtractDir.deleteRecursively()
        tempExtractDir.mkdirs()

        val canonicalDest = tempExtractDir.canonicalPath
        ZipInputStream(FileInputStream(zipFile)).use { zis ->
            var entry = zis.nextEntry
            val buffer = ByteArray(16 * 1024)
            while (entry != null) {
                val outFile = File(tempExtractDir, entry.name)
                val canonicalOut = outFile.canonicalPath
                if (!canonicalOut.startsWith(canonicalDest + File.separator)) {
                    throw SecurityException("Blocked unsafe zip entry: ${entry.name}")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { out ->
                        var count = zis.read(buffer)
                        while (count != -1) {
                            out.write(buffer, 0, count)
                            count = zis.read(buffer)
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val children = tempExtractDir.listFiles().orEmpty()
        val sourceRoot = if (children.size == 1 && children[0].isDirectory) {
            children[0]
        } else {
            tempExtractDir
        }

        sourceRoot.listFiles().orEmpty().forEach { child ->
            val dest = File(targetDir, child.name)
            if (!child.renameTo(dest)) {
                child.copyRecursively(dest, overwrite = true)
            }
        }
        tempExtractDir.deleteRecursively()
        return targetDir
    }
}
