# Visor

[Español](README.md) · **English**

File viewer for Android. It opens almost any file for reading and never changes yours. It can also save text you write or paste as a new file.

It appears in “Open with” and “Share” in any app, and it asks for no permissions: it only reads the file it's handed. It has no internet or storage access; the only permissions it declares (granted at install time, without asking) are the ones needed to keep reading a book aloud with the screen off.

The app is in English and Spanish. It follows the phone's language (Spanish if the phone is in Spanish, English otherwise), and the flag button in the top bar switches between them.

<p align="center"><a href="https://com-visor-archivos.en.uptodown.com/android"><img src="https://img.shields.io/badge/Uptodown-Download-2BA6E1?style=for-the-badge" alt="Uptodown"></a> <a href="https://github.com/mosqueteroweb/fdroid"><img src="https://img.shields.io/badge/F--Droid-Mosqueteroweb_repo-1976D2?style=for-the-badge&logo=fdroid&logoColor=white" alt="F-Droid"></a></p>

<p align="center">
  <img src="docs/capturas/en/1.png" width="200" alt="ePub book with a note">
  <img src="docs/capturas/en/5.png" width="200" alt="Book notes">
  <img src="docs/capturas/en/6.png" width="200" alt="Book shelf">
  <img src="docs/capturas/en/2.png" width="200" alt="Markdown">
  <img src="docs/capturas/en/3.png" width="200" alt="Code with syntax highlighting">
  <img src="docs/capturas/en/7.png" width="200" alt="New text">
  <img src="docs/capturas/en/4.png" width="200" alt="Table">
</p>

## What it opens

