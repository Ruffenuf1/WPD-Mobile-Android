package app.wpdmobile.wpd;

import java.io.ByteArrayOutputStream;

/**
 * Writes text with bold / italic / underline as a WordPerfect 5.1 document,
 * which current WordPerfect versions, LibreOffice and most converters open.
 */
public final class WpdWriter {
    private WpdWriter() {}

    private static final int[][] ATTRS = {
        {WpdDocument.STYLE_BOLD, 0x0C},
        {WpdDocument.STYLE_ITALIC, 0x08},
        {WpdDocument.STYLE_UNDERLINE, 0x0E},
    };

    public static byte[] write(String text, byte[] styles) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(text.length() + 64);
        // 16-byte header: magic, document offset, product (WordPerfect), file type
        // (document), version 5.1, no encryption, reserved.
        out.write(0xFF); out.write('W'); out.write('P'); out.write('C');
        out.write(16); out.write(0); out.write(0); out.write(0);
        out.write(0x01); out.write(0x0A); out.write(0x00); out.write(0x01);
        out.write(0); out.write(0); out.write(0); out.write(0);

        int current = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            int want = (styles != null && i < styles.length) ? styles[i] : 0;
            if (c == '\n') want = current;   // don't toggle attributes on a line break
            current = switchStyle(out, current, want);
            writeChar(out, c);
        }
        switchStyle(out, current, 0);
        out.write(0x0A);
        return out.toByteArray();
    }

    private static int switchStyle(ByteArrayOutputStream out, int from, int to) {
        for (int[] a : ATTRS) {
            if ((from & a[0]) != 0 && (to & a[0]) == 0) { out.write(0xC4); out.write(a[1]); out.write(0xC4); }
        }
        for (int[] a : ATTRS) {
            if ((from & a[0]) == 0 && (to & a[0]) != 0) { out.write(0xC3); out.write(a[1]); out.write(0xC3); }
        }
        return to;
    }

    private static void writeChar(ByteArrayOutputStream out, char c) {
        if (c >= 0x20 && c <= 0x7E) { out.write(c); return; }
        switch (c) {
            case '\n': out.write(0x0A); return;
            case '\r': return;
            case '\t': for (int i = 0; i < 4; i++) out.write(' '); return;
            case ' ': out.write(0xA0); return;
            default:
                int[] code = WpCharsets.encode(c);
                if (code != null) {
                    out.write(0xC0); out.write(code[1]); out.write(code[0]); out.write(0xC0);
                } else {
                    out.write('?');
                }
        }
    }

    public static byte[] write(WpdDocument doc) {
        return write(doc.text, doc.styles);
    }
}
