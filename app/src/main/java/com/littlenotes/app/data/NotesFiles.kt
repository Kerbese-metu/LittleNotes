package com.littlenotes.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.text.Html
import androidx.documentfile.provider.DocumentFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ImportResult(val notes: List<NoteDocument>, val skipped: Int = 0)
data class BackupImportResult(val notes: List<NoteDocument>, val createdMediaFiles: List<File>)

object NotesFiles {
    private const val MAX_BACKUP_MANIFEST_BYTES = 20L * 1024 * 1024
    private const val MAX_BACKUP_MEDIA_FILE_BYTES = 1024L * 1024 * 1024
    private const val MAX_BACKUP_MEDIA_TOTAL_BYTES = 2L * 1024 * 1024 * 1024
    private const val MAX_BACKUP_ENTRIES = 10_000

    private val supportedExtensions = setOf(
        "txt", "md", "markdown", "html", "htm", "json",
        "jpg", "jpeg", "png", "webp", "heic",
        "mp3", "m4a", "aac", "wav", "ogg"
    )

    fun createMediaFile(context: Context, extension: String): File {
        val directory = File(context.filesDir, "media").apply { mkdirs() }
        val safeExtension = extension.lowercase().takeIf { it.matches(Regex("[a-z0-9]{1,10}")) } ?: "bin"
        return File(directory, "${UUID.randomUUID()}.$safeExtension")
    }

    fun exportBackup(context: Context, destination: Uri, notes: List<NoteDocument>): Int {
        val tempFile = File.createTempFile("little-notes-backup-", ".zip", context.cacheDir)
        try {
            val mediaDirectory = File(context.filesDir, "media").canonicalFile
            val mediaFiles = linkedMapOf<String, File>()
            val notesJson = JSONArray()

            notes.forEach { note ->
                val blocksJson = JSONArray()
                note.blocks.forEach { block ->
                    val blockJson = JSONObject()
                        .put("id", block.id)
                        .put("type", block.type.name)
                        .put("text", block.text)
                        .put("mimeType", block.mimeType ?: JSONObject.NULL)
                        .put("durationMillis", block.durationMillis)
                        .put(
                            "styles",
                            JSONArray().apply {
                                block.styles.forEach { style ->
                                    put(
                                        JSONObject()
                                            .put("start", style.start)
                                            .put("end", style.end)
                                            .put("bold", style.bold)
                                            .put("italic", style.italic)
                                    )
                                }
                            }
                        )

                    if (block.type == BlockType.PHOTO || block.type == BlockType.AUDIO) {
                        val fileName = block.fileName
                            ?: throw IOException("A media attachment in '${note.title}' has no filename.")
                        if (fileName.isBlank() || fileName.contains('/') || fileName.contains('\\')) {
                            throw IOException("A media attachment in '${note.title}' has an unsafe filename.")
                        }
                        val file = File(mediaDirectory, fileName).canonicalFile
                        if (file.parentFile != mediaDirectory || !file.isFile) {
                            throw IOException("The attachment '$fileName' in '${note.title}' is missing.")
                        }
                        blockJson.put("mediaPath", "media/$fileName")
                        if (fileName !in mediaFiles) mediaFiles[fileName] = file
                    } else {
                        blockJson.put("mediaPath", JSONObject.NULL)
                    }

                    blocksJson.put(blockJson)
                }
                notesJson.put(
                    JSONObject()
                        .put("id", note.id)
                        .put("title", note.title)
                        .put("category", note.category)
                        .put("updatedAt", note.updatedAt)
                        .put("blocks", blocksJson)
                )
            }

            val manifest = JSONObject()
                .put("format", "little-notes-backup")
                .put("formatVersion", 2)
                .put("exportedAt", System.currentTimeMillis())
                .put("notes", notesJson)

            ZipOutputStream(BufferedOutputStream(FileOutputStream(tempFile))).use { archive ->
                archive.putNextEntry(ZipEntry("notes.json"))
                archive.write(manifest.toString(2).toByteArray(Charsets.UTF_8))
                archive.closeEntry()

                mediaFiles.forEach { (fileName, file) ->
                    archive.putNextEntry(ZipEntry("media/$fileName"))
                    file.inputStream().buffered().use { it.copyTo(archive) }
                    archive.closeEntry()
                }
            }

            val output = context.contentResolver.openOutputStream(destination, "wt")
                ?: throw IOException("Could not write to the selected backup location.")
            output.buffered().use { target ->
                tempFile.inputStream().buffered().use { it.copyTo(target) }
            }
            return notes.size
        } finally {
            tempFile.delete()
        }
    }

