package ca.invisibleink;

/** A small Unicode-safe window preceding the insertion point, without changing the prose. */
final class TextExcerpt {
    static String around(String text, int caret) {
        if (text.isEmpty()) return "";
        int at = Math.max(0, Math.min(caret, text.length()));
        if (at > 0 && at < text.length() && Character.isLowSurrogate(text.charAt(at))) at--;
        int before = text.codePointCount(0, at);
        int start = text.offsetByCodePoints(at, -Math.min(100, before));
        int previous = text.lastIndexOf('\n', at - 1);
        if (previous >= 0) start = Math.max(start, text.lastIndexOf('\n', previous - 1) + 1);
        return (start > 0 ? "…" : "") + breaks(text.substring(start, at));
    }
    private static String breaks(String text) { return text.replace("\r\n", "\n").replace('\r', '\n').replace("\n", " ¶\n"); }
    static int paragraphNumber(String text, int caret) {
        int number = 1;
        for (int i = 0; i < Math.min(Math.max(0, caret), text.length()); i++) if (text.charAt(i) == '\n') number++;
        return number;
    }
}
