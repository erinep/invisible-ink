using System.IO;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Documents;
using System.Windows.Ink;
using System.Windows.Input;
using System.Windows.Threading;

namespace InvisibleInk;

public partial class MainWindow
{
    private readonly WritingDocument document = new();
    private readonly Dictionary<Stroke, DocumentAnchor> inkTargets = [];
    private readonly DispatcherTimer documentSaveTimer = new() { Interval = TimeSpan.FromMilliseconds(300) };
    private bool editingReady, renderingEditors;
    private string persistedText = "";
    private long selectionEpoch, lastInkEpoch;
    private DocumentAnchor? penAnchor, lastInkAnchor;
    private readonly List<WorkspaceEdit> undoEdits = [], redoEdits = [];
    private DateTime lastKeyboardEdit;
    private sealed record InkState(Stroke Stroke, string Target);
    private sealed record WorkspaceState(DocumentState Document, List<InkState> Ink, InkPeriod Period);
    private sealed record WorkspaceEdit(WorkspaceState Before, WorkspaceState After, string Kind);

    private void InitializeEditing()
    {
        foreach (var editor in new[] { Reader, LiveText })
        {
            editor.TextChanged += Editor_TextChanged;
            editor.SelectionChanged += Editor_SelectionChanged;
            CommandManager.AddPreviewExecutedHandler(editor, (_, e) =>
            {
                // This is a plain-text document. Formatting is an app preference,
                // not an invisible rich-text state that disappears on a view switch.
                if (e.Command is RoutedUICommand command && command.OwnerType == typeof(EditingCommands) &&
                    (command.Name.StartsWith("Toggle") || command.Name.StartsWith("Align") ||
                     command.Name.Contains("FontSize") || command.Name.Contains("Indentation"))) e.Handled = true;
            });
            DataObject.AddPastingHandler(editor, (_, e) =>
            {
                if (!e.SourceDataObject.GetDataPresent(DataFormats.UnicodeText)) { e.CancelCommand(); return; }
                var value = (string)e.SourceDataObject.GetData(DataFormats.UnicodeText);
                e.CancelCommand();
                InsertDocumentText(value, "paste");
            });
        }
        documentSaveTimer.Tick += (_, _) => { documentSaveTimer.Stop(); SaveDocument(); };
    }
    private void LoadDocument(NotebookSnapshot snapshot)
    {
        documentSaveTimer.Stop(); editingReady = false;
        document.Load(snapshot.Text, snapshot.Metadata); persistedText = snapshot.Text;
        inkTargets.Clear(); lastInkAnchor = penAnchor = null; selectionEpoch++;
        undoEdits.Clear(); redoEdits.Clear(); mixedDocument = null;
        var legacyTarget = document.Anchor(position: snapshot.Text.Length);
        for (var i = 0; i < Ink.Strokes.Count; i++)
        {
            var target = snapshot.Period?.Targets?.FirstOrDefault(t => t.StrokeIndex == i);
            inkTargets[Ink.Strokes[i]] = target is { Id.Length: > 0 } ? document.Anchor(target.Id, target.Position) : legacyTarget;
        }
        text = document.Text; metadata = document.Metadata; editingReady = true;
        UpdateInsertionContext();
    }
    private InkPeriod CurrentPeriod(IEnumerable<Stroke>? strokes = null, InkPeriod? timing = null)
    {
        var list = (strokes ?? Pending).ToArray();
        var targets = list.Select((stroke, i) =>
        {
            if (!inkTargets.TryGetValue(stroke, out var anchor)) inkTargets[stroke] = anchor = document.Anchor(position: document.Caret);
            return new PendingInkTarget(i, anchor.Id, anchor.Position);
        }).ToList();
        return new(timing?.Started ?? flightPeriod?.Started ?? burstStarted,
            timing?.Ended ?? new DateTimeOffset(lastInput, TimeSpan.Zero).ToLocalTime(), targets);
    }
    private bool SaveDocument()
    {
        if (!editingReady || currentDir is not string dir || recoveryRequired) return !recoveryRequired;
        try
        {
            store.Commit(dir, persistedText, document.Text, Pending, document.SavedMetadata, CurrentPeriod());
            persistedText = document.Text;
            return true;
        }
        catch (Exception ex) { ReportSaveFailure("Your changes couldn't be saved. Keep the app open. " + ex.Message); return false; }
    }
    private WorkspaceState CaptureWorkspace(Stroke? exclude = null)
    {
        var strokes = Pending.Where(s => s != exclude).ToArray();
        var period = CurrentPeriod(strokes);
        return new(document.Capture(), strokes.Select(s => new InkState(s, inkTargets[s].Id)).ToList(), period);
    }
    private void RecordEdit(WorkspaceState before, string kind)
    {
        var entry = new WorkspaceEdit(before, CaptureWorkspace(), kind);
        if (kind == "typing" && undoEdits.LastOrDefault() is { Kind: "typing" } previous &&
            DateTime.UtcNow - lastKeyboardEdit < TimeSpan.FromMilliseconds(650) &&
            previous.After.Document.Caret == before.Document.Caret && before.Document.SelectionLength == 0)
            undoEdits[^1] = entry with { Before = previous.Before };
        else undoEdits.Add(entry);
        if (undoEdits.Count > 100) undoEdits.RemoveAt(0);
        redoEdits.Clear(); lastKeyboardEdit = kind == "typing" ? DateTime.UtcNow : DateTime.MinValue;
    }
    private void AfterDocumentChange(RichTextBox? active = null)
    {
        text = document.Text; metadata = document.Metadata;
        if (active == LiveText) mixedDocument = (text, metadata, Reader.FontFamily.Source, Reader.FontSize, settings.PaperTheme, settings.ShowParagraphMarks);
        if (reading && active != Reader) RenderReading();
        if (SplitPane.Visibility == Visibility.Visible && active != LiveText) UpdateLiveText();
        UpdateCounts(); UpdateInsertionContext();
        ReadingCursor.Refresh(); ReadingCursor.InvalidateVisual(); MixedCursor.Refresh(); MixedCursor.InvalidateVisual();
        documentSaveTimer.Stop(); documentSaveTimer.Start();
    }
    private void Editor_TextChanged(object sender, TextChangedEventArgs e)
    {
        if (!editingReady || renderingEditors || recoveryRequired || sender is not RichTextBox editor || !editor.IsVisible) return;
        var value = PlainTextEditor.Text(editor);
        if (value == document.Text) return;
        var before = CaptureWorkspace(); var start = 0;
        while (start < value.Length && start < document.Text.Length && value[start] == document.Text[start]) start++;
        var suffix = 0;
        while (suffix < value.Length - start && suffix < document.Text.Length - start && value[^(suffix + 1)] == document.Text[^(suffix + 1)]) suffix++;
        document.Replace(start, document.Text.Length - start - suffix, value.Substring(start, value.Length - start - suffix));
        document.Select(PlainTextEditor.Offset(editor, editor.Selection.Start), PlainTextEditor.Offset(editor, editor.Selection.End) - PlainTextEditor.Offset(editor, editor.Selection.Start), editor.CaretPosition.CompareTo(editor.Selection.Start) == 0);
        selectionEpoch++;
        RecordEdit(before, value.Substring(start, value.Length - start - suffix).Contains('\n') ? "paragraph" : "typing"); AfterDocumentChange(editor);
        var edit = undoEdits[^1];
        // WPF finishes moving the native caret after TextChanged. Record that
        // final selection before the next input event, so Redo restores it too.
        Dispatcher.BeginInvoke(DispatcherPriority.DataBind, () =>
        {
            if (ReferenceEquals(undoEdits.LastOrDefault(), edit) && document.Text == value)
                undoEdits[^1] = edit with { After = CaptureWorkspace() };
        });
    }
    private void Editor_SelectionChanged(object sender, RoutedEventArgs e)
    {
        if (!editingReady || renderingEditors || sender is not RichTextBox editor || !editor.IsKeyboardFocusWithin) return;
        var start = PlainTextEditor.Offset(editor, editor.Selection.Start);
        var length = PlainTextEditor.Offset(editor, editor.Selection.End) - start;
        var backward = length > 0 && editor.CaretPosition.CompareTo(editor.Selection.Start) == 0;
        if (document.Caret == start && document.SelectionLength == length && document.SelectionBackward == backward) return;
        document.Select(start, length, backward); selectionEpoch++;
        UpdateInsertionContext(); ReadingCursor.Refresh(); MixedCursor.Refresh();
    }
    private void SetEditorDocument(RichTextBox editor)
    {
        var wasRendering = renderingEditors; renderingEditors = true;
        try
        {
            editor.Document = CreateReadingDocument();
            PlainTextEditor.Select(editor, document.Caret, document.SelectionLength, document.SelectionBackward);
        }
        finally { renderingEditors = wasRendering; }
    }
    private void SyncSelection(RichTextBox editor)
    {
        if (PlainTextEditor.Offset(editor, editor.Selection.Start) == document.Caret &&
            PlainTextEditor.Offset(editor, editor.Selection.End) == document.Caret + document.SelectionLength &&
            PlainTextEditor.Offset(editor, editor.CaretPosition) == document.ActiveCaret) return;
        var wasRendering = renderingEditors; renderingEditors = true;
        try { PlainTextEditor.Select(editor, document.Caret, document.SelectionLength, document.SelectionBackward); }
        finally { renderingEditors = wasRendering; }
    }
    private DocumentAnchor CaptureInkTarget()
    {
        if (lastInkAnchor is null || lastInkEpoch != selectionEpoch || lastInkAnchor.Position != document.Caret)
        { lastInkAnchor = document.Anchor(); lastInkEpoch = selectionEpoch; }
        return lastInkAnchor;
    }
    private void BeginPenTarget()
    {
        if (!editingReady) return;
        if (document.SelectionLength > 0) { document.Select(document.ActiveCaret); selectionEpoch++; }
        penAnchor = CaptureInkTarget();
    }
    private void CollectTarget(Stroke stroke)
    {
        var before = CaptureWorkspace(stroke);
        inkTargets[stroke] = penAnchor ?? CaptureInkTarget(); penAnchor = null;
        RecordEdit(before, "ink"); UpdateInsertionContext();
        ReadingCursor.InvalidateVisual(); MixedCursor.InvalidateVisual();
    }
    private void InsertParagraph()
    {
        if (!editingReady || penDown || Ink.IsStrokeActive || recoveryRequired) return;
        InsertDocumentText(Environment.NewLine, "paragraph");
        SaveDocument();
    }
    private void InsertDocumentText(string value, string kind)
    {
        if (!editingReady || penDown || Ink.IsStrokeActive || recoveryRequired) return;
        var before = CaptureWorkspace();
        document.Replace(document.Caret, document.SelectionLength, value);
        selectionEpoch++; RecordEdit(before, kind); AfterDocumentChange();
        var editor = reading ? Reader : LiveText;
        if (editor.IsVisible) editor.CaretPosition.Paragraph?.BringIntoView();
    }
    private void UndoDocument(bool redo = false)
    {
        if (penDown || Ink.IsStrokeActive || recoveryRequired) return;
        var source = redo ? redoEdits : undoEdits; var destination = redo ? undoEdits : redoEdits;
        if (source.LastOrDefault() is not { } edit) return;
        var state = redo ? edit.After : edit.Before;
        if (busy && (edit.Kind is not ("typing" or "paragraph" or "paste") ||
            !state.Ink.Select(s => s.Stroke).SequenceEqual(Pending))) return;
        var recognizing = inFlight.ToHashSet();
        var recognizingPeriod = flightPeriod;
        var restored = new StrokeCollection(state.Ink.Select(s => s.Stroke));
        var period = state.Period with { Targets = state.Ink.Select((s, i) => new PendingInkTarget(i, s.Target, state.Document.Anchors.GetValueOrDefault(s.Target, state.Document.Caret))).ToList() };
        try
        {
            if (currentDir is not string dir) return;
            store.Commit(dir, persistedText, state.Document.Text, restored, state.Document.Metadata with { Caret = state.Document.Caret, SelectionLength = state.Document.SelectionLength, SelectionBackward = state.Document.SelectionBackward }, period);
            persistedText = state.Document.Text;
        }
        catch (Exception ex) { ReportSaveFailure(ex.Message); return; }
        document.Restore(state.Document);
        inkTargets.Clear(); inFlight.Clear(); Ink.Strokes.Clear();
        if (!busy) { flightPeriod = null; pendingFadeLayers.Clear(); InkFades.Clear(); }
        else flightPeriod = recognizingPeriod;
        foreach (var stroke in state.Ink)
        {
            inkTargets[stroke.Stroke] = document.Anchor(stroke.Target);
            if (busy && recognizing.Contains(stroke.Stroke)) inFlight.Add(stroke.Stroke); else Ink.Strokes.Add(stroke.Stroke);
        }
        burstStarted = period.Started; lastInput = DateTime.UtcNow;
        recognitionBlocked = restored.Count > 0; lastInkAnchor = penAnchor = null; selectionEpoch++;
        source.RemoveAt(source.Count - 1); destination.Add(edit);
        mixedDocument = null; AfterDocumentChange(); UpdateControls();
    }
    private void Redo_Click(object sender, RoutedEventArgs e) => UndoDocument(true);
    private void GoToEnd_Click(object sender, RoutedEventArgs e)
    {
        if (penDown || Ink.IsStrokeActive) return;
        document.Select(document.Text.Length); selectionEpoch++; UpdateInsertionContext();
        renderingEditors = true;
        try { PlainTextEditor.Select(Reader, document.Caret, 0); PlainTextEditor.Select(LiveText, document.Caret, 0); }
        finally { renderingEditors = false; }
        ReadingCursor.Refresh(); MixedCursor.Refresh();
    }
    private void UpdateInsertionContext()
    {
        if (!editingReady) return;
        var at = document.ActiveCaret;
        var left = document.Text[Math.Max(0, at - 45)..at].Replace('\r', ' ').Replace('\n', ' ');
        var right = document.Text[at..Math.Min(document.Text.Length, at + 35)].Replace('\r', ' ').Replace('\n', ' ');
        InsertionContext.Text = (at > 45 ? "…" : "") + left + "│" + right + (at + 35 < document.Text.Length ? "…" : "");
        InsertionContext.ToolTip = at == document.Text.Length ? "Writing at the end" : "Writing at the shared text cursor";
    }
    internal int InsertionPosition => document.ActiveCaret;
    internal IReadOnlyList<int> PendingPositions
    {
        get { var pending = Pending.ToHashSet(); return inkTargets.Where(p => pending.Contains(p.Key)).Select(p => p.Value.Position).Distinct().ToArray(); }
    }
}
