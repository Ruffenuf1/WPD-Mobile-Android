package app.wpdmobile;

import android.graphics.Typeface;
import android.text.Editable;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.text.style.UnderlineSpan;

import app.wpdmobile.wpd.WpdDocument;

/** Converts between Android text spans and the per-character style flags used by the codec. */
final class Styles {
    private Styles() {}

    static final int BOLD = WpdDocument.STYLE_BOLD;
    static final int ITALIC = WpdDocument.STYLE_ITALIC;
    static final int UNDERLINE = WpdDocument.STYLE_UNDERLINE;
    private static final int[] ALL = {BOLD, ITALIC, UNDERLINE};
    private static final int FLAGS = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE;

    static SpannableStringBuilder toSpannable(WpdDocument doc) {
        SpannableStringBuilder sb = new SpannableStringBuilder(doc.text);
        for (int flag : ALL) {
            int runStart = -1;
            for (int i = 0; i <= doc.styles.length; i++) {
                boolean on = i < doc.styles.length && (doc.styles[i] & flag) != 0;
                if (on && runStart < 0) runStart = i;
                if (!on && runStart >= 0) {
                    sb.setSpan(newSpan(flag), runStart, i, FLAGS);
                    runStart = -1;
                }
            }
        }
        return sb;
    }

    /** One style byte per character of the text. */
    static byte[] collect(Spanned text) {
        byte[] out = new byte[text.length()];
        for (Object span : text.getSpans(0, text.length(), Object.class)) {
            int flag = flagOf(text, span);
            if (flag == 0) continue;
            int s = Math.max(0, text.getSpanStart(span));
            int e = Math.min(out.length, text.getSpanEnd(span));
            for (int i = s; i < e; i++) out[i] |= (byte) flag;
        }
        return out;
    }

    static boolean allHave(Spanned text, int start, int end, int flag) {
        byte[] s = collect(text);
        for (int i = start; i < end; i++) {
            if (text.charAt(i) == '\n') continue;
            if ((s[i] & flag) == 0) return false;
        }
        return true;
    }

    static int styleBefore(Spanned text, int pos) {
        if (pos <= 0 || pos > text.length()) return 0;
        return collect(text)[pos - 1];
    }

    /** Turns one style on or off for [start, end). */
    static void apply(Editable text, int start, int end, int flag, boolean on) {
        if (start >= end) return;
        for (Object span : text.getSpans(start, end, Object.class)) {
            int f = flagOf(text, span);
            if ((f & flag) == 0) continue;
            int ss = text.getSpanStart(span);
            int se = text.getSpanEnd(span);
            text.removeSpan(span);
            int rest = f & ~flag;                 // e.g. the italic half of a bold-italic span
            if (rest != 0) {
                for (int r : ALL) if ((rest & r) != 0) text.setSpan(newSpan(r), ss, se, FLAGS);
            }
            if (ss < start) text.setSpan(newSpan(flag), ss, start, FLAGS);
            if (se > end) text.setSpan(newSpan(flag), end, se, FLAGS);
        }
        if (on) text.setSpan(newSpan(flag), start, end, FLAGS);
    }

    static void applyAll(Editable text, int start, int end, int style) {
        for (int flag : ALL) apply(text, start, end, flag, (style & flag) != 0);
    }

    private static Object newSpan(int flag) {
        if (flag == BOLD) return new StyleSpan(Typeface.BOLD);
        if (flag == ITALIC) return new StyleSpan(Typeface.ITALIC);
        return new UnderlineSpan();
    }

    /** Which of our styles a span represents; 0 for keyboard composing marks and other spans. */
    private static int flagOf(Spanned text, Object span) {
        if ((text.getSpanFlags(span) & Spannable.SPAN_COMPOSING) != 0) return 0;
        if (span instanceof StyleSpan) {
            int st = ((StyleSpan) span).getStyle();
            int f = 0;
            if ((st & Typeface.BOLD) != 0) f |= BOLD;
            if ((st & Typeface.ITALIC) != 0) f |= ITALIC;
            return f;
        }
        if (span.getClass() == UnderlineSpan.class) return UNDERLINE;
        return 0;
    }
}
