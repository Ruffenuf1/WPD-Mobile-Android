package app.wpdmobile.wpd;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class WpdCodecTest {

    @Test
    public void roundTripKeepsTextAndStyles() throws Exception {
        String text = "Title\nCafé — “quoted” ñ ß\nBold italic";
        byte[] styles = new byte[text.length()];
        for (int i = 0; i < 5; i++) styles[i] = WpdDocument.STYLE_BOLD;
        int b = text.indexOf("Bold");
        for (int i = b; i < b + 4; i++) styles[i] = WpdDocument.STYLE_BOLD;
        for (int i = b + 5; i < text.length(); i++) styles[i] = WpdDocument.STYLE_ITALIC | WpdDocument.STYLE_UNDERLINE;

        WpdDocument doc = WpdReader.read(WpdWriter.write(text, styles));

        assertEquals(text, doc.text);
        assertTrue(doc.nativeFormat);
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) != '\n') assertEquals("style at " + i, styles[i], doc.styles[i]);
        }
    }

    @Test
    public void readsWordPerfect6Codes() throws Exception {
        byte[] file = {
            (byte) 0xFF, 'W', 'P', 'C', 16, 0, 0, 0, 1, 0x0A, 2, 1, 0, 0, 0, 0,
            'H', 'i', (byte) 0x80, (byte) 0xF2, 0x0C, (byte) 0xF2, 'y', 'o', (byte) 0xF3, 0x0C, (byte) 0xF3,
            (byte) 0xCC, 'C', 'a', 'f', (byte) 0xF0, 41, 1, (byte) 0xF0, (byte) 0xCC
        };
        WpdDocument doc = WpdReader.read(file);
        assertEquals("Hi yo\nCafé", doc.text);
        assertEquals(WpdDocument.STYLE_BOLD, doc.styles[3]);
        assertEquals(0, doc.styles[0]);
    }

    @Test(expected = WpdException.class)
    public void rejectsEncryptedFiles() throws Exception {
        byte[] file = {(byte) 0xFF, 'W', 'P', 'C', 16, 0, 0, 0, 1, 0x0A, 0, 1, 0x12, 0x34, 0, 0, 'x'};
        WpdReader.read(file);
    }
}
