package app.wpdmobile.wpd;

import java.util.ArrayList;
import java.util.List;

/** Plain text plus one style byte per character (see STYLE_* flags). */
public final class WpdDocument {
    public static final int STYLE_BOLD = 1;
    public static final int STYLE_ITALIC = 2;
    public static final int STYLE_UNDERLINE = 4;

    public final String text;
    public final byte[] styles;
    /** Human-readable source format, e.g. "WordPerfect 6.x". */
    public final String formatName;
    /** True when the file was already WordPerfect 5.1, the format this app writes. */
    public final boolean nativeFormat;
    public final List<String> warnings;

    public WpdDocument(String text, byte[] styles, String formatName,
                       boolean nativeFormat, List<String> warnings) {
        if (styles.length != text.length()) {
            throw new IllegalArgumentException("styles length must match text length");
        }
        this.text = text;
        this.styles = styles;
        this.formatName = formatName;
        this.nativeFormat = nativeFormat;
        this.warnings = warnings == null ? new ArrayList<String>() : warnings;
    }

    public static WpdDocument plain(String text) {
        return new WpdDocument(text, new byte[text.length()], "WordPerfect 5.1", true, null);
    }
}
