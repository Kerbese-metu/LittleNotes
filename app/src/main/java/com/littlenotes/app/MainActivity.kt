package com.littlenotes.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.littlenotes.app.data.BlockType
import com.littlenotes.app.data.NoteBlock
import com.littlenotes.app.data.NoteDocument
import com.littlenotes.app.data.NotesDatabase
import com.littlenotes.app.data.NotesFiles
import com.littlenotes.app.data.TextStyleRange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

private val Ink = Color(0xFF292A24)
private val Olive = Color(0xFF586B4D)
private const val LastOpenNoteKey = "last_open_note_id"

private fun NoteBlock.toAnnotatedString(): AnnotatedString = buildAnnotatedString {
    append(text)
    styles.forEach { style ->
        val start = style.start.coerceIn(0, text.length)
        val end = style.end.coerceIn(start, text.length)
        if (start < end) {
            addStyle(
                SpanStyle(
                    fontWeight = if (style.bold) FontWeight.Bold else null,
                    fontStyle = if (style.italic) FontStyle.Italic else null
                ),
                start,
                end
            )
        }
    }
}

private fun stylesFrom(annotated: AnnotatedString): List<TextStyleRange> {
    if (annotated.isEmpty()) return emptyList()
    val bold = BooleanArray(annotated.length)
    val italic = BooleanArray(annotated.length)
    annotated.spanStyles.forEach { range ->
        val start = range.start.coerceIn(0, annotated.length)
        val end = range.end.coerceIn(start, annotated.length)
        for (index in start until end) {
            if (range.item.fontWeight == FontWeight.Bold) bold[index] = true
            if (range.item.fontStyle == FontStyle.Italic) italic[index] = true
        }
    }
    return compressStyles(bold, italic)
}

private fun compressStyles(bold: BooleanArray, italic: BooleanArray): List<TextStyleRange> {
    val result = mutableListOf<TextStyleRange>()
    var start = 0
    while (start < bold.size) {
        if (!bold[start] && !italic[start]) {
            start++
            continue
        }
        val isBold = bold[start]
        val isItalic = italic[start]
        var end = start + 1
        while (end < bold.size && bold[end] == isBold && italic[end] == isItalic) end++
        result += TextStyleRange(start, end, isBold, isItalic)
        start = end
    }
    return result
}

private fun sliceStyles(styles: List<TextStyleRange>, start: Int, end: Int): List<TextStyleRange> =
    styles.mapNotNull { style ->
        val overlapStart = maxOf(style.start, start)
        val overlapEnd = minOf(style.end, end)
        if (overlapStart < overlapEnd) {
            style.copy(start = overlapStart - start, end = overlapEnd - start)
        } else {
            null
        }
    }

private fun toggleStyle(
    block: NoteBlock,
    selection: TextRange,
    toggleBold: Boolean
): List<TextStyleRange>? {
    val start = selection.min.coerceIn(0, block.text.length)
    val end = selection.max.coerceIn(0, block.text.length)
    if (start == end) return null

    val bold = BooleanArray(block.text.length)
    val italic = BooleanArray(block.text.length)
    block.styles.forEach { style ->
        val rangeStart = style.start.coerceIn(0, block.text.length)
        val rangeEnd = style.end.coerceIn(rangeStart, block.text.length)
        for (index in rangeStart until rangeEnd) {
            if (style.bold) bold[index] = true
            if (style.italic) italic[index] = true
        }
    }
    val enabled = (start until end).all { if (toggleBold) bold[it] else italic[it] }
    for (index in start until end) {
        if (toggleBold) bold[index] = !enabled else italic[index] = !enabled
    }
    return compressStyles(bold, italic)
}

