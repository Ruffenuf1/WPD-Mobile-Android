# WPD Mobile for Android

A small Android app that opens, edits and saves WordPerfect (`.wpd`) documents.

## What it does

- **Opens** WordPerfect 5.x and 6.x through X9 documents, plus best-effort WordPerfect 4.2.
- **Edits** text with **bold**, *italic* and underline buttons. Select text and tap B, I or U, or tap a button and keep typing.
- **Saves** as WordPerfect 5.1. Current WordPerfect versions open that format, and so do LibreOffice, Word (with its converter) and most other tools.
- Shows up as an "Open with" choice for `.wpd` files in Files, Gmail, Drive and other apps.
- Asks before you lose unsaved changes. If a file came from a newer WordPerfect version, it offers to save a copy so the original stays untouched.

## Limits

The app edits **text and basic formatting**. It reads past fonts, margins, tables, headers, footers, footnotes and pictures without showing them. When you save, those are **not** kept. Text, paragraphs, bold, italic, underline, accented letters, curly quotes and dashes **are** kept. Tabs are saved as spaces, and table cells come through as tab-separated text. Password-protected files can't be opened.

## Getting it onto your phone

### Option A: Android Studio (on a computer)
1. Install [Android Studio](https://developer.android.com/studio).
2. Choose **File → Open** and pick this `WpdMobile` folder. Let it finish syncing, which downloads its tools the first time.
3. Plug in your phone with USB debugging turned on (Settings → About phone → tap *Build number* 7 times, then Developer options → USB debugging).
4. Press the green **Run ▶** button.

To get an installable file instead, use **Build → Build App Bundle(s) / APK(s) → Build APK(s)**. Then copy `app/build/outputs/apk/debug/app-debug.apk` to the phone and open it. Android will ask you to allow installs from that source.

### Option B: GitHub (no software to install)
1. Make a new GitHub repository and upload the contents of this folder, including the hidden `.github` folder.
2. Open the **Actions** tab. The "Build APK" job runs on its own and takes a few minutes.
3. Open the finished run and download **WPD-Mobile-apk** under *Artifacts*. Unzip it, then install `app-debug.apk` on the phone.

## Project layout

```
app/src/main/java/app/wpdmobile/
  MainActivity.java     screen, open/save, unsaved-changes prompts
  WpEditText.java       text box that reports cursor moves
  Styles.java           converts on-screen formatting to and from the file model
  wpd/WpdReader.java    WordPerfect 4.2 / 5.x / 6.x+ reader
  wpd/WpdWriter.java    WordPerfect 5.1 writer
  wpd/WpCharsets.java   WordPerfect character sets ↔ Unicode
app/src/test/...        unit tests for the reader and writer
```

Requirements: Android 8.0 or newer. No internet permission and no extra libraries.