    fun isBackupArchive(context: Context, uri: Uri): Boolean {
        val extension = displayName(context, uri).substringAfterLast('.', "").lowercase()
        val mimeType = context.contentResolver.getType(uri).orEmpty().lowercase()
        return extension == "zip" || mimeType == "application/zip" ||
            mimeType == "application/x-zip-compressed"
    }

    fun importBackup(context: Context, uri: Uri): BackupImportResult {
        val stagingDirectory = File(context.cacheDir, "restore-${UUID.randomUUID()}")
        if (!stagingDirectory.mkdir()) throw IOException("Could not prepare temporary backup storage.")

        val stagedMedia = linkedMapOf<String, File>()
        val createdMediaFiles = mutableListOf<File>()
        try {
            var manifestBytes: ByteArray? = null
            var totalMediaBytes = 0L
            var entryCount = 0
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IOException("Could not read the selected backup.")

            ZipInputStream(input.buffered()).use { archive ->
                while (true) {
                    val entry = archive.nextEntry ?: break
                    if (entry.isDirectory) throw IOException("The backup contains an unexpected folder.")
                    entryCount++
                    if (entryCount > MAX_BACKUP_ENTRIES) {
                        throw IOException("The backup contains too many files.")
                    }

                    when {
                        entry.name == "notes.json" -> {
                            if (manifestBytes != null) throw IOException("The backup has multiple manifests.")
                            manifestBytes = readEntryBytes(archive, MAX_BACKUP_MANIFEST_BYTES)
                        }
                        entry.name.startsWith("media/") -> {
                            validateMediaPath(entry.name)
                            if (entry.name in stagedMedia) {
                                throw IOException("The backup contains a duplicate media file.")
                            }
                            val stagedFile = File(stagingDirectory, UUID.randomUUID().toString())
                            val size = copyEntryToFile(
                                archive,
                                stagedFile,
                                MAX_BACKUP_MEDIA_FILE_BYTES
                            )
                            totalMediaBytes += size
                            if (totalMediaBytes > MAX_BACKUP_MEDIA_TOTAL_BYTES) {
                                throw IOException("The backup's media is too large to restore.")
                            }
                            stagedMedia[entry.name] = stagedFile
                        }
                        else -> throw IOException("The backup contains an unsupported file.")
                    }
                    archive.closeEntry()
                }
            }

            val manifest = manifestBytes
                ?: throw IOException("The ZIP does not contain a notes.json backup manifest.")
            val parsed = parseBackupManifest(manifest)
            if (parsed.mediaPaths != stagedMedia.keys) {
                throw IOException("The backup is missing an attachment or contains unused media.")
            }

            val installedMedia = linkedMapOf<String, String>()
            parsed.mediaPaths.forEach { mediaPath ->
                val archiveName = validateMediaPath(mediaPath)
                val stagedFile = stagedMedia[mediaPath]
                    ?: throw IOException("The backup is missing '$mediaPath'.")
                installedMedia[mediaPath] = installBackupMedia(
                    context,
                    archiveName,
                    stagedFile,
                    createdMediaFiles
                )
            }

            val restoredNotes = parsed.notes.map { note ->
                note.copy(
                    blocks = note.blocks.map { block ->
                        if (block.type == BlockType.PHOTO || block.type == BlockType.AUDIO) {
                            val archivePath = block.fileName
                                ?: throw IOException("A backup attachment has no media reference.")
                            val internalName = installedMedia[archivePath]
                                ?: throw IOException("A backup attachment could not be restored.")
                            block.copy(fileName = internalName)
                        } else {
                            block
                        }
                    }
                )
            }
            return BackupImportResult(restoredNotes, createdMediaFiles)
        } catch (error: Exception) {
            try {
                discardImportedMedia(createdMediaFiles)
            } catch (cleanupError: Exception) {
                error.addSuppressed(cleanupError)
            }
            throw error
        } finally {
            stagingDirectory.listFiles()?.forEach { it.delete() }
            stagingDirectory.delete()
        }
    }

    fun discardImportedMedia(files: List<File>) {
        val failedDeletes = files.filter { it.exists() && !it.delete() }
        if (failedDeletes.isNotEmpty()) {
            throw IOException("Could not remove temporary imported media files.")
        }
    }

