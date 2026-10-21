package ca.invisibleink;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition;
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel;
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier;
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizer;
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions;
import com.google.mlkit.vision.digitalink.recognition.Ink;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Owns async work across Activity recreation. All model mutations occur on main. */
public class InkApplication extends Application {
    public Notebook library;
    public String loadError, saveError, recognitionStatus = "Checking offline recognition…";
    public String transferStatus = "";
    public boolean transferring;
    public boolean ready, downloading, recognizing;
    public Runnable listener;
    private final java.util.Map<String, SectionHistory> histories = new java.util.HashMap<>();
    private final java.util.Set<String> pausedRecognition = new java.util.HashSet<>();
    public SectionHistory history(Notebook.Section section) {
        return histories.computeIfAbsent(section.id, id -> new SectionHistory());
    }
    public boolean recognitionPaused(Notebook.Section section) { return pausedRecognition.contains(section.id); }
    public void resumeRecognition(Notebook.Section section) { pausedRecognition.remove(section.id); }
    public void record(Notebook.Section before, Notebook.Section after, String label, boolean coalesce) {
        history(after).record(before, after, label, android.os.SystemClock.uptimeMillis(), coalesce);
    }
    public String undo(Notebook.Section section, boolean redo) {
        String label = redo ? history(section).redo(section) : history(section).undo(section);
        if (!label.isEmpty()) { pausedRecognition.add(section.id); save(); }
        return label;
    }
    private NotebookStore store;
    private final ExecutorService disk = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private DigitalInkRecognitionModel model;
    private DigitalInkRecognizer recognizer;
    Exception recognitionSetupError;
    private long revision, savedRevision;
    private boolean writingSnapshot;
    private Notebook pendingSnapshot;

