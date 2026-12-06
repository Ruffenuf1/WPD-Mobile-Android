package app.wpdmobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.Toast;
import android.widget.Toolbar;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import app.wpdmobile.wpd.WpdDocument;
import app.wpdmobile.wpd.WpdException;
import app.wpdmobile.wpd.WpdReader;
import app.wpdmobile.wpd.WpdWriter;

public class MainActivity extends Activity {

    private static final int REQ_OPEN = 1;
    private static final int REQ_SAVE_AS = 2;
    private static final int MAX_FILE_BYTES = 50 * 1024 * 1024;
    private static final String MIME_WPD = "application/vnd.wordperfect";

    private WpEditText editor;
    private Button boldButton, italicButton, underlineButton;

    private Uri currentUri;
    private String displayName = "Untitled.wpd";
    private String formatName = "WordPerfect 5.1";
    private boolean nativeFormat = true;
    private boolean dirty;
    private int typingStyle;

    private boolean suppressWatcher;
    private boolean inTextChange;
    private int changeStart, changeEnd;
    private Runnable afterSave;

    private final ExecutorService io = Executors.newSingleThreadExecutor();

    // ------------------------------------------------------------------ lifecycle

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        Toolbar toolbar = findViewById(R.id.toolbar);
        setActionBar(toolbar);
        setUpInsets();

        editor = findViewById(R.id.editor);
        boldButton = findViewById(R.id.button_bold);
        italicButton = findViewById(R.id.button_italic);
        underlineButton = findViewById(R.id.button_underline);
        boldButton.setOnClickListener(v -> toggle(Styles.BOLD));
        italicButton.setOnClickListener(v -> toggle(Styles.ITALIC));
        underlineButton.setOnClickListener(v -> toggle(Styles.UNDERLINE));

        editor.addTextChangedListener(watcher);
        editor.setSelectionListener((start, end) -> {
            if (inTextChange || suppressWatcher) return;
            int s = Math.min(start, end), e = Math.max(start, end);
            Editable t = editor.getText();
            if (s == e) {
                typingStyle = Styles.styleBefore(t, s);
            } else {
                int style = 0;
                for (int f : new int[]{Styles.BOLD, Styles.ITALIC, Styles.UNDERLINE}) {
                    if (Styles.allHave(t, s, e, f)) style |= f;
                }
                typingStyle = style;
            }
            refreshButtons();
        });

