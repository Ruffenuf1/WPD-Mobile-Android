package app.wpdmobile.wpd;

import java.util.HashMap;
import java.util.Map;

/**
 * Maps WordPerfect character-set codes (set, character) to Unicode and back.
 * Covers ASCII (set 0), the accented Latin letters of Multinational 1 (set 1)
 * and common Typographic Symbols (set 4). Anything else decodes to U+FFFD.
 */
public final class WpCharsets {
    private WpCharsets() {}

    public static final char UNKNOWN = '�';

    /** Set 1 (Multinational 1), starting at index 23. 0 = no mapping. */
    private static final char[] MULTINATIONAL_FROM_23 = {
        'ß', 0, 0,                                   // 23 ß, 24, 25
        'Á','á','Â','â','Ä','ä','À','à','Å','å','Æ','æ',  // 26-37
        'Ç','ç','É','é','Ê','ê','Ë','ë','È','è',          // 38-47
        'Í','í','Î','î','Ï','ï','Ì','ì','Ñ','ñ',          // 48-57
        'Ó','ó','Ô','ô','Ö','ö','Ò','ò',                  // 58-65
        'Ú','ú','Û','û','Ü','ü','Ù','ù',                  // 66-73
        'Ÿ','ÿ','Ã','ã','Đ','đ','Ø','ø','Õ','õ',// 74-83
        'Ý','ý','Ð','ð','Þ','þ'                           // 84-89
    };

    /** Set 4 (Typographic Symbols), starting at index 0. */
    private static final char[] TYPOGRAPHIC = {
        '●','○','■','•','*','¶','§','¡',
        '¿','«','»','£','¥','₧','ƒ','ª',
        'º','½','¼','¢','²','ⁿ','®','©',
        '¤','¾','³','‛','’','‘','‟','”',
        '“','–','—'
    };

    /** WordPerfect 6 single-byte international characters 0x01-0x20. */
    private static final char[] WP6_LOW = {
        'ç','ü','é','â','ä','à','å','ç','ê','ë','è','ï','î','ì','Ä','Å',
        'É','æ','Æ','ô','ö','ò','û','ù','ÿ','Ö','Ü','ø','£','Ø','₧','ƒ'
    };

    private static final Map<Character, int[]> REVERSE = new HashMap<>();
    static {
        for (int i = 0; i < TYPOGRAPHIC.length; i++) {
            if (TYPOGRAPHIC[i] != '*') REVERSE.put(TYPOGRAPHIC[i], new int[]{4, i});
        }
        for (int i = 0; i < MULTINATIONAL_FROM_23.length; i++) {
            char c = MULTINATIONAL_FROM_23[i];
            if (c != 0) REVERSE.put(c, new int[]{1, i + 23});
        }
    }

    public static char decode(int set, int ch) {
        if (set == 0) return (ch >= 0x20 && ch < 0x7F) ? (char) ch : UNKNOWN;
        if (set == 1) {
            int i = ch - 23;
            if (i >= 0 && i < MULTINATIONAL_FROM_23.length && MULTINATIONAL_FROM_23[i] != 0) {
                return MULTINATIONAL_FROM_23[i];
            }
            return UNKNOWN;
        }
        if (set == 4) return (ch >= 0 && ch < TYPOGRAPHIC.length) ? TYPOGRAPHIC[ch] : UNKNOWN;
        return UNKNOWN;
    }

    public static char decodeWp6Low(int b) {
        return (b >= 1 && b <= 0x20) ? WP6_LOW[b - 1] : UNKNOWN;
    }

    /** Returns {set, character} or null if the character can't be stored. */
    public static int[] encode(char c) {
        return REVERSE.get(c);
    }
}
