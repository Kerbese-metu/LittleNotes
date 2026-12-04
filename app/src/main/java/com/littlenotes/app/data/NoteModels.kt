package com.littlenotes.app.data

import java.util.UUID

enum class BlockType {
    TEXT,
    PHOTO,
    AUDIO
}

data class NoteBlock(
    val id: String = UUID.randomUUID().toString(),
    val type: BlockType = BlockType.TEXT,
    val text: String = "",
    val fileName: String? = null,
    val mimeType: String? = null,
    val durationMillis: Long = 0L,
    val styles: List<TextStyleRange> = emptyList()
)

data class TextStyleRange(
    val start: Int,
    val end: Int,
    val bold: Boolean = false,
    val italic: Boolean = false
)

data class NoteDocument(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val category: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val blocks: List<NoteBlock> = listOf(NoteBlock())
) {
    fun preview(): String = blocks.firstNotNullOfOrNull { block ->
        when (block.type) {
            BlockType.TEXT -> block.text.takeIf(String::isNotBlank)
            BlockType.PHOTO -> "Photo"
            BlockType.AUDIO -> "Audio recording"
        }
    } ?: "Empty note"
}
