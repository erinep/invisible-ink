using System.IO;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;
using System.Windows.Media;

namespace InvisibleInk;

public partial class MainWindow
{
    private bool updatingTiming, timingDirty;
    private Point dragStart;
    private string? draggedSection;
    private BookInfo? editingBook;
    private const string SectionDragFormat = "InvisibleInk.SectionId";

    private void NormalizeTiming()
    {
        if (settings.TimingVersion < 1)
        {
            settings.SettleSeconds = 3;
            settings.FadeSeconds = 0.3;
            settings.TimingVersion = 1;
        }
        settings.SettleSeconds = double.IsFinite(settings.SettleSeconds) ? Math.Clamp(settings.SettleSeconds, 0, 5) : 3;
        settings.FadeSeconds = double.IsFinite(settings.FadeSeconds) ? Math.Clamp(settings.FadeSeconds, 0, 5) : 0.3;
    }
    private void Timing_Changed(object sender, RoutedPropertyChangedEventArgs<double> e)
    {
        if (settings is null || updatingTiming || IdleSlider is null || FadeSlider is null) return;
        settings.SettleSeconds = IdleSlider.Value;
        settings.FadeSeconds = FadeSlider.Value;
        timingDirty = true;
        // A longer delay should start from the last stroke, not the slider gesture.
    }
    private void SaveTiming()
    {
        if (!timingDirty) return;
        store.SaveSettings(settings); timingDirty = false;
    }
    private void SaveSectionTitle_Click(object sender, RoutedEventArgs e)
    {
        if (notebook is null || busy || recoveryRequired || !SaveCurrent()) return;
        try
        {
            notebook = store.RenameNotebook(notebook, SectionTitleInput.Text);
            currentDir = store.NotebookDirectory(notebook);
            RefreshSections();
            CancelSectionTitle_Click(sender, e);
        }
        catch (Exception ex) { ShowNotice("Couldn't rename this section. " + ex.Message); }
    }
    private void RefreshSections()
    {
        var sections = store.GetNotebooks();
        notebook = sections.FirstOrDefault(s => s.Id == notebook?.Id);
        loading = true; NotebookPicker.ItemsSource = sections; NotebookPicker.SelectedItem = notebook; loading = false;
        if (notebook is not null) { PageTitle.Text = notebook.DisplayTitle; PaperHeading.Text = notebook.DisplayTitle.ToUpperInvariant(); }
    }
    private void CancelSectionTitle_Click(object sender, RoutedEventArgs e)
    {
        SectionNameEditor.Visibility = Visibility.Collapsed; PageTitle.Visibility = Visibility.Visible;
        if (Desk.Visibility == Visibility.Visible) clock.Start();
    }
    private void SectionTitle_KeyDown(object sender, KeyEventArgs e)
    {
        if (e.Key == Key.Enter) { e.Handled = true; SaveSectionTitle_Click(sender, e); }
        else if (e.Key == Key.Escape) { e.Handled = true; CancelSectionTitle_Click(sender, e); }
    }
    private void SaveBookTitle_Click(object sender, RoutedEventArgs e)
    {
        if (editingBook is null) return;
        try
        {
            var renamed = library.RenameBook(editingBook, BookTitleInput.Text);
            CancelBookTitle_Click(sender, e); RefreshBooks(renamed.Id);
        }
        catch (Exception ex) { LibraryStatus.Text = "Couldn't rename this book. " + ex.Message; }
    }
    private void CancelBookTitle_Click(object sender, RoutedEventArgs e)
    { editingBook = null; BookNameEditor.Visibility = Visibility.Collapsed; }
    private void BookTitle_KeyDown(object sender, KeyEventArgs e)
    {
        if (e.Key == Key.Enter) { e.Handled = true; SaveBookTitle_Click(sender, e); }
        else if (e.Key == Key.Escape) { e.Handled = true; CancelBookTitle_Click(sender, e); }
    }
    private void Paragraph_Click(object sender, RoutedEventArgs e) => InsertParagraph();
    private ListBoxItem? SectionAt(DependencyObject? source) => source is null ? null : ItemsControl.ContainerFromElement(NotebookPicker, source) as ListBoxItem;
    private void Section_DragStart(object sender, MouseButtonEventArgs e)
    {
        dragStart = e.GetPosition(NotebookPicker);
        draggedSection = (SectionAt(e.OriginalSource as DependencyObject)?.DataContext as NotebookInfo)?.Id;
    }
    private void Section_DragMove(object sender, MouseEventArgs e)
    {
        if (e.LeftButton != MouseButtonState.Pressed || draggedSection is null || busy || penDown || recoveryRequired) return;
        var distance = e.GetPosition(NotebookPicker) - dragStart;
        if (Math.Abs(distance.X) < SystemParameters.MinimumHorizontalDragDistance && Math.Abs(distance.Y) < SystemParameters.MinimumVerticalDragDistance) return;
        if (!SaveCurrent()) return;
        var id = draggedSection; draggedSection = null;
        CancelSectionTitle_Click(sender, e);
        try { DragDrop.DoDragDrop(NotebookPicker, new DataObject(SectionDragFormat, id), DragDropEffects.Move); }
        finally { ClearDropMarkers(); }
    }
    private bool CanDrop(DragEventArgs e) => !busy && !penDown && !recoveryRequired && e.Data.GetData(SectionDragFormat) is string id && NotebookPicker.Items.Cast<NotebookInfo>().Any(s => s.Id == id);
    private void ClearDropMarkers()
    {
        foreach (var item in NotebookPicker.Items)
            if (NotebookPicker.ItemContainerGenerator.ContainerFromItem(item) is ListBoxItem tab) tab.Tag = null;
    }
    private void Section_DragOver(object sender, DragEventArgs e)
    {
        ClearDropMarkers();
        e.Effects = CanDrop(e) ? DragDropEffects.Move : DragDropEffects.None; e.Handled = true;
        if (e.Effects == DragDropEffects.None) return;
        if (SectionAt(e.OriginalSource as DependencyObject) is ListBoxItem target)
            target.Tag = e.GetPosition(target).X < target.ActualWidth / 2 ? "Before" : "After";
        var x = e.GetPosition(NotebookPicker).X;
        if (FindScroll(NotebookPicker) is ScrollViewer scroll)
        { if (x < 28) scroll.LineLeft(); else if (x > NotebookPicker.ActualWidth - 28) scroll.LineRight(); }
    }
    private static ScrollViewer? FindScroll(DependencyObject element)
    {
        if (element is ScrollViewer scroll) return scroll;
        for (var i = 0; i < VisualTreeHelper.GetChildrenCount(element); i++)
            if (FindScroll(VisualTreeHelper.GetChild(element, i)) is ScrollViewer found) return found;
        return null;
    }
    private void Section_DragLeave(object sender, DragEventArgs e) => ClearDropMarkers();
    private void Section_Drop(object sender, DragEventArgs e)
    {
        if (!CanDrop(e)) return;
        var id = (string)e.Data.GetData(SectionDragFormat);
        var ids = NotebookPicker.Items.Cast<NotebookInfo>().Select(s => s.Id).ToList();
        if (SectionAt(e.OriginalSource as DependencyObject) is ListBoxItem target && target.DataContext is NotebookInfo other)
        {
            if (other.Id == id) { ClearDropMarkers(); return; }
            ids.Remove(id);
            ids.Insert(ids.IndexOf(other.Id) + (e.GetPosition(target).X < target.ActualWidth / 2 ? 0 : 1), id);
        }
        else { ids.Remove(id); ids.Add(id); }
        SaveOrder(ids); ClearDropMarkers(); e.Handled = true;
    }
    private void SaveOrder(IReadOnlyList<string> ids)
    {
        try { store.ReorderSections(ids); RefreshSections(); }
        catch (Exception ex) when (ex is IOException or UnauthorizedAccessException) { ShowNotice("Couldn't save the section order. " + ex.Message); }
    }
    private void Section_KeyDown(object sender, KeyEventArgs e)
    {
        if (Keyboard.Modifiers != ModifierKeys.Alt || e.SystemKey is not (Key.Left or Key.Right) || notebook is null || busy || penDown || recoveryRequired) return;
        var ids = NotebookPicker.Items.Cast<NotebookInfo>().Select(s => s.Id).ToList();
        var index = ids.IndexOf(notebook.Id); var next = index + (e.SystemKey == Key.Left ? -1 : 1);
        if (next >= 0 && next < ids.Count) { (ids[index], ids[next]) = (ids[next], ids[index]); SaveOrder(ids); }
        e.Handled = true;
    }
}
