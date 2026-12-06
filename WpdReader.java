package app.wpdmobile.wpd;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads WordPerfect 5.x and 6.x-X9 (.wpd) documents into text with
 * bold / italic / underline. Other formatting codes (fonts, margins, tables,
 * headers, footnotes, graphics) are skipped.
 */
public final class WpdReader {
    private WpdReader() {}

    private static final int ATTR_ITALIC = 0x08;
    private static final int ATTR_DOUBLE_UNDERLINE = 0x0B;
    private static final int ATTR_BOLD = 0x0C;
    private static final int ATTR_UNDERLINE = 0x0E;

    /** Total length of WP5 fixed-length codes 0xC0-0xC7 (0 = unknown, scan). */
    private static final int[] WP5_FIXED = {4, 9, 11, 3, 3, 5, 6, 7, 0, 0, 0, 0, 0, 0, 0, 0};
    /** Total length of WP6 fixed-length codes 0xF0-0xFF (0 = unknown, scan). */
    private static final int[] WP6_FIXED = {4, 5, 3, 3, 3, 3, 4, 4, 4, 5, 5, 6, 6, 8, 8, 0};

    public static WpdDocument read(byte[] d) throws WpdException {
        if (d == null || d.length == 0) throw new WpdException("The file is empty.");
        List<String> warnings = new ArrayList<>();
        boolean hasHeader = d.length >= 16 && (d[0] & 0xFF) == 0xFF
                && d[1] == 'W' && d[2] == 'P' && d[3] == 'C';
        if (!hasHeader) {
            // WordPerfect 4.2 and earlier have no header; their codes are close to 5.x.
            warnings.add("No WordPerfect header found. Treated as WordPerfect 4.2; results may be incomplete.");
            Out out = new Out();
            parseWp5(d, 0, out);
            return out.toDocument("WordPerfect 4.2 (or unknown)", false, warnings);
        }
        int offset = u32(d, 4);
        int fileType = d[9] & 0xFF;
        int major = d[10] & 0xFF;
        int minor = d[11] & 0xFF;
        int encryption = u16(d, 12);
        if (encryption != 0) {
            throw new WpdException("This document is password-protected. Remove the password in WordPerfect first.");
        }
        if (fileType != 0x0A) {
            warnings.add("This WordPerfect file is not a regular document (type " + fileType + ").");
        }
        if (offset < 16 || offset > d.length) {
            throw new WpdException("The file is damaged (bad document offset).");
        }
        Out out = new Out();
        if (major >= 2) {
            parseWp6(d, offset, out);
            return out.toDocument("WordPerfect 6.x or later", false, warnings);
        } else {
            parseWp5(d, offset, out);
            String name = "WordPerfect 5." + minor;
            return out.toDocument(name, minor == 1, warnings);
        }
    }

    // ---------------------------------------------------------------- WP 5.x

    private static void parseWp5(byte[] d, int p, Out out) {
        int n = d.length;
        while (p < n) {
            int b = d[p] & 0xFF;
            if (b >= 0x20 && b <= 0x7E) { out.put((char) b); p++; continue; }
            if (b < 0x20) {
                if (b == 0x0A || b == 0x0C) out.put('\n');       // hard return, hard page
                else if (b == 0x0D) out.softSpace();              // soft return
                else if (b == 0x09) out.put('\t');
                p++;
                continue;
            }
            if (b <= 0xBF) {                                       // single-byte functions
                if (b == 0x8C) out.put('\n');                      // hard return / soft page
                else if (b == 0xA0) out.put(' ');                  // hard space
                else if (b == 0xA9) out.put('-');                  // hard hyphen
                p++;
                continue;
            }
            if (b <= 0xCF) {                                       // fixed-length functions
                int len = fixedLength(d, p, b, WP5_FIXED[b - 0xC0]);
                if (b == 0xC0 && len == 4) {
                    out.putExtended(d[p + 2] & 0xFF, d[p + 1] & 0xFF);
                } else if (b == 0xC1 || b == 0xC2) {
                    out.put('\t');                                 // tab / center / indent
                } else if ((b == 0xC3 || b == 0xC4) && len == 3) {
                    out.attribute(d[p + 1] & 0xFF, b == 0xC3);
                }
                p += len;
                continue;
            }
            // 0xD0-0xFF: code, subgroup, 2-byte length, data..., length, subgroup, code
            if (p + 4 <= n) {
                int len = u16(d, p + 2);
                int next = p + 4 + len;
                if (next > p && next <= n) { p = next; continue; }
            }
            p++;
        }
    }

    // ---------------------------------------------------------------- WP 6.x

