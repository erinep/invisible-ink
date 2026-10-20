package ca.invisibleink;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

/** Additive imports: a backup can never replace the library currently being edited. */
public final class LibraryTransfer {
    private LibraryTransfer() { }
    public static String readUtf8(InputStream input) throws IOException {
        if (input == null) throw new IOException("The selected file could not be opened");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(); byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (bytes.size() + count > 32 * 1024 * 1024) throw new IOException("Please choose a file smaller than 32 MB");
            bytes.write(buffer, 0, count);
        }
        String text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes.toByteArray())).toString();
        return text.startsWith("\uFEFF") ? text.substring(1) : text;
    }
    public static int merge(Notebook destination, Notebook imported) {
        int count = 0;
        for (Notebook.Book original : imported.books) {
            Notebook.Book book = original.copy(); book.id = Notebook.id();
            for (Notebook.Section section : book.sections) {
                String previous = section.id; section.id = Notebook.id();
                if (previous.equals(book.selectedSection)) book.selectedSection = section.id;
            }
            destination.books.add(book); count++;
        }
        return count;
    }
    public static Notebook textBook(String title, String text, long when) {
        Notebook imported = new Notebook(); Notebook.Book book = imported.selected();
        book.title = title; Notebook.Section section = book.selected();
        section.title = title; section.text = text; section.caret = text.length();
        if (!text.isEmpty()) section.entries.add(new Notebook.Entry(0, text.length(), when, when));
        return imported;
    }
}