        if (savedInstanceState != null) {
            currentUri = savedInstanceState.getParcelable("uri");
            displayName = savedInstanceState.getString("name", displayName);
            formatName = savedInstanceState.getString("format", formatName);
            nativeFormat = savedInstanceState.getBoolean("native", true);
            typingStyle = savedInstanceState.getInt("typing");
            suppressWatcher = true;   // the editor restores its own text next
        } else {
            handleIntent(getIntent());
        }
        refreshTitle();
        refreshButtons();
    }

    @Override
    protected void onRestoreInstanceState(Bundle state) {
        super.onRestoreInstanceState(state);
        suppressWatcher = false;
        dirty = state.getBoolean("dirty");
        refreshTitle();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putParcelable("uri", currentUri);
        out.putString("name", displayName);
        out.putString("format", formatName);
        out.putBoolean("native", nativeFormat);
        out.putBoolean("dirty", dirty);
        out.putInt("typing", typingStyle);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        confirmDiscard(() -> handleIntent(intent));
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        confirmDiscard(this::finish);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdown();
    }

    private void setUpInsets() {
        if (Build.VERSION.SDK_INT < 30) return;   // older Android resizes for the keyboard itself
        getWindow().setDecorFitsSystemWindows(false);
        View root = findViewById(R.id.root);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            Insets ime = insets.getInsets(WindowInsets.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, ime.bottom));
            return WindowInsets.CONSUMED;
        });
    }

    // ------------------------------------------------------------------ menu

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.main, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_new) {
            confirmDiscard(this::newDocument);
        } else if (id == R.id.action_open) {
            confirmDiscard(this::pickFileToOpen);
        } else if (id == R.id.action_save) {
            save();
        } else if (id == R.id.action_save_as) {
            saveAs();
        } else if (id == R.id.action_info) {
            showInfo();
        } else {
            return super.onOptionsItemSelected(item);
        }
        return true;
    }

    // ------------------------------------------------------------------ editing

    private final TextWatcher watcher = new TextWatcher() {
        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            if (!suppressWatcher) inTextChange = true;
        }

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {
            changeStart = start;
            changeEnd = start + count;
        }

        @Override
        public void afterTextChanged(Editable e) {
            if (suppressWatcher) return;
            // New or pasted text takes the style shown on the B / I / U buttons.
            if (changeEnd > changeStart && changeEnd <= e.length()) {
                Styles.applyAll(e, changeStart, changeEnd, typingStyle);
            }
            inTextChange = false;
            if (!dirty) {
                dirty = true;
                refreshTitle();
            }
        }
    };

    private void toggle(int flag) {
        int s = Math.min(editor.getSelectionStart(), editor.getSelectionEnd());
        int e = Math.max(editor.getSelectionStart(), editor.getSelectionEnd());
        if (s < 0) s = e = 0;
        if (s < e) {
            Editable t = editor.getText();
            boolean turnOn = !Styles.allHave(t, s, e, flag);
            Styles.apply(t, s, e, flag, turnOn);
            typingStyle = turnOn ? (typingStyle | flag) : (typingStyle & ~flag);
            markDirty();
        } else {
            typingStyle ^= flag;
        }
        refreshButtons();
    }

    private void refreshButtons() {
        setActive(boldButton, (typingStyle & Styles.BOLD) != 0);
        setActive(italicButton, (typingStyle & Styles.ITALIC) != 0);
        setActive(underlineButton, (typingStyle & Styles.UNDERLINE) != 0);
    }

    private void setActive(Button b, boolean active) {
        b.setSelected(active);
        b.setActivated(active);
    }

    private void markDirty() {
        dirty = true;
        refreshTitle();
    }

    private void refreshTitle() {
        if (getActionBar() == null) return;
        getActionBar().setTitle((dirty ? "• " : "") + displayName);
        getActionBar().setSubtitle(formatName);
    }

    private void showDocument(WpdDocument doc) {
        suppressWatcher = true;
        editor.setText(Styles.toSpannable(doc));
        editor.setSelection(0);
        suppressWatcher = false;
        inTextChange = false;
        formatName = doc.formatName;
        nativeFormat = doc.nativeFormat;
        typingStyle = Styles.styleBefore(editor.getText(), 0);
        dirty = false;
        refreshTitle();
        refreshButtons();
    }

    private void newDocument() {
        currentUri = null;
        displayName = "Untitled.wpd";
        showDocument(WpdDocument.plain(""));
        typingStyle = 0;
        refreshButtons();
    }

    // ------------------------------------------------------------------ opening

    private void handleIntent(Intent intent) {
        if (intent == null || intent.getData() == null) return;
        String action = intent.getAction();
        if (Intent.ACTION_VIEW.equals(action) || Intent.ACTION_EDIT.equals(action)) {
            load(intent.getData());
        }
    }

    private void pickFileToOpen() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");   // many phones don't label .wpd files, so show everything
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startPicker(i, REQ_OPEN);
    }

    private void load(Uri uri) {
        io.execute(() -> {
            try {
                byte[] data = readAll(uri);
                WpdDocument doc = WpdReader.read(data);
                String name = queryName(uri);
                runOnUiThread(() -> {
                    currentUri = uri;
                    if (name != null) displayName = name;
                    showDocument(doc);
                    if (!doc.warnings.isEmpty()) {
                        new AlertDialog.Builder(this)
                                .setTitle("Opened with notes")
                                .setMessage(String.join("\n\n", doc.warnings))
                                .setPositiveButton(android.R.string.ok, null)
                                .show();
                    }
                });
            } catch (WpdException e) {
                runOnUiThread(() -> showError("Can't open this file", e.getMessage()));
            } catch (IOException | SecurityException e) {
                runOnUiThread(() -> showError("Can't open this file",
                        "The file couldn't be read. " + e.getMessage()));
            }
        });
    }

    private byte[] readAll(Uri uri) throws IOException, WpdException {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("No data.");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > MAX_FILE_BYTES) throw new WpdException("The file is too large (over 50 MB).");
            }
            return out.toByteArray();
        }
    }

    private String queryName(Uri uri) {
        try (Cursor c = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (Exception ignored) {
            // fall through
        }
        String last = uri.getLastPathSegment();
        return last != null && last.contains("/") ? last.substring(last.lastIndexOf('/') + 1) : last;
    }

    // ------------------------------------------------------------------ saving

    private void save() {
        if (currentUri == null) {
            saveAs();
        } else if (!nativeFormat) {
            new AlertDialog.Builder(this)
                    .setTitle("Save in WordPerfect 5.1 format?")
                    .setMessage("This file was made in " + formatName + ". The app saves in WordPerfect 5.1 "
                            + "format, which keeps your text plus bold, italic and underline. Fonts, tables, "
                            + "headers, footnotes and page layout from the original won't be kept.\n\n"
                            + "Saving a copy keeps the original file untouched.")
                    .setPositiveButton("Save a copy", (d, w) -> saveAs())
                    .setNegativeButton("Replace original", (d, w) -> writeTo(currentUri, true))
                    .setNeutralButton(android.R.string.cancel, (d, w) -> afterSave = null)
                    .show();
        } else {
            writeTo(currentUri, true);
        }
    }

    private void saveAs() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(MIME_WPD);
        String name = displayName;
        if (!name.toLowerCase().endsWith(".wpd")) {
            int dot = name.lastIndexOf('.');
            name = (dot > 0 ? name.substring(0, dot) : name) + ".wpd";
        }
        if (!nativeFormat && currentUri != null) name = name.substring(0, name.length() - 4) + " (edited).wpd";
        i.putExtra(Intent.EXTRA_TITLE, name);
        startPicker(i, REQ_SAVE_AS);
    }

    private void writeTo(Uri uri, boolean offerSaveAsOnFailure) {
        editor.clearComposingText();
        Editable t = editor.getText();
        final byte[] data = WpdWriter.write(t.toString(), Styles.collect(t));
        io.execute(() -> {
            try {
                OutputStream out;
                try {
                    out = getContentResolver().openOutputStream(uri, "wt");
                } catch (IllegalArgumentException | UnsupportedOperationException e) {
                    out = getContentResolver().openOutputStream(uri, "w");
                }
                if (out == null) throw new IOException("No output.");
                try (OutputStream o = out) {
                    o.write(data);
                }
                String name = queryName(uri);
                runOnUiThread(() -> {
                    currentUri = uri;
                    if (name != null) displayName = name;
                    nativeFormat = true;
                    formatName = "WordPerfect 5.1";
                    dirty = false;
                    refreshTitle();
                    Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show();
                    Runnable next = afterSave;
                    afterSave = null;
                    if (next != null) next.run();
                });
            } catch (IOException | SecurityException e) {
                runOnUiThread(() -> {
                    if (offerSaveAsOnFailure) {
                        new AlertDialog.Builder(this)
                                .setTitle("Can't save here")
                                .setMessage("This location doesn't allow saving changes. Choose where to save a copy.")
                                .setPositiveButton("Save as…", (d, w) -> saveAs())
                                .setNegativeButton(android.R.string.cancel, (d, w) -> afterSave = null)
                                .show();
                    } else {
                        afterSave = null;
                        showError("Save failed", e.getMessage());
                    }
                });
            }
        });
    }

    // ------------------------------------------------------------------ pickers

    private void startPicker(Intent i, int request) {
        try {
            startActivityForResult(i, request);
        } catch (ActivityNotFoundException e) {
            showError("No file picker", "This device has no app for choosing files.");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            if (requestCode == REQ_SAVE_AS) afterSave = null;
            return;
        }
        Uri uri = data.getData();
        keepPermission(uri);
        if (requestCode == REQ_OPEN) load(uri);
        else if (requestCode == REQ_SAVE_AS) writeTo(uri, false);
    }

    private void keepPermission(Uri uri) {
        try {
            getContentResolver().takePersistableUriPermission(uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (SecurityException e) {
            try {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (SecurityException ignored) {
                // a one-time permission is still fine for this session
            }
        }
    }

    // ------------------------------------------------------------------ dialogs

    private void confirmDiscard(Runnable action) {
        if (!dirty) {
            action.run();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Save changes to " + displayName + "?")
                .setPositiveButton("Save", (d, w) -> {
                    afterSave = action;
                    save();
                })
                .setNegativeButton("Don't save", (d, w) -> {
                    dirty = false;
                    action.run();
                })
                .setNeutralButton(android.R.string.cancel, null)
                .show();
    }

    private void showInfo() {
        String text = editor.getText().toString();
        String trimmed = text.trim();
        int words = trimmed.isEmpty() ? 0 : trimmed.split("\\s+").length;
        String msg = "File: " + displayName
                + "\nOriginal format: " + formatName
                + "\nSaves as: WordPerfect 5.1"
                + "\nWords: " + words
                + "\nCharacters: " + text.length()
                + "\n\nKept when saving: text, paragraphs, bold, italic, underline, accented letters, "
                + "curly quotes and dashes. Tabs are saved as spaces.";
        new AlertDialog.Builder(this)
                .setTitle("Document info")
                .setMessage(msg)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private void showError(String title, String message) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }
}