    fun importUris(context: Context, uris: List<Uri>): ImportResult {
        val notes = mutableListOf<NoteDocument>()
        var skipped = 0
        uris.forEach { uri ->
            val name = displayName(context, uri)
            val extension = name.substringAfterLast('.', "").lowercase()
            val mimeType = context.contentResolver.getType(uri).orEmpty()
            when {
                mimeType.startsWith("audio/") || extension in setOf("mp3", "m4a", "aac", "wav", "ogg") -> {
                    val file = copyUri(context, uri, extension.ifBlank { "audio" })
                    notes += NoteDocument(
                        title = name.substringBeforeLast('.', name),
                        blocks = listOf(
                            NoteBlock(
                                type = BlockType.AUDIO,
                                fileName = file.name,
                                mimeType = mimeType.ifBlank { "audio/*" }
                            )
                        )
                    )
                }
                mimeType.startsWith("image/") || extension in setOf("jpg", "jpeg", "png", "webp", "heic") -> {
                    val file = copyUri(context, uri, extension.ifBlank { "jpg" })
                    notes += NoteDocument(
                        title = name.substringBeforeLast('.', name),
                        blocks = listOf(NoteBlock(type = BlockType.PHOTO, fileName = file.name, mimeType = mimeType))
                    )
                }
                extension == "json" || mimeType == "application/json" -> {
                    val text = context.contentResolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText() }
                        ?: throw IllegalArgumentException("Could not read $name")
                    notes += parseJson(text)
                }
                extension in setOf("txt", "md", "markdown", "html", "htm") ||
                    mimeType.startsWith("text/") -> {
                    val text = context.contentResolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText() }
                        ?: throw IllegalArgumentException("Could not read $name")
                    val body = if (extension == "html" || extension == "htm") {
                        Html.fromHtml(text, Html.FROM_HTML_MODE_COMPACT).toString().trim()
                    } else {
                        text.trimEnd()
                    }
                    notes += NoteDocument(
                        title = name.substringBeforeLast('.', name),
                        blocks = listOf(NoteBlock(text = body))
                    )
                }
                else -> skipped++
            }
        }
        return ImportResult(notes, skipped)
    }

    fun importFolder(context: Context, treeUri: Uri): ImportResult {
        val root = DocumentFile.fromTreeUri(context, treeUri)
            ?: throw IllegalArgumentException("The selected folder is not available.")
        val files = mutableListOf<Uri>()
        collectFiles(root, files, depth = 0)
        return importUris(context, files)
    }

    fun importSharedContent(context: Context, intent: Intent): List<NoteDocument> {
        val sharedText = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
        val text = if (intent.type == "text/html" && sharedText.isNotBlank()) {
            Html.fromHtml(sharedText, Html.FROM_HTML_MODE_COMPACT).toString().trim()
        } else {
            sharedText.trim()
        }
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty().trim()
        val uris = linkedSetOf<Uri>()

        intent.clipData?.let { clip ->
            for (index in 0 until clip.itemCount) {
                clip.getItemAt(index).uri?.let(uris::add)
            }
        }
        @Suppress("DEPRECATION")
        if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
            intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.let(uris::addAll)
        } else {
            intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)?.let(uris::add)
        }

        val attachmentBlocks = mutableListOf<NoteBlock>()
        val importedText = mutableListOf<NoteDocument>()
        uris.forEach { uri ->
            val mime = context.contentResolver.getType(uri).orEmpty()
            when {
                mime.startsWith("image/") -> {
                    val extension = when (mime.substringAfter('/').lowercase()) {
                        "jpeg" -> "jpg"
                        "png", "webp", "heic" -> mime.substringAfter('/').lowercase()
                        else -> "jpg"
                    }
                    val file = copyUri(context, uri, extension)
                    attachmentBlocks += NoteBlock(type = BlockType.PHOTO, fileName = file.name, mimeType = mime)
                }
                mime.startsWith("audio/") -> {
                    val file = copyUri(context, uri, "m4a")
                    attachmentBlocks += NoteBlock(type = BlockType.AUDIO, fileName = file.name, mimeType = mime)
                }
                else -> importedText += importUris(context, listOf(uri)).notes
            }
        }

        val result = importedText.toMutableList()
        if (text.isNotBlank() || attachmentBlocks.isNotEmpty()) {
            val blocks = buildList {
                if (text.isNotBlank()) add(NoteBlock(text = text))
                addAll(attachmentBlocks)
                if (isEmpty()) add(NoteBlock())
            }
            result += NoteDocument(
                title = subject.ifBlank { if (text.isBlank()) "Shared media" else "" },
                blocks = blocks
            )
        }
        return result
    }

    fun copyUri(context: Context, source: Uri, extension: String): File {
        val file = createMediaFile(context, extension.ifBlank { "bin" })
        try {
            val input = context.contentResolver.openInputStream(source)
                ?: throw IllegalArgumentException("Cannot open the selected file.")
            input.use { stream ->
                file.outputStream().use { output -> stream.copyTo(output) }
            }
            return file
        } catch (error: Exception) {
            file.delete()
            throw error
        }
    }

    private fun collectFiles(directory: DocumentFile, output: MutableList<Uri>, depth: Int) {
        if (depth > 8) return
        directory.listFiles().forEach { child ->
            if (child.isDirectory) {
                val name = child.name.orEmpty().lowercase()
                if (name !in setOf("cache", "temp", "tmp", "doodle_preload_cache")) {
                    collectFiles(child, output, depth + 1)
                }
            } else {
                val extension = child.name.orEmpty().substringAfterLast('.', "").lowercase()
                if (extension in supportedExtensions) output += child.uri
            }
        }
    }

    private fun displayName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) return cursor.getString(index)
                }
            }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "Imported note"
    }

    private fun parseJson(text: String): List<NoteDocument> {
        val entries = when (val json = org.json.JSONTokener(text.trim()).nextValue()) {
            is JSONArray -> json
            is JSONObject -> json.optJSONArray("notes") ?: json.optJSONArray("data")
                ?: throw IllegalArgumentException("JSON must contain a notes or data array.")
            else -> throw IllegalArgumentException("Unsupported JSON notes format.")
        }

        return (0 until entries.length()).mapNotNull { index ->
            val item = entries.optJSONObject(index) ?: return@mapNotNull null
            val title = item.optString("title", item.optString("name", "")).trim()
            val body = item.optString(
                "body",
                item.optString("content", item.optString("text", ""))
            )
            if (title.isBlank() && body.isBlank()) return@mapNotNull null
            NoteDocument(
                title = title,
                category = item.optString("category", ""),
                blocks = listOf(NoteBlock(text = body))
            )
        }
    }

    private data class ParsedBackup(val notes: List<NoteDocument>, val mediaPaths: Set<String>)

    private fun parseBackupManifest(bytes: ByteArray): ParsedBackup {
        val manifest = JSONObject(String(bytes, Charsets.UTF_8))
        val formatVersion = manifest.optInt("formatVersion")
        if (manifest.optString("format") != "little-notes-backup" || formatVersion !in 1..2) {
            throw IOException("This backup format version is not supported.")
        }

        val notesJson = manifest.optJSONArray("notes")
            ?: throw IOException("The backup manifest does not contain a notes list.")
        val noteIds = mutableSetOf<String>()
        val blockIds = mutableSetOf<String>()
        val mediaPaths = linkedSetOf<String>()
        val notes = (0 until notesJson.length()).map { noteIndex ->
            val noteJson = notesJson.optJSONObject(noteIndex)
                ?: throw IOException("The backup contains an invalid note.")
            val noteId = noteJson.optString("id").takeIf(String::isNotBlank)
                ?: throw IOException("A backup note has no ID.")
            if (!noteIds.add(noteId)) throw IOException("The backup contains duplicate note IDs.")

            val blocksJson = noteJson.optJSONArray("blocks")
                ?: throw IOException("A note in the backup has no blocks list.")
            if (blocksJson.length() == 0) throw IOException("A note in the backup has no content blocks.")
            val blocks = (0 until blocksJson.length()).map { blockIndex ->
                val blockJson = blocksJson.optJSONObject(blockIndex)
                    ?: throw IOException("The backup contains an invalid note block.")
                val blockId = blockJson.optString("id").takeIf(String::isNotBlank)
                    ?: throw IOException("A backup block has no ID.")
                if (!blockIds.add(blockId)) throw IOException("The backup contains duplicate block IDs.")

                val type = try {
                    BlockType.valueOf(blockJson.optString("type"))
                } catch (error: IllegalArgumentException) {
                    throw IOException("The backup contains an unsupported block type.", error)
                }
                val mediaPath = if (type == BlockType.PHOTO || type == BlockType.AUDIO) {
                    val path = blockJson.optString("mediaPath").takeIf(String::isNotBlank)
                        ?: throw IOException("A backup attachment has no media path.")
                    validateMediaPath(path)
                    mediaPaths += path
                    path
                } else {
                    if (!blockJson.isNull("mediaPath")) {
                        throw IOException("A text block in the backup unexpectedly refers to media.")
                    }
                    null
                }
                val text = blockJson.optString("text")
                val stylesJson = blockJson.optJSONArray("styles") ?: JSONArray()
                val styles = (0 until stylesJson.length()).map { styleIndex ->
                    val styleJson = stylesJson.getJSONObject(styleIndex)
                    val style = TextStyleRange(
                        start = styleJson.getInt("start"),
                        end = styleJson.getInt("end"),
                        bold = styleJson.getBoolean("bold"),
                        italic = styleJson.getBoolean("italic")
                    )
                    if (style.start < 0 || style.end > text.length || style.start >= style.end ||
                        (!style.bold && !style.italic)
                    ) {
                        throw IOException("A backup contains an invalid text-formatting range.")
                    }
                    style
                }

                NoteBlock(
                    id = blockId,
                    type = type,
                    text = text,
                    fileName = mediaPath,
                    mimeType = if (blockJson.isNull("mimeType")) null else blockJson.getString("mimeType"),
                    durationMillis = blockJson.getLong("durationMillis"),
                    styles = styles
                )
            }
            NoteDocument(
                id = noteId,
                title = noteJson.optString("title"),
                category = noteJson.optString("category"),
                updatedAt = noteJson.getLong("updatedAt"),
                blocks = blocks
            )
        }
        return ParsedBackup(notes, mediaPaths)
    }

    private fun validateMediaPath(path: String): String {
        if (!path.startsWith("media/")) throw IOException("The backup contains an unsafe media path.")
        val fileName = path.removePrefix("media/")
        if (fileName.isBlank() || fileName == "." || fileName == ".." ||
            fileName.contains('/') || fileName.contains('\\')
        ) {
            throw IOException("The backup contains an unsafe media filename.")
        }
        return fileName
    }

    private fun installBackupMedia(
        context: Context,
        archiveName: String,
        stagedFile: File,
        createdMediaFiles: MutableList<File>
    ): String {
        val mediaDirectory = File(context.filesDir, "media").apply {
            if (!exists() && !mkdirs()) throw IOException("Could not create media storage.")
        }.canonicalFile
        val originalFile = File(mediaDirectory, archiveName).canonicalFile
        if (originalFile.parentFile != mediaDirectory) {
            throw IOException("The backup contains an unsafe media filename.")
        }
        if (originalFile.isFile && filesMatch(originalFile, stagedFile)) return originalFile.name

        val extension = archiveName.substringAfterLast('.', "")
        val destination = if (originalFile.exists()) {
            createMediaFile(context, extension)
        } else {
            originalFile
        }
        try {
            stagedFile.copyTo(destination, overwrite = false)
            createdMediaFiles += destination
            return destination.name
        } catch (error: Exception) {
            destination.delete()
            throw error
        }
    }

    private fun filesMatch(first: File, second: File): Boolean {
        if (first.length() != second.length()) return false
        return first.inputStream().buffered().use { left ->
            second.inputStream().buffered().use { right ->
                streamsMatch(left, right)
            }
        }
    }

    private fun streamsMatch(left: InputStream, right: InputStream): Boolean {
        val leftBuffer = ByteArray(8192)
        val rightBuffer = ByteArray(8192)
        while (true) {
            val leftCount = left.read(leftBuffer)
            val rightCount = right.read(rightBuffer)
            if (leftCount != rightCount) return false
            if (leftCount < 0) return true
            for (index in 0 until leftCount) {
                if (leftBuffer[index] != rightBuffer[index]) return false
            }
        }
    }

    private fun readEntryBytes(input: InputStream, maxBytes: Long): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > maxBytes) throw IOException("The backup manifest is too large.")
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private fun copyEntryToFile(input: InputStream, destination: File, maxBytes: Long): Long {
        var total = 0L
        destination.outputStream().buffered().use { output ->
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                if (total > maxBytes) throw IOException("A media file in the backup is too large.")
                output.write(buffer, 0, count)
            }
        }
        return total
    }
}
