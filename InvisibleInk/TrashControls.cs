using System.Windows;
using System.Windows.Controls;

namespace InvisibleInk;

public partial class MainWindow
{
    private void RefreshTrash()
    {
        var entries = store.GetTrash();
        TrashPicker.ItemsSource = entries;
        TrashStatus.Text = "Text and unfinished handwriting are kept until restored.";
        TrashButton.Content = entries.Count == 0 ? "Trash" : $"Trash ({entries.Count})";
        TrashEmpty.Visibility = entries.Count == 0 ? Visibility.Visible : Visibility.Collapsed;
    }
    private void OpenTrash_Click(object sender, RoutedEventArgs e)
    {
        if (busy || penDown || recoveryRequired || !SaveCurrent()) return;
        CancelSectionTitle_Click(sender, e);
        try { RefreshTrash(); clock.Stop(); TrashOverlay.Visibility = Visibility.Visible; }
        catch (Exception ex) { ShowNotice("Couldn't open the trash. " + ex.Message); }
    }
    private void CloseTrash_Click(object sender, RoutedEventArgs e)
    {
        TrashOverlay.Visibility = Visibility.Collapsed;
        if (Desk.Visibility == Visibility.Visible && !closing) clock.Start();
    }
    private void TrashSection_Click(object sender, RoutedEventArgs e)
    {
        if (busy || penDown || recoveryRequired || notebook is null || !SaveCurrent()) return;
        CancelSectionTitle_Click(sender, e);
        var oldIndex = notebook.Index;
        try
        {
            store.TrashSection(notebook);
            currentDir = null; notebook = null; text = ""; metadata = NotebookMetadata.Empty;
            Ink.Strokes.Clear(); inFlight.Clear(); InkFades.Clear();
            var sections = store.GetNotebooks();
            if (sections.Count == 0) sections.Add(store.CreateNotebook(""));
            var next = sections[Math.Clamp(oldIndex - 1, 0, sections.Count - 1)];
            loading = true; NotebookPicker.ItemsSource = sections; NotebookPicker.SelectedItem = next; loading = false;
            LoadNotebook(next);
            RefreshTrash();
            StatusText.Text = "Section moved to trash";
        }
        catch (Exception ex) { loading = false; ShowNotice("Couldn't finish moving the section to trash. Your files are kept. " + ex.Message); }
    }
    private void RestoreSection_Click(object sender, RoutedEventArgs e)
    {
        if (busy || penDown || recoveryRequired || sender is not FrameworkElement { DataContext: TrashedSection entry } || !SaveCurrent()) return;
        try
        {
            var restored = store.RestoreSection(entry.Section.Id);
            var sections = store.GetNotebooks();
            var selected = sections.Single(s => s.Id == restored.Id);
            loading = true; NotebookPicker.ItemsSource = sections; NotebookPicker.SelectedItem = selected; loading = false;
            LoadNotebook(selected);
            RefreshTrash(); CloseTrash_Click(sender, e);
        }
        catch (Exception ex) { loading = false; TrashStatus.Text = "Couldn't finish restoring this section. Your files are kept. " + ex.Message; }
    }
}