| Type | Details |
|---|---|
| Text and code | Line numbers, syntax highlighting, search, go to line, optional line wrapping. UTF-8, UTF-16 and Windows-1252 |
| JSON | Indented automatically when it comes on a single line; you can switch back to the original |
| CSV and TSV | As a table with a fixed header, row search and go to row. Detects the separator |
| Markdown | Formatted or as source |
| PGN games | As highlighted text, with buttons to analyze them on chess.com or Lichess (if there are several, you pick one) |
| ePub books | Paged reader (one or two pages per screen) or continuous vertical scrolling, with contents, font size and typeface, light, sepia and dark themes, full screen and remembered reading position. No DRM |
| Light office documents | DOCX, ODT, PPTX and ODP as formatted text (headings, lists, tables and slides) or searchable plain text; XLSX and ODS as tables with one tab per sheet and date conversion. Modern formats without a password only (exact layout isn't kept) |
| Images | JPG, PNG, WebP, GIF, HEIC, AVIF, BMP and SVG, with zoom |
| PDF | Continuous pages, pinch or double-tap zoom, optional dark mode, text search and text-only view |
| Anything else | Hex dump |

The type is decided by the file's content, not its extension. The menu can force the text or hex view.

## New text

“New text” opens a blank page to write or paste something from another app and save it as a file: `.txt`, `.md`, `.html`, `.json`, `.csv`, `.pgn` or any extension you type. You choose the folder in Android's own window, so no permission is needed. You can also share text with Visor from another app and choose “Save as…” or “Edit”.

- Text only: whatever you paste loses its formatting (bold, links, colors).
- What you write stays as a draft until you save or discard it, even if the app is closed.
- Huge texts (over 300,000 characters, or a single line over 20,000) can be saved but not edited.
- It creates new files: it doesn't edit existing ones. If you pick one in Android's window, Android asks before replacing it.

## Shelf

The “Books” tab keeps the ePubs you open and those in the folders you add (subfolders are scanned too). It shows cover and progress (with a large system font, the cards get wider so titles fit), and lets you remove books or folders without deleting the files. “Rescan folders” picks up new books and drops the ones that are gone; if the folder isn't available at that moment (card, USB, cloud), nothing is dropped. Visor remembers where you were in books that leave the shelf, in case they come back.

- **Favorite**: tap the heart on the cover to mark or unmark it; favorites always come first, whatever the sort order.
- **Finished**: it gets a green check on the cover. Reaching the last page marks it automatically, and you can mark or unmark it yourself in the book's options (⋮ or long press).

**Continue reading**: the last book you opened that isn't finished sits above all the others, whatever the sort order. Opening Visor from its icon goes straight to that book, where you left off, if the last thing you used was a book or the “Books” tab; “Back” returns to the shelf.

The rest are sorted by the date they were added, newest first. The top bar menu can also sort by recently read, title or author.

ePubs that arrive from another app without a lasting permission are copied inside Visor so they stay on the shelf; removing them deletes that copy.

## Book reader

By default you read page by page: a tap on the right edge moves forward, on the left goes back, and in the center shows the bars; you can also swipe. Wide screens show two pages, and you can force one or two. “Aa” switches to continuous vertical scrolling and sets the font size, the typeface (including Atkinson Hyperlegible, designed for low vision) and the theme.

Pages also turn with the volume buttons, the keyboard or the buttons in the bottom bar, and dragging the progress bar jumps anywhere in the book.

**Notes**: when you select text, the Android menu offers “Note”. The passage is saved with an optional comment, and it stays highlighted in yellow in the text (dimmer in the dark theme, so contrast isn't lost) with a small pencil at its end; tapping the pencil shows or edits the note. The pencil button in the top bar lists the book's notes by chapter: tapping one takes you to its page, and from there you can edit or delete them (with “Undo”). “Export .md” creates a Markdown document with all the book's notes (chapter, quote, comment and position) to share it or analyze it later with another tool; it's written in the app's language. You can also export from the book's options on the shelf, where each card shows how many notes it has. Notes are kept only on the phone and survive removing the book from the shelf: if you add it again, they're still there.

**Read aloud** (headphones button): uses the system voice, no internet. It highlights the sentence being spoken in blue, turns pages and chapters by itself, and has pause and speed (0.75× to 2×). It keeps reading with the screen off or from another app, with controls in the notification, on the lock screen and on headphone buttons; tapping the notification goes back to the book. While it's speaking, the volume buttons control the volume. It pauses for incoming calls or when the headphones are unplugged. The voice engine only starts when you press the button, so opening a book stays just as fast. If the phone's voice engine doesn't have the book's language, it uses another installed engine that does; if there's none, it says so and takes you to the voice settings (or to install Google's voices) instead of reading it with a voice in another language.

Code inside a book never runs, the app has no internet permission, and a book can't open links by itself: external links ask for confirmation when tapped.

## Other features

Every file can be shared with another app from the top bar. Text is selected with a long press, and “Copy all text” is in the menu, as is “Print” (printer or save as PDF).

Limits:

- The text viewer loads the first 4 MB and the hex viewer the first 8 MB.
- PDF search and text extraction need Android 15 or later. Scanned PDFs have no text to search.
- Password-protected PDFs don't open.
- The clipboard takes up to about 400,000 characters.
- Finger selection can't go beyond what fits on screen; for long stretches there's “Copy lines…”.

## Install

- **Uptodown:** [com-visor-archivos.en.uptodown.com/android](https://com-visor-archivos.en.uptodown.com/android).
- **F-Droid:** add the Mosqueteroweb repository, `https://mosqueteroweb.github.io/fdroid/repo` ([how](https://github.com/mosqueteroweb/fdroid)), and updates arrive on their own.
- **APK:** download it from the [latest release](https://github.com/mosqueteroweb/visor/releases/latest).

## Build

You need JDK 17 and the Android SDK (`local.properties` with `sdk.dir`).

```bash
./gradlew testDebugUnitTest assembleRelease
```

The APK ends up in `app/build/outputs/apk/release/`. Without a release key it's signed with the debug key, which is only good for testing.

The build verifies the checksum of every dependency (`gradle/verification-metadata.xml`). When a version changes, regenerate it with an empty cache (a temporary `GRADLE_USER_HOME` and `--write-verification-metadata sha256`) and add by hand the `-linux` variant of `aapt2`, which is the one GitHub uses.

## Translations

The texts live in `scripts/textos.py`, with Spanish and English side by side. After changing them, regenerate `values/strings.xml` (English, the default) and `values-es/strings.xml`:

```bash
python3 scripts/textos.py
```

## Publish

GitHub builds, signs and publishes the APK when it receives a `vX.Y.Z` tag:

```bash
./scripts/bump-version.sh patch
git commit -am "chore(release): new version"
./scripts/publish-release.sh
```

The signing key is created once with `scripts/setup-signing.sh`, which stores it in `~/.config/visor/` and as repository secrets.

## Structure

- `core/`: type detection, text decoding, highlighting and recents. No UI, with tests.
- `viewers/`: one viewer per type (text, image, PDF, hex).
- `editor/`: new text, draft and “Save as…”.
- `libros/`: shelf, book reader, notes and read aloud.
- `ui/`: theme, credits and app language (`Lang`).
- `ViewerActivity`: receives files and picks the viewer. `MainActivity`: home, recents and shelf.

## License

Visor is free software under the GNU GPLv3 license (see `LICENSE`). The libraries it includes and their licenses can be read in the app itself, under “Credits”.
