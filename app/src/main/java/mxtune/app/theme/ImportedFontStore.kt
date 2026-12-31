package mxtune.app.theme

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.util.UUID

internal class ImportedFontStore(private val context: Context) {
    private val directory = File(context.noBackupFilesDir, "fonts")

    fun file(font: ImportedFont): File = File(directory, font.id)

    fun importFont(uri: Uri, previous: ImportedFont?): ImportedFont {
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException()
        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
            ?.takeIf { it.isNotBlank() }
            ?: throw IOException()
        val imported = ImportedFont(UUID.randomUUID().toString(), name)
        val target = file(imported)
        try {
            val input = context.contentResolver.openInputStream(uri) ?: throw IOException()
            DataInputStream(input.buffered()).use { source ->
                val signature = source.readInt()
                if (signature !in FontSignatures) throw IOException()
                DataOutputStream(target.outputStream().buffered()).use { output ->
                    output.writeInt(signature)
                    var total = Int.SIZE_BYTES
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > MaxFontSize) throw IOException()
                        output.write(buffer, 0, count)
                    }
                }
            }
            if (Typeface.Builder(target).build() == null) throw IOException()
        } catch (failure: Exception) {
            target.delete()
            throw failure
        }
        directory.listFiles()?.forEach { old ->
            if (old.name != imported.id && old.name != previous?.id) old.delete()
        }
        return imported
    }

    private companion object {
        const val MaxFontSize = 16 * 1024 * 1024
        val FontSignatures = setOf(0x00010000, 0x4F54544F, 0x74727565)
    }
}
