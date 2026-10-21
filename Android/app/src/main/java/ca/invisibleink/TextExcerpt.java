package ca.invisibleink;

/** A small Unicode-safe window around the insertion point, without changing the prose. */
final class TextExcerpt {
    static String around(String text, int caret) {
        if (text.isEmpty()) return "Your writing will appear here as ink becomes text.";
        int at = Math.max(0, Math.min(caret, text.length()));
        if (at > 0 && at < text.length() && Character.isLowSurrogate(text.charAt(at))) at--;
        int before = text.codePointCount(0, at), after = text.codePointCount(at, text.length());
        int start = text.offsetByCodePoints(at, -Math.min(100, before));
        int end = text.offsetByCodePoints(at, Math.min(70, after));
        int previous = text.lastIndexOf('\n', at - 1);
        if (previous >= 0) start = Math.max(start, text.lastIndexOf('\n', previous - 1) + 1);
        int next = text.indexOf('\n', at);
        if (next >= 0) end = Math.min(end, next + 1);
        return (start > 0 ? "…" : "") + breaks(text.substring(start, at))
                + " ▏" + breaks(text.substring(at, end)) + (end < text.length() ? "…" : "");
    }
    private static String breaks(String text) { return text.replace("\r\n", "\n").replace('\r', '\n').replace("\n", " ¶\n"); }
    static int paragraphNumber(String text, int caret) {
        int number = 1;
        for (int i = 0; i < Math.min(Math.max(0, caret), text.length()); i++) if (text.charAt(i) == '\n') number++;
        return number;
    }
}
