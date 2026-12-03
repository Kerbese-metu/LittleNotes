package com.littlenotes.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class NotesDatabase(context: Context) : SQLiteOpenHelper(context, "little-notes.db", null, 2) {
    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE notes (
                id TEXT PRIMARY KEY NOT NULL,
                title TEXT NOT NULL,
                category TEXT NOT NULL DEFAULT '',
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE blocks (
                id TEXT PRIMARY KEY NOT NULL,
                note_id TEXT NOT NULL,
                position INTEGER NOT NULL,
                type TEXT NOT NULL,
                text TEXT NOT NULL,
                file_name TEXT,
                mime_type TEXT,
                duration_ms INTEGER NOT NULL,
                FOREIGN KEY(note_id) REFERENCES notes(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX blocks_note_position ON blocks(note_id, position)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE notes ADD COLUMN category TEXT NOT NULL DEFAULT ''")
        }
    }

    fun loadNotes(): List<NoteDocument> {
        val result = mutableListOf<NoteDocument>()
        readableDatabase.query("notes", null, null, null, null, null, "updated_at DESC").use { notes ->
            while (notes.moveToNext()) {
                val noteId = notes.getString(notes.getColumnIndexOrThrow("id"))
                val blocks = mutableListOf<NoteBlock>()
                readableDatabase.query(
                    "blocks",
                    null,
                    "note_id = ?",
                    arrayOf(noteId),
                    null,
                    null,
                    "position ASC"
                ).use { rows ->
                    while (rows.moveToNext()) {
                        blocks += NoteBlock(
                            id = rows.getString(rows.getColumnIndexOrThrow("id")),
                            type = BlockType.valueOf(rows.getString(rows.getColumnIndexOrThrow("type"))),
                            text = rows.getString(rows.getColumnIndexOrThrow("text")),
                            fileName = rows.getString(rows.getColumnIndexOrThrow("file_name")),
                            mimeType = rows.getString(rows.getColumnIndexOrThrow("mime_type")),
                            durationMillis = rows.getLong(rows.getColumnIndexOrThrow("duration_ms"))
                        )
                    }
                }
                result += NoteDocument(
                    id = noteId,
                    title = notes.getString(notes.getColumnIndexOrThrow("title")),
                    category = notes.getString(notes.getColumnIndexOrThrow("category")),
                    updatedAt = notes.getLong(notes.getColumnIndexOrThrow("updated_at")),
                    blocks = blocks.ifEmpty { listOf(NoteBlock()) }
                )
            }
        }
        return result
    }

    fun saveNote(note: NoteDocument) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict(
                "notes",
                null,
                ContentValues().apply {
                    put("id", note.id)
                    put("title", note.title)
                    put("category", note.category)
                    put("updated_at", note.updatedAt)
                },
                SQLiteDatabase.CONFLICT_REPLACE
            )
            db.delete("blocks", "note_id = ?", arrayOf(note.id))
            note.blocks.forEachIndexed { index, block ->
                db.insertOrThrow("blocks", null, blockValues(note.id, index, block))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun deleteNote(noteId: String) {
        writableDatabase.delete("notes", "id = ?", arrayOf(noteId))
    }

    fun addImportedNotes(notes: List<NoteDocument>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            notes.forEach { note ->
                db.insertWithOnConflict(
                    "notes",
                    null,
                    ContentValues().apply {
                        put("id", note.id)
                        put("title", note.title)
                        put("category", note.category)
                        put("updated_at", note.updatedAt)
                    },
                    SQLiteDatabase.CONFLICT_REPLACE
                )
                db.delete("blocks", "note_id = ?", arrayOf(note.id))
                note.blocks.forEachIndexed { index, block ->
                    db.insertOrThrow("blocks", null, blockValues(note.id, index, block))
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun blockValues(noteId: String, position: Int, block: NoteBlock) =
        ContentValues().apply {
            put("id", block.id)
            put("note_id", noteId)
            put("position", position)
            put("type", block.type.name)
            put("text", block.text)
            put("file_name", block.fileName)
            put("mime_type", block.mimeType)
            put("duration_ms", block.durationMillis)
        }
}
