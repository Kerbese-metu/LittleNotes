package com.littlenotes.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.text.Html
import androidx.documentfile.provider.DocumentFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class ImportResult(val notes: List<NoteDocument>, val skipped: Int = 0)

object NotesFiles {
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
}