    @Override public void onCreate() {
        super.onCreate(); store = new NotebookStore(getFilesDir());
        try { library = store.read(); }
        catch (Exception e) { loadError = "Your library could not be opened. It has been preserved. " + e.getMessage(); return; }
        try {
            DigitalInkRecognitionModelIdentifier language = DigitalInkRecognitionModelIdentifier.fromLanguageTag("en-US");
            if (language == null) throw new IllegalStateException("English model unavailable");
            model = DigitalInkRecognitionModel.builder(language).build();
            recognizer = DigitalInkRecognition.getClient(DigitalInkRecognizerOptions.builder(model).build());
            RemoteModelManager.getInstance().isModelDownloaded(model).addOnSuccessListener(value -> {
                ready = value;
                recognitionStatus = value ? "Offline recognition ready" : "Download English to enable offline recognition";
                changed();
            }).addOnFailureListener(e -> { recognitionStatus = "Model check failed; your ink is kept"; changed(); });
        } catch (Exception e) { recognitionSetupError = e; recognitionStatus = "Recognition unavailable; your ink is kept"; }
    }
    public void changed() { if (listener != null) listener.run(); }
    public boolean unsaved() { return savedRevision < revision; }
    public void save() {
        if (library == null || loadError != null) return;
        // Keep at most the active write and the newest waiting snapshot. Rapid pen-up
        // events must not queue an entire library copy for every intermediate revision.
        pendingSnapshot = library.copy(); ++revision;
        writePending(); changed();
    }
    private void writePending() {
        if (writingSnapshot || pendingSnapshot == null) return;
        final Notebook snapshot = pendingSnapshot; final long version = revision;
        pendingSnapshot = null; writingSnapshot = true;
        disk.execute(() -> {
            String failure = null;
            try { store.write(snapshot); }
            catch (Exception e) { failure = "Save failed. Keep the app open and retry: " + e.getMessage(); }
            final String error = failure;
            main.post(() -> {
                writingSnapshot = false;
                if (error == null) { savedRevision = version; saveError = null; }
                else saveError = error;
                writePending(); changed();
            });
        });
    }
    public void downloadModel() {
        if (model == null || downloading) return;
        downloading = true; recognitionStatus = "Downloading English model…"; changed();
        RemoteModelManager.getInstance().download(model, new DownloadConditions.Builder().build())
                .addOnSuccessListener(unused -> {
                    downloading = false; ready = true; recognitionStatus = "Offline recognition ready"; changed();
                }).addOnFailureListener(e -> {
                    downloading = false; recognitionStatus = "Download failed. Connect to the internet and retry."; changed();
                });
    }
    public void exportLibrary(android.net.Uri uri) {
        if (transferring) return;
        Notebook snapshot = library.copy(); transferring = true;
        transferStatus = "Writing library backup…"; changed();
        disk.execute(() -> {
            try {
                try (java.io.OutputStream stream = getContentResolver().openOutputStream(uri, "wt")) {
                    if (stream == null) throw new java.io.IOException("The backup destination could not be opened");
                    stream.write(NotebookStore.encode(snapshot).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    stream.flush();
                }
                main.post(() -> { transferring = false; transferStatus = "Library backup written"; changed(); });
            } catch (Exception e) {
                main.post(() -> { transferring = false; transferStatus = "Backup failed: " + e.getMessage(); changed(); });
            }
        });
    }
    public void importDocument(android.net.Uri uri, boolean plainText, Runnable completion) {
        if (transferring) return;
        transferring = true; transferStatus = "Reading import…"; changed();
        disk.execute(() -> {
            try {
                String title = "Imported writing";
                try (android.database.Cursor cursor = getContentResolver().query(uri,
                        new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                    if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) title = cursor.getString(0);
                } catch (RuntimeException ignored) { /* A display name is optional for document providers. */ }
                String text;
                try (java.io.InputStream stream = getContentResolver().openInputStream(uri)) {
                    text = LibraryTransfer.readUtf8(stream);
                }
                Notebook imported = plainText ? LibraryTransfer.textBook(title, text, System.currentTimeMillis())
                        : NotebookStore.decode(text);
                main.post(() -> {
                    int books = LibraryTransfer.merge(library, imported);
                    transferring = false; transferStatus = "Imported " + books + " book(s)";
                    save(); if (completion != null) completion.run();
                });
            } catch (Exception e) {
                main.post(() -> { transferring = false; transferStatus = "Import failed: " + e.getMessage(); changed(); });
            }
        });
    }
    /** Snapshot only existing strokes. New groups may be written during recognition. */
    public void recognize(Notebook.Section section, Runnable completion) {
        if (!ready || recognizing || section.pending.isEmpty()) return;
        // Recognize one destination at a time, batching spatial groups at the same cursor.
        Notebook.Group first = section.pending.get(0);
        int target = first.anchor;
        List<Notebook.Group> batch = new ArrayList<>();
        for (Notebook.Group group : section.pending) {
            if (group.anchor != target) break;
            batch.add(group.copy());
        }
        final long generation = history(section).generation();
        Ink.Builder ink = Ink.builder();
        for (Notebook.Group group : batch) for (Notebook.Stroke stroke : group.strokes) {
            Ink.Stroke.Builder s = Ink.Stroke.builder();
            for (Notebook.Point p : stroke.points) s.addPoint(Ink.Point.create(p.x, p.y, p.time));
            ink.addStroke(s.build());
        }
        recognizing = true; recognitionStatus = "Recognizing on this tablet…"; changed();
        recognizer.recognize(ink.build()).addOnSuccessListener(result -> {
            recognizing = false;
            boolean committed = false;
            Notebook.Section before = section.copy();
            if (generation != history(section).generation()) {
                recognitionStatus = "Edit restored; tap Save ink when ready";
            } else if (result.getCandidates().isEmpty() || result.getCandidates().get(0).getText().trim().isEmpty()) {
                recognitionStatus = "No words found. Your ink is kept; try Save ink again.";
            } else {
                // Remove only the captured IDs: neither a later group nor another section is affected.
                if (section.applyRecognition(batch, result.getCandidates().get(0).getText())) {
                    record(before, section, "Recognition", false);
                    save(); recognitionStatus = "Offline recognition ready";
                    committed = true;
                } else recognitionStatus = "Ink changed; preserved for another recognition attempt";
            }
            changed(); if (committed && completion != null) completion.run();
        }).addOnFailureListener(e -> {
            recognizing = false; recognitionStatus = "Recognition failed. Your ink is kept; tap Save ink to retry.";
            changed();
        });
    }
}