class MainActivity : ComponentActivity() {
    private var sharedIntent by mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sharedIntent = intent.takeIf { it.action == Intent.ACTION_SEND || it.action == Intent.ACTION_SEND_MULTIPLE }
        setContent {
            LittleNotesApp(
                sharedIntent = sharedIntent,
                onShareHandled = { sharedIntent = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        sharedIntent = intent.takeIf {
            it.action == Intent.ACTION_SEND || it.action == Intent.ACTION_SEND_MULTIPLE
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LittleNotesApp(sharedIntent: Intent?, onShareHandled: () -> Unit) {
    val context = LocalContext.current
    val database = remember { NotesDatabase(context.applicationContext) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val preferences = remember {
        context.getSharedPreferences("preferences", Context.MODE_PRIVATE)
    }
    val noteListState = rememberLazyListState()
    var notes by remember { mutableStateOf(emptyList<NoteDocument>()) }
    var draft by remember { mutableStateOf<NoteDocument?>(null) }
    var search by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var customCategories by remember {
        mutableStateOf(preferences.getStringSet("categories", mutableSetOf<String>()).orEmpty().toSet())
    }
    var selectedNoteIds by remember { mutableStateOf(emptySet<String>()) }
    var darkTheme by remember {
        mutableStateOf(preferences.getBoolean("dark_theme", false))
    }
    var cameraOpen by remember { mutableStateOf(false) }
    var mediaMenu by remember { mutableStateOf(false) }
    var showBulkCategoryDialog by remember { mutableStateOf(false) }
    var showNewCategoryDialog by remember { mutableStateOf(false) }
    var addingCategoryForBulk by remember { mutableStateOf(false) }
    var categoryName by remember { mutableStateOf("") }
    var noteToDelete by remember { mutableStateOf<NoteDocument?>(null) }
    var activeTextBlock by remember(draft?.id) {
        mutableStateOf(draft?.blocks?.firstOrNull { it.type == BlockType.TEXT }?.id)
    }
    var focusRequestBlock by remember(draft?.id) { mutableStateOf<String?>(null) }
    var cursorPosition by remember(draft?.id) { mutableIntStateOf(0) }
    var activeSelection by remember(draft?.id) { mutableStateOf(TextRange.Zero) }
    val categories = (customCategories + notes.map { it.category.trim() }
        .filter { it.isNotBlank() }).distinct().sorted()

    fun persistCategory(category: String) {
        val normalized = category.trim()
        if (normalized.isBlank()) return
        val updated = customCategories + normalized
        customCategories = updated
        preferences.edit().putStringSet("categories", updated.toMutableSet()).apply()
    }

    fun toggleNoteSelection(noteId: String) {
        selectedNoteIds = if (noteId in selectedNoteIds) {
            selectedNoteIds - noteId
        } else {
            selectedNoteIds + noteId
        }
    }

    fun applyCategoryToSelection(category: String) {
        val selectedIds = selectedNoteIds
        if (selectedIds.isEmpty()) return
        scope.launch {
            try {
                val updatedAt = System.currentTimeMillis()
                withContext(Dispatchers.IO) {
                    database.updateCategories(selectedIds, category, updatedAt)
                }
                notes = notes.map { note ->
                    if (note.id in selectedIds) note.copy(category = category, updatedAt = updatedAt)
                    else note
                }.sortedByDescending { it.updatedAt }
                selectedNoteIds = emptySet()
                showBulkCategoryDialog = false
            } catch (error: Exception) {
                snackbar.showSnackbar("Could not change categories: ${error.message ?: "Database error."}")
            }
        }
    }

    suspend fun saveDocument(document: NoteDocument) {
        if (document.title.isBlank() && document.blocks.all {
                it.type == BlockType.TEXT && it.text.isBlank()
            }) return
        val saved = document.copy(
            category = document.category.trim(),
            updatedAt = System.currentTimeMillis()
        )
        withContext(Dispatchers.IO) { database.saveNote(saved) }
        notes = (notes.filterNot { it.id == saved.id } + saved).sortedByDescending { it.updatedAt }
    }

    fun insertBlock(block: NoteBlock) {
        val document = draft ?: return
        val index = document.blocks.indexOfFirst { it.id == activeTextBlock && it.type == BlockType.TEXT }
        val updatedBlocks = if (index >= 0) {
            val textBlock = document.blocks[index]
            val split = cursorPosition.coerceIn(0, textBlock.text.length)
            val before = textBlock.copy(
                text = textBlock.text.substring(0, split),
                styles = sliceStyles(textBlock.styles, 0, split)
            )
            val after = NoteBlock(
                text = textBlock.text.substring(split),
                styles = sliceStyles(textBlock.styles, split, textBlock.text.length)
            )
            activeTextBlock = after.id
            focusRequestBlock = after.id
            cursorPosition = 0
            activeSelection = TextRange.Zero
            document.blocks.take(index) + before + block + after + document.blocks.drop(index + 1)
        } else {
            val after = NoteBlock()
            activeTextBlock = after.id
            focusRequestBlock = after.id
            cursorPosition = 0
            activeSelection = TextRange.Zero
            document.blocks + block + after
        }
        draft = document.copy(blocks = updatedBlocks)
    }

    fun moveAttachmentToCursor(blockId: String) {
        val document = draft ?: return
        val moving = document.blocks.firstOrNull { it.id == blockId } ?: return
        val remaining = document.blocks.filterNot { it.id == blockId }
        val targetIndex = remaining.indexOfFirst {
            it.id == activeTextBlock && it.type == BlockType.TEXT
        }
        if (targetIndex < 0) {
            scope.launch { snackbar.showSnackbar("Tap where you want the photo, then choose Move to cursor.") }
            return
        }
        val target = remaining[targetIndex]
        val split = cursorPosition.coerceIn(0, target.text.length)
        val before = target.copy(
            text = target.text.substring(0, split),
            styles = sliceStyles(target.styles, 0, split)
        )
        val after = NoteBlock(
            text = target.text.substring(split),
            styles = sliceStyles(target.styles, split, target.text.length)
        )
        val reordered = remaining.take(targetIndex) + before + moving + after +
            remaining.drop(targetIndex + 1)
        activeTextBlock = after.id
        focusRequestBlock = after.id
        cursorPosition = 0
        activeSelection = TextRange.Zero
        draft = document.copy(blocks = reordered)
    }

    fun toggleActiveTextStyle(toggleBold: Boolean) {
        val document = draft ?: return
        val blockId = activeTextBlock ?: return
        val index = document.blocks.indexOfFirst { it.id == blockId && it.type == BlockType.TEXT }
        if (index < 0) return
        val block = document.blocks[index]
        val styles = toggleStyle(block, activeSelection, toggleBold)
        if (styles == null) {
            scope.launch { snackbar.showSnackbar("Select text first to apply bold or italic.") }
            return
        }
        draft = document.copy(blocks = document.blocks.mapIndexed { blockIndex, item ->
            if (blockIndex == index) item.copy(styles = styles) else item
        })
    }

    fun openNote(note: NoteDocument) {
        preferences.edit().putString(LastOpenNoteKey, note.id).apply()
        draft = note
    }

    fun closeEditor(document: NoteDocument) {
        scope.launch {
            try {
                saveDocument(document)
                preferences.edit().remove(LastOpenNoteKey).apply()
                draft = null
            } catch (error: Exception) {
                snackbar.showSnackbar("Could not save note: ${error.message ?: "Database error."}")
            }
        }
    }

    BackHandler(enabled = draft != null) {
        draft?.let(::closeEditor)
    }
    BackHandler(enabled = cameraOpen) {
        cameraOpen = false
    }

    fun addMediaFile(file: File, type: BlockType, mimeType: String?) {
        insertBlock(NoteBlock(type = type, fileName = file.name, mimeType = mimeType))
    }

    val backupExport = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) scope.launch {
            try {
                val count = withContext(Dispatchers.IO) {
                    NotesFiles.exportBackup(context, uri, notes)
                }
                snackbar.showSnackbar("Backup saved with $count note(s).")
            } catch (error: Exception) {
                snackbar.showSnackbar("Backup export failed: ${error.message ?: "Could not write the backup."}")
            }
        }
    }
    val fileImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            try {
                val backupUris = uris.filter { NotesFiles.isBackupArchive(context, it) }
                if (backupUris.isNotEmpty()) {
                    if (uris.size != 1) {
                        throw IllegalArgumentException("Select a backup ZIP by itself.")
                    }
                    val backup = withContext(Dispatchers.IO) {
                        NotesFiles.importBackup(context, backupUris.single())
                    }
                    try {
                        withContext(Dispatchers.IO) { database.addImportedNotes(backup.notes) }
                    } catch (error: Exception) {
                        try {
                            withContext(Dispatchers.IO) {
                                NotesFiles.discardImportedMedia(backup.createdMediaFiles)
                            }
                        } catch (cleanupError: Exception) {
                            error.addSuppressed(cleanupError)
                        }
                        throw error
                    }
                    val restoredIds = backup.notes.map { it.id }.toSet()
                    notes = (notes.filterNot { it.id in restoredIds } + backup.notes)
                        .sortedByDescending { it.updatedAt }
                    snackbar.showSnackbar(
                        "Restored ${backup.notes.size} note(s); matching notes replaced, other notes kept."
                    )
                } else {
                    val result = withContext(Dispatchers.IO) { NotesFiles.importUris(context, uris) }
                    if (result.notes.isNotEmpty()) {
                        withContext(Dispatchers.IO) { database.addImportedNotes(result.notes) }
                        notes = (notes + result.notes).distinctBy { it.id }
                            .sortedByDescending { it.updatedAt }
                    }
                    val message = buildString {
                        append("Imported ${result.notes.size} item(s)")
                        if (result.skipped > 0) append("; skipped ${result.skipped} unsupported file(s)")
                    }
                    snackbar.showSnackbar(message)
                }
            } catch (error: Exception) {
                val cleanupWarning = error.suppressed.firstOrNull()?.message?.let { " $it" }.orEmpty()
                snackbar.showSnackbar(
                    "Import failed: ${error.message ?: "Could not read the selected files."}$cleanupWarning"
                )
            }
        }
    }
    val folderImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) scope.launch {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
                val result = withContext(Dispatchers.IO) { NotesFiles.importFolder(context, uri) }
                if (result.notes.isNotEmpty()) {
                    withContext(Dispatchers.IO) { database.addImportedNotes(result.notes) }
                    notes = (notes + result.notes).distinctBy { it.id }.sortedByDescending { it.updatedAt }
                }
                snackbar.showSnackbar("Imported ${result.notes.size} item(s); skipped ${result.skipped}.")
            } catch (error: Exception) {
                snackbar.showSnackbar("Folder import failed: ${error.message ?: "Could not read the selected folder."}")
            }
        }
    }
    val galleryPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) scope.launch {
            try {
                val file = withContext(Dispatchers.IO) { NotesFiles.copyUri(context, uri, "jpg") }
                addMediaFile(file, BlockType.PHOTO, "image/*")
            } catch (error: Exception) {
                snackbar.showSnackbar("Could not add photo: ${error.message}")
            }
        }
    }
    val mediaImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            try {
                val imported = withContext(Dispatchers.IO) { NotesFiles.importUris(context, uris) }
                val attachments = imported.notes.flatMap { it.blocks }
                    .filter { it.type == BlockType.PHOTO || it.type == BlockType.AUDIO }
                if (attachments.isEmpty()) {
                    snackbar.showSnackbar("No supported photo or audio files were selected.")
                } else {
                    attachments.forEach(::insertBlock)
                    snackbar.showSnackbar("Added ${attachments.size} attachment(s).")
                }
            } catch (error: Exception) {
                snackbar.showSnackbar("Could not add media: ${error.message}")
            }
        }
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) cameraOpen = true
        else scope.launch { snackbar.showSnackbar("Camera permission is needed to take a photo.") }
    }
    LaunchedEffect(Unit) {
        if (sharedIntent != null) return@LaunchedEffect
        try {
            notes = withContext(Dispatchers.IO) { database.loadNotes() }
            val lastNoteId = preferences.getString(LastOpenNoteKey, null)
            val lastNote = notes.firstOrNull { it.id == lastNoteId }
            if (lastNote != null) {
                draft = lastNote
            } else if (lastNoteId != null) {
                preferences.edit().remove(LastOpenNoteKey).apply()
            }
        } catch (error: Exception) {
            snackbar.showSnackbar("Could not load notes: ${error.message ?: "Database error."}")
        }
    }
    LaunchedEffect(sharedIntent) {
        val incoming = sharedIntent ?: return@LaunchedEffect
        try {
            notes = withContext(Dispatchers.IO) { database.loadNotes() }
            val imported = withContext(Dispatchers.IO) { NotesFiles.importSharedContent(context, incoming) }
            if (imported.isNotEmpty()) {
                withContext(Dispatchers.IO) { database.addImportedNotes(imported) }
                notes = (notes + imported).distinctBy { it.id }.sortedByDescending { it.updatedAt }
                snackbar.showSnackbar("Added ${imported.size} shared item(s).")
            } else {
                snackbar.showSnackbar("The shared item did not contain readable text or media.")
            }
        } catch (error: Exception) {
            snackbar.showSnackbar("Could not import shared item: ${error.message}")
        } finally {
            onShareHandled()
        }
    }
    LaunchedEffect(draft?.id, draft?.title, draft?.category, draft?.blocks) {
        val current = draft ?: return@LaunchedEffect
        if (current.title.isBlank() && current.blocks.all {
                it.type == BlockType.TEXT && it.text.isBlank()
            }) return@LaunchedEffect
        delay(500)
        try {
            saveDocument(current)
        } catch (error: Exception) {
            snackbar.showSnackbar("Could not save note: ${error.message}")
        }
    }

    LaunchedEffect(darkTheme) {
        preferences.edit()
            .putBoolean("dark_theme", darkTheme)
            .apply()
    }

    LaunchedEffect(notes) {
        val discovered = notes.map { it.category.trim() }.filter { it.isNotBlank() }.toSet()
        val updated = customCategories + discovered
        if (updated != customCategories) {
            customCategories = updated
            preferences.edit().putStringSet("categories", updated.toMutableSet()).apply()
        }
    }

    val colors = if (darkTheme) {
        darkColorScheme(
            primary = Color(0xFFB4C99F),
            onPrimary = Color(0xFF11130F),
            background = Color.Black,
            surface = Color(0xFF151613),
            onSurface = Color(0xFFF2F1EA),
            onSurfaceVariant = Color(0xFFB7B7AE)
        )
    } else {
        lightColorScheme(
            primary = Olive,
            onPrimary = Color.White,
            background = Color(0xFFF6F4EE),
            surface = Color(0xFFFFFEFA),
            onSurface = Ink,
            onSurfaceVariant = Color(0xFF55564F)
        )
    }
    SideEffect {
        val window = (context as? Activity)?.window
        if (window != null) {
            val barColor = colors.background.toArgb()
            window.statusBarColor = barColor
            window.navigationBarColor = barColor
            WindowInsetsControllerCompat(window, window.decorView).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(colorScheme = colors) {
        if (draft == null) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    TopAppBar(
                        title = {
                            Text(
                                if (selectedNoteIds.isEmpty()) "Little Notes"
                                else "${selectedNoteIds.size} selected",
                                fontWeight = FontWeight.Bold
                            )
                        },
                        actions = {
                            if (selectedNoteIds.isNotEmpty()) {
                                TextButton(onClick = { showBulkCategoryDialog = true }) {
                                    Text("Category")
                                }
                                TextButton(onClick = { selectedNoteIds = emptySet() }) {
                                    Text("Cancel")
                                }
                            } else {
                                IconButton(onClick = { darkTheme = !darkTheme }) {
                                    Icon(
                                        if (darkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                                        contentDescription = if (darkTheme) {
                                            "Switch to light theme"
                                        } else {
                                            "Switch to black theme"
                                        }
                                    )
                                }
                                IconButton(onClick = { folderImport.launch(null) }) {
                                    Icon(Icons.Default.FolderOpen, contentDescription = "Import a backup folder")
                                }
                                IconButton(onClick = {
                                    val timestamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
                                    backupExport.launch("little-notes-backup-$timestamp.zip")
                                }) {
                                    Icon(Icons.Default.Download, contentDescription = "Export notes backup")
                                }
                                IconButton(onClick = {
                                    fileImport.launch(
                                        arrayOf(
                                            "text/*",
                                            "application/json",
                                            "application/zip",
                                            "application/x-zip-compressed",
                                            "audio/*",
                                            "image/*"
                                        )
                                    )
                                }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "Import files")
                                }
                            }
                        }
                    )
                },
                floatingActionButton = {
                    if (selectedNoteIds.isEmpty()) {
                        FloatingActionButton(
                            onClick = {
                                val note = NoteDocument()
                                preferences.edit().putString(LastOpenNoteKey, note.id).apply()
                                draft = note
                            },
                            containerColor = Olive,
                            contentColor = Color.White
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "New note")
                        }
                    }
                },
                snackbarHost = { SnackbarHost(snackbar) }
            ) { padding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(horizontal = 16.dp)
                ) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp),
                        placeholder = { Text("Search notes") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { selectedCategory = null },
                            label = { Text("All") }
                        )
                        FilterChip(
                            selected = selectedCategory == "",
                            onClick = { selectedCategory = "" },
                            label = { Text("Uncategorized") }
                        )
                        categories.forEach { category ->
                            FilterChip(
                                selected = selectedCategory == category,
                                onClick = { selectedCategory = category },
                                label = { Text(category.ifBlank { "Uncategorized" }) }
                            )
                        }
                    }
                    val visible = notes.filter {
                        (selectedCategory == null || it.category.trim() == selectedCategory) &&
                            "${it.title} ${it.category} ${it.preview()}".contains(search, ignoreCase = true)
                    }
                    if (visible.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    when {
                                        notes.isEmpty() -> "No notes yet"
                                        search.isNotBlank() -> "No matches"
                                        else -> "No notes in this category"
                                    },
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    if (notes.isEmpty()) "Tap + to write a note or import your old notes."
                                    else "Try a different search.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            state = noteListState,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(top = 8.dp, bottom = 76.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(visible, key = { it.id }) { note ->
                                NoteCard(
                                    note = note,
                                    selected = note.id in selectedNoteIds,
                                    onClick = {
                                        if (selectedNoteIds.isEmpty()) openNote(note)
                                        else toggleNoteSelection(note.id)
                                    },
                                    onSelect = { toggleNoteSelection(note.id) },
                                    onDelete = { noteToDelete = note }
                                )
                            }
                        }
                    }
                }
            }
        } else {
            val current = draft!!
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    TopAppBar(
                        title = { Text(if (current.title.isBlank()) "New note" else "Edit note", fontWeight = FontWeight.SemiBold) },
                        navigationIcon = {
                            IconButton(onClick = { closeEditor(current) }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to notes")
                            }
                        },
                        actions = {
                            IconButton(onClick = { noteToDelete = current }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete note")
                            }
                        }
                    )
                },
                bottomBar = {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 4.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .imePadding()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            IconButton(onClick = { toggleActiveTextStyle(toggleBold = true) }) {
                                Icon(Icons.Default.FormatBold, contentDescription = "Bold selected text")
                            }
                            IconButton(onClick = { toggleActiveTextStyle(toggleBold = false) }) {
                                Icon(Icons.Default.FormatItalic, contentDescription = "Italic selected text")
                            }
                            Box {
                                IconButton(onClick = { mediaMenu = true }) {
                                    Icon(Icons.Default.Add, contentDescription = "Add photo")
                                }
                                DropdownMenu(
                                    expanded = mediaMenu,
                                    onDismissRequest = { mediaMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Take photo") },
                                        leadingIcon = { Icon(Icons.Default.PhotoCamera, contentDescription = null) },
                                        onClick = {
                                            mediaMenu = false
                                            cameraPermission.launch(Manifest.permission.CAMERA)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Choose from gallery") },
                                        leadingIcon = { Icon(Icons.Default.Image, contentDescription = null) },
                                        onClick = {
                                            mediaMenu = false
                                            galleryPicker.launch(
                                                androidx.activity.result.PickVisualMediaRequest(
                                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                                )
                                            )
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Import a photo or audio file") },
                                        leadingIcon = { Icon(Icons.Default.FolderOpen, contentDescription = null) },
                                        onClick = {
                                            mediaMenu = false
                                            mediaImport.launch(arrayOf("image/*", "audio/*"))
                                        }
                                    )
                                }
                            }
                            AudioRecorder(
                                compact = true,
                                onRecorded = { file ->
                                    addMediaFile(file, BlockType.AUDIO, "audio/mp4")
                                    scope.launch { snackbar.showSnackbar("Audio added to note.") }
                                },
                                onError = { message -> scope.launch { snackbar.showSnackbar(message) } }
                            )
                        }
                    }
                },
                snackbarHost = { SnackbarHost(snackbar) }
            ) { padding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        "Category",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = current.category.isBlank(),
                            onClick = { draft = current.copy(category = "") },
                            label = { Text("Uncategorized") }
                        )
                        categories.forEach { category ->
                            FilterChip(
                                selected = current.category == category,
                                onClick = { draft = current.copy(category = category) },
                                label = { Text(category) }
                            )
                        }
                        TextButton(onClick = {
                            categoryName = ""
                            addingCategoryForBulk = false
                            showNewCategoryDialog = true
                        }) { Text("+ New category") }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = current.title,
                        onValueChange = { draft = current.copy(title = it) },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Title") },
                        textStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    current.blocks.forEach { block ->
                        when (block.type) {
                            BlockType.TEXT -> TextBlockEditor(
                                block = block,
                                onValue = { value ->
                                    activeTextBlock = block.id
                                    focusRequestBlock = null
                                    cursorPosition = value.selection.start
                                    activeSelection = value.selection
                                    draft = current.copy(blocks = current.blocks.map {
                                        if (it.id == block.id) {
                                            it.copy(
                                                text = value.text,
                                                styles = stylesFrom(value.annotatedString)
                                            )
                                        } else {
                                            it
                                        }
                                    })
                                },
                                onFocus = { value ->
                                    activeTextBlock = block.id
                                    focusRequestBlock = null
                                    cursorPosition = value.selection.start
                                    activeSelection = value.selection
                                },
                                requestFocus = focusRequestBlock == block.id
                            )
                            BlockType.PHOTO, BlockType.AUDIO -> AttachmentBlock(
                                context = context,
                                block = block,
                                onMoveToCursor = { moveAttachmentToCursor(block.id) },
                                onRemove = {
                                    val remaining = current.blocks.filterNot { it.id == block.id }
                                        .ifEmpty { listOf(NoteBlock()) }
                                    val fileName = block.fileName
                                    if (fileName != null && remaining.none { it.fileName == fileName }) {
                                        File(File(context.filesDir, "media"), fileName).delete()
                                    }
                                    draft = current.copy(blocks = remaining)
                                },
                                onError = { message -> scope.launch { snackbar.showSnackbar(message) } }
                            )
                        }
                    }
                    Spacer(Modifier.height(32.dp))
                }
            }
        }
    }

    if (cameraOpen) {
        CameraCapture(
            onCaptured = { file ->
                cameraOpen = false
                addMediaFile(file, BlockType.PHOTO, "image/jpeg")
            },
            onClose = { cameraOpen = false },
            onError = { message -> scope.launch { snackbar.showSnackbar(message) } }
        )
    }

    if (showBulkCategoryDialog) {
        AlertDialog(
            onDismissRequest = { showBulkCategoryDialog = false },
            title = { Text("Change category for ${selectedNoteIds.size} notes") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = false,
                        onClick = { applyCategoryToSelection("") },
                        label = { Text("Uncategorized") }
                    )
                    categories.forEach { category ->
                        FilterChip(
                            selected = false,
                            onClick = { applyCategoryToSelection(category) },
                            label = { Text(category) }
                        )
                    }
                    TextButton(onClick = {
                        categoryName = ""
                        addingCategoryForBulk = true
                        showBulkCategoryDialog = false
                        showNewCategoryDialog = true
                    }) { Text("+ New category") }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showBulkCategoryDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showNewCategoryDialog) {
        AlertDialog(
            onDismissRequest = { showNewCategoryDialog = false },
            title = { Text("New category") },
            text = {
                OutlinedTextField(
                    value = categoryName,
                    onValueChange = { categoryName = it },
                    label = { Text("Category name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val normalized = categoryName.trim()
                    if (normalized.isBlank()) {
                        scope.launch { snackbar.showSnackbar("Enter a category name.") }
                    } else {
                        persistCategory(normalized)
                        if (addingCategoryForBulk) {
                            applyCategoryToSelection(normalized)
                        } else {
                            draft?.let { draft = it.copy(category = normalized) }
                        }
                        categoryName = ""
                        showNewCategoryDialog = false
                    }
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewCategoryDialog = false }) { Text("Cancel") }
            }
        )
    }

    val deletingNote = noteToDelete
    if (deletingNote != null) {
        AlertDialog(
            onDismissRequest = { noteToDelete = null },
            title = { Text("Delete this note?") },
            text = { Text("This also removes its attached photos and recordings.") },
            confirmButton = {
                TextButton(onClick = {
                    val removed = deletingNote
                    val wasOpen = draft?.id == removed.id
                    noteToDelete = null
                    if (wasOpen) draft = null
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { database.deleteNote(removed.id) }
                            val remaining = notes.filterNot { it.id == removed.id }
                            notes = remaining
                            selectedNoteIds = selectedNoteIds - removed.id
                            if (preferences.getString(LastOpenNoteKey, null) == removed.id) {
                                preferences.edit().remove(LastOpenNoteKey).apply()
                            }
                            val stillUsed = remaining.flatMap { it.blocks }
                                .mapNotNull { it.fileName }
                                .toSet()
                            val mediaDirectory = File(context.filesDir, "media").canonicalFile
                            val mediaFiles = removed.blocks.mapNotNull { it.fileName }
                                .filterNot { it in stillUsed }
                                .distinct()
                            val cleanupFailed = withContext(Dispatchers.IO) {
                                mediaFiles.filter { name ->
                                    val file = File(mediaDirectory, name).canonicalFile
                                    file.parentFile != mediaDirectory ||
                                        (file.exists() && !file.delete())
                                }
                            }
                            if (cleanupFailed.isNotEmpty()) {
                                snackbar.showSnackbar("Note deleted, but some attachments could not be removed.")
                            } else {
                                snackbar.showSnackbar("Note deleted.")
                            }
                        } catch (error: Exception) {
                            if (wasOpen) draft = removed
                            snackbar.showSnackbar("Could not delete note: ${error.message ?: "Database error."}")
                        }
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { noteToDelete = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun NoteCard(
    note: NoteDocument,
    selected: Boolean,
    onClick: () -> Unit,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Checkbox(
                    checked = selected,
                    onCheckedChange = { onSelect() }
                )
                Text(
                    note.title.ifBlank { "Untitled" },
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete note")
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                ) {
                    Text(
                        note.category.ifBlank { "Uncategorized" },
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                }
            }
            Spacer(Modifier.height(5.dp))
            Text(
                note.preview(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Text(
                DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(note.updatedAt)),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TextBlockEditor(
    block: NoteBlock,
    onValue: (TextFieldValue) -> Unit,
    onFocus: (TextFieldValue) -> Unit,
    requestFocus: Boolean
) {
    val focusRequester = remember(block.id) { FocusRequester() }
    var value by remember(block.id) {
        mutableStateOf(TextFieldValue(block.toAnnotatedString(), selection = TextRange(block.text.length)))
    }
    LaunchedEffect(requestFocus) {
        if (requestFocus) focusRequester.requestFocus()
    }
    LaunchedEffect(block.text, block.styles) {
        val annotated = block.toAnnotatedString()
        if (value.annotatedString != annotated) {
            val selection = TextRange(
                value.selection.start.coerceIn(0, block.text.length),
                value.selection.end.coerceIn(0, block.text.length)
            )
            value = value.copy(annotatedString = annotated, selection = selection)
        }
    }
    BasicTextField(
        value = value,
        onValueChange = {
            value = it
            onValue(it)
        },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 45.dp)
            .padding(vertical = 8.dp)
            .focusRequester(focusRequester)
            .onFocusChanged { if (it.isFocused) onFocus(value) },
        textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 17.sp, lineHeight = 25.sp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
        keyboardActions = KeyboardActions(),
        decorationBox = { innerTextField ->
            Box {
                if (block.text.isEmpty()) {
                    Text("Write something…", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 17.sp)
                }
                innerTextField()
            }
        }
    )
}

@Composable
private fun AttachmentBlock(
    context: Context,
    block: NoteBlock,
    onMoveToCursor: () -> Unit,
    onRemove: () -> Unit,
    onError: (String) -> Unit
) {
    val file = block.fileName?.let { File(File(context.filesDir, "media"), it) }
    var aspectRatio by remember(file?.absolutePath) { mutableStateOf(1f) }
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(Modifier.padding(10.dp)) {
            if (block.type == BlockType.PHOTO && file != null) {
                AsyncImage(
                    model = file,
                    contentDescription = "Photo attached to note",
                    contentScale = ContentScale.Fit,
                    onSuccess = { result ->
                        val size = result.painter.intrinsicSize
                        if (size.width > 0f && size.height > 0f) {
                            aspectRatio = size.width / size.height
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(aspectRatio)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clip(RoundedCornerShape(12.dp))
                )
            } else if (block.type == BlockType.AUDIO) {
                AudioPlayer(file = file, onError = onError)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onMoveToCursor) { Text("Move to cursor") }
                IconButton(onClick = onRemove) {
                    Icon(Icons.Default.Delete, contentDescription = "Remove attachment")
                }
            }
        }
    }
}

@Composable
private fun AudioPlayer(file: File?, onError: (String) -> Unit) {
    var playing by remember(file?.absolutePath) { mutableStateOf(false) }
    var paused by remember(file?.absolutePath) { mutableStateOf(false) }
    val player = remember(file?.absolutePath) { MediaPlayer() }
    DisposableEffect(player) {
        onDispose { runCatching { player.release() } }
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        IconButton(onClick = {
            if (file == null || !file.exists()) {
                onError("This audio file is missing.")
            } else if (playing) {
                player.pause()
                playing = false
                paused = true
            } else if (paused) {
                player.start()
                playing = true
                paused = false
            } else {
                runCatching {
                    player.reset()
                    player.setDataSource(file.absolutePath)
                    player.setOnCompletionListener {
                        playing = false
                        paused = false
                        it.reset()
                    }
                    player.prepare()
                    player.start()
                    playing = true
                }.onFailure { onError("Could not play audio: ${it.message}") }
            }
        }) {
            Icon(
                if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (playing) "Pause audio" else "Play audio"
            )
        }
        Text(file?.name ?: "Missing audio", maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AudioRecorder(
    compact: Boolean = false,
    onRecorded: (File) -> Unit,
    onError: (String) -> Unit
) {
    val context = LocalContext.current
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordingFile by remember { mutableStateOf<File?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording(context, onError) { mediaRecorder, file ->
            recorder = mediaRecorder
            recordingFile = file
        } else onError("Microphone permission is needed to record audio.")
    }

    fun stopRecording() {
        val activeRecorder = recorder ?: return
        val file = recordingFile
        try {
            activeRecorder.stop()
            if (file != null && file.length() > 0) onRecorded(file)
        } catch (error: RuntimeException) {
            file?.delete()
            onError("The audio recording could not be saved.")
        } finally {
            activeRecorder.release()
            recorder = null
            recordingFile = null
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            recorder?.let { active ->
                runCatching { active.stop() }
                active.release()
                recordingFile?.delete()
            }
        }
    }

    val onClick = {
        if (recorder != null) stopRecording()
        else permission.launch(Manifest.permission.RECORD_AUDIO)
    }
    if (compact) {
        IconButton(onClick = onClick) {
            Icon(
                if (recorder == null) Icons.Default.Mic else Icons.Default.Stop,
                contentDescription = if (recorder == null) "Record audio" else "Stop and add recording"
            )
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.End
        ) {
            Button(onClick = onClick) {
                Icon(
                    if (recorder == null) Icons.Default.Mic else Icons.Default.Stop,
                    contentDescription = null
                )
                Spacer(Modifier.width(6.dp))
                Text(if (recorder == null) "Record audio" else "Stop & add")
            }
        }
    }
}

private fun startRecording(
    context: Context,
    onError: (String) -> Unit,
    onStarted: (MediaRecorder, File) -> Unit
) {
    val file = NotesFiles.createMediaFile(context, "m4a")
    val recorder = MediaRecorder()
    try {
        recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        recorder.setOutputFile(file.absolutePath)
        recorder.prepare()
        recorder.start()
        onStarted(recorder, file)
    } catch (error: Exception) {
        recorder.release()
        file.delete()
        onError("Could not start recording: ${error.message}")
    }
}

@Composable
private fun CameraCapture(onCaptured: (File) -> Unit, onClose: () -> Unit, onError: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(executor) {
        onDispose {
            cameraProvider?.unbindAll()
            executor.shutdown()
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
            Box(Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { viewContext ->
                        val previewView = PreviewView(viewContext).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                        }
                        val providerFuture = ProcessCameraProvider.getInstance(viewContext)
                        providerFuture.addListener({
                            runCatching {
                                val provider = providerFuture.get()
                                cameraProvider = provider
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }
                                val capture = ImageCapture.Builder()
                                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                    .build()
                                provider.unbindAll()
                                provider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    capture
                                )
                                imageCapture = capture
                            }.onFailure { cameraError = it.message ?: "Camera could not start." }
                        }, ContextCompat.getMainExecutor(viewContext))
                        previewView
                    }
                )
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.align(Alignment.TopStart).padding(18.dp).background(Color.Black.copy(alpha = 0.4f), CircleShape)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close camera", tint = Color.White)
                }
                cameraError?.let {
                    Text(it, color = Color.White, modifier = Modifier.align(Alignment.Center).padding(24.dp))
                    LaunchedEffect(it) { onError(it) }
                }
                IconButton(
                    onClick = {
                        val capture = imageCapture ?: return@IconButton
                        val file = NotesFiles.createMediaFile(context, "jpg")
                        val options = ImageCapture.OutputFileOptions.Builder(file).build()
                        capture.takePicture(options, executor, object : ImageCapture.OnImageSavedCallback {
                            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                                ContextCompat.getMainExecutor(context).execute { onCaptured(file) }
                            }

                            override fun onError(exception: ImageCaptureException) {
                                file.delete()
                                ContextCompat.getMainExecutor(context).execute {
                                    onError("Could not take photo: ${exception.message}")
                                }
                            }
                        })
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 36.dp)
                        .size(76.dp)
                        .background(Color.White, CircleShape)
                ) {
                    Box(
                        Modifier
                            .size(60.dp)
                            .background(Olive, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = "Take photo", tint = Color.White)
                    }
                }
            }
        }
    }
}
