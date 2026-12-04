# Little Notes

Little Notes is a small, native Android note-taking app focused on fast capture. Notes are saved on the phone and can contain editable text, photos, and audio recordings in one ordered document.

## What it does

- Create, edit, search, and delete notes
- Create reusable categories, choose them while editing, and bulk-assign them to selected notes
- Select multiple notes from the list to change their category together
- Filter the note list by category
- Switch between light and true-black dark themes; the selection is remembered
- Save changes automatically to a local SQLite database
- Resume the last note being edited after reopening the app; Back saves and returns to the note list
- Format selected text as bold or italic from the editor toolbar
- Take a photo inside the app with a live CameraX preview
- Pick photos from the gallery
- Insert photos at the active text cursor position, or move an existing attachment to that cursor
- Display photos without stretching or cropping them
- Remove attached photos and recordings
- Record and play back audio notes
- Import text, Markdown, HTML, JSON, common image, and audio files
- Import supported files from a user-selected folder, including nested export folders
- Receive shared text, images, and audio directly from other Android apps
- No account, server, analytics, or network permission

## Open and run

1. Install Android Studio and its Android SDK (API 35).
2. Open this folder as a project in Android Studio.
3. Allow Gradle to sync and download the declared Android dependencies.
4. Connect an Android phone with developer mode and USB debugging enabled, or start an emulator.
5. Press **Run**.

The project requires JDK 17 and Android Gradle Plugin 8.7.3. The application supports Android 8.0 (API 26) and later. Its application ID is `com.littlenotes.app`.

## Download an APK

GitHub Actions builds a debug APK on pushes to `main`, pull requests, or when started manually:

1. Open the repository's **Actions → Build Android APK** workflow.
2. Select a successful run and download the `little-notes-debug-apk` artifact.
3. Extract `app-debug.apk`, open it on the Android phone, and confirm Android's package-installer prompts.

To make a versioned download available under the repository's **Releases** page, push a version tag such as `v1.1`. The workflow attaches the same debug-signed APK to that release. Android may ask you to allow installs from the app used to open the APK. This debug APK is for personal testing; a public Play Store release needs a separately signed release build. Never commit signing keys to this repository.

```powershell
git tag v1.1
git push origin v1.1
```

## Add photos and audio

In a note, tap **+**:

- **Take photo** opens an in-app camera preview. Captured photos are inserted at the current text cursor position.
- **Choose from gallery** adds a selected image at that position.
- **Import a photo or audio file** opens Android's document picker.

Tap the microphone in the editor toolbar to record audio; tap stop to insert the recording at the current text position. Audio recordings can be played from the note. Use **Move to cursor** to reposition an existing photo or recording, or the delete button to remove it.

Choose a category chip while creating or editing a note, or tap **+ New category** to add one for later. Choose **Uncategorized** to clear it. On the note list, use each note's checkbox to select multiple notes; tap the category action in the top bar to assign a category to all selected notes. Use the category chips above the list to filter. Tap the moon/sun button in the list toolbar to switch themes; the app remembers the choice.

To place a photo or recording between lines, tap the text at the insertion point and choose **Move to cursor** on the attachment. Bold and italic apply to selected text from the toolbar above the keyboard. Use the Back button to save and return to the note list; when the app is reopened, it returns to the last note that was being edited.

To bring a note from Xiaomi Notes, open that note's **Share** action and choose **Little Notes**. Shared text and supported media are copied into a new local note. If the share menu offers multiple formats, prefer text or HTML for readable note content; share photos and audio as media attachments.

The app asks for camera or microphone permission only when the corresponding feature is used. Gallery and file imports use Android's system pickers; the app does not request broad storage access.

## Bring notes from Xiaomi Notes

Use the import button on the notes list:

- **Import files** accepts `.txt`, `.md`, `.html`, `.htm`, `.json`, common image files, and common audio files such as `.mp3` and `.m4a`.
- **Import a Little Notes ZIP backup** restores note text, categories, ordering, photos, and audio. Select the ZIP by itself. Notes with matching IDs are replaced from the backup; other notes on the phone are kept.
- **Import a backup folder** lets you select an accessible folder. The app scans supported file types in nested folders while skipping folders named `cache`, `temp`, `tmp`, or `doodle_preload_cache`.

Text and HTML files become individual notes. JSON imports accept a list of note objects, or an object containing a `notes` or `data` list; note text can be in `body`, `content`, or `text`. Audio and image files are added as media notes.

Xiaomi / Mi Cloud's private backup format is not documented or decoded by this app. A cloud backup folder that contains only cache data or empty export folders is not enough to restore note text or photos. Export accessible notes as text/HTML/JSON and select those files; import voice recordings from their `.mp3` files. If Xiaomi produces another export format, add a sanitized sample file to the project issue or provide its extension and structure so an importer can be implemented for that format.

Photos captured in Little Notes are stored in the app's private files. For old photos, use the gallery picker or import the extracted image files. The app does not read another app's private data or ask for Xiaomi account credentials.

## Export a Little Notes backup

On the notes list, tap the download icon and choose where to save the ZIP file. The archive contains a versioned `notes.json` manifest and a `media/` folder with copies of attached photos and audio. The manifest keeps note titles, categories, dates, block order, formatting, and attachment references. Export copies the media; it does not remove or modify notes on the phone.

Keep the ZIP file intact as a backup. It is not encrypted, so protect it like the notes themselves. To restore it, tap **Import files** and select the ZIP by itself. Notes with matching IDs are replaced from the backup; other notes remain on the phone.

## Data and privacy

Notes and media are stored locally in the app's private storage. The app has no Internet permission and does not upload content. Uninstalling the app or clearing its storage removes local notes and attachments, so keep a separate export before doing so.

## Project layout

```text
.
├── app/
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/littlenotes/app/
│       │   ├── MainActivity.kt
│       │   └── data/
│       │       ├── NoteModels.kt
│       │       ├── NotesDatabase.kt
│       │       └── NotesFiles.kt
│       └── res/
│           ├── drawable/ic_note.xml
│           └── values/styles.xml
├── build.gradle.kts
├── .github/workflows/build-apk.yml
├── gradle.properties
├── settings.gradle.kts
└── README.md
```

## Current limitations

- Version 1.1 remains local-only; it does not sync notes between devices.
- Mi Cloud backups are not directly imported. Use files Xiaomi makes accessible through its own export/share tools.
- Build and device testing require Android Studio, JDK 17, and Android SDK API 35.