    private static void parseWp6(byte[] d, int p, Out out) {
        int n = d.length;
        while (p < n) {
            int b = d[p] & 0xFF;
            if (b >= 0x21 && b <= 0x7E) { out.put((char) b); p++; continue; }
            if (b >= 0x01 && b <= 0x20) { out.put(WpCharsets.decodeWp6Low(b)); out.unknownCheck(); p++; continue; }
            if (b == 0x00 || b == 0x7F) { p++; continue; }
            if (b <= 0xCF) {                                       // single-byte functions
                if (b == 0x80 || b == 0x81) out.put(' ');          // soft / hard space
                else if (b == 0xCC) out.put('\n');                 // hard return
                else if (b == 0xCF) out.softSpace();               // soft return
                p++;
                continue;
            }
            if (b <= 0xEF) {                                       // variable-length groups
                int size = (p + 4 <= n) ? u16(d, p + 2) : 0;
                if (size < 4 || p + size > n) { p++; continue; }
                if (b == 0xD0) {
                    int sub = d[p + 1] & 0xFF;
                    if (sub <= 0x03) out.softSpace();
                    else if (sub <= 0x09) out.put('\n');
                    else if (sub == 0x0A) out.put('\t');           // next table cell
                    else if (sub <= 0x10) out.put('\n');           // table row
                } else if (b == 0xE0) {
                    out.put('\t');
                }
                p += size;
                continue;
            }
            int len = fixedLength(d, p, b, WP6_FIXED[b - 0xF0]);   // 0xF0-0xFF
            if (b == 0xF0 && len == 4) {
                out.putExtended(d[p + 2] & 0xFF, d[p + 1] & 0xFF);
            } else if ((b == 0xF2 || b == 0xF3) && len == 3) {
                out.attribute(d[p + 1] & 0xFF, b == 0xF2);
            }
            p += len;
        }
    }

    /** Fixed-length codes start and end with the same byte; use that to verify or find the length. */
    private static int fixedLength(byte[] d, int p, int code, int expected) {
        if (expected > 0 && p + expected <= d.length && (d[p + expected - 1] & 0xFF) == code) {
            return expected;
        }
        for (int i = p + 2; i < d.length && i < p + 40; i++) {
            if ((d[i] & 0xFF) == code) return i - p + 1;
        }
        return 1;
    }

    static int u16(byte[] d, int p) {
        return (d[p] & 0xFF) | ((d[p + 1] & 0xFF) << 8);
    }

    static int u32(byte[] d, int p) {
        return (d[p] & 0xFF) | ((d[p + 1] & 0xFF) << 8) | ((d[p + 2] & 0xFF) << 16) | ((d[p + 3] & 0xFF) << 24);
    }

    /** Collects characters and their styles. */
    private static final class Out {
        final StringBuilder sb = new StringBuilder();
        byte[] styles = new byte[1024];
        int style;
        int unknown;

        void put(char c) {
            if (sb.length() == styles.length) {
                byte[] bigger = new byte[styles.length * 2];
                System.arraycopy(styles, 0, bigger, 0, styles.length);
                styles = bigger;
            }
            styles[sb.length()] = (byte) style;
            sb.append(c);
        }

        void softSpace() {
            int len = sb.length();
            if (len > 0 && sb.charAt(len - 1) != ' ' && sb.charAt(len - 1) != '\n') put(' ');
        }

        void putExtended(int set, int ch) {
            put(WpCharsets.decode(set, ch));
            unknownCheck();
        }

        void unknownCheck() {
            if (sb.length() > 0 && sb.charAt(sb.length() - 1) == WpCharsets.UNKNOWN) unknown++;
        }

        void attribute(int attr, boolean on) {
            int flag;
            if (attr == ATTR_BOLD) flag = WpdDocument.STYLE_BOLD;
            else if (attr == ATTR_ITALIC) flag = WpdDocument.STYLE_ITALIC;
            else if (attr == ATTR_UNDERLINE || attr == ATTR_DOUBLE_UNDERLINE) flag = WpdDocument.STYLE_UNDERLINE;
            else return;
            style = on ? (style | flag) : (style & ~flag);
        }

        WpdDocument toDocument(String format, boolean nativeFormat, List<String> warnings) {
            // Trim trailing blank lines that WordPerfect leaves at the end.
            int len = sb.length();
            while (len > 0 && sb.charAt(len - 1) == '\n') len--;
            byte[] s = new byte[len];
            System.arraycopy(styles, 0, s, 0, len);
            if (unknown > 0) {
                warnings.add(unknown + " special character(s) couldn't be shown and appear as �.");
            }
            return new WpdDocument(sb.substring(0, len), s, format, nativeFormat, warnings);
        }
    }
}
