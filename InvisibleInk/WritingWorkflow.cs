using System.Windows;
using System.Windows.Media;

namespace InvisibleInk;

public partial class MainWindow
{
    private bool updatingWorkflow;
    private (string Text, NotebookMetadata Metadata, string Font, double Size, string Paper, bool Marks)? mixedDocument;

    private void ApplyWorkflowSettings()
    {
        updatingWorkflow = true;
        ManualSaveToggle.IsChecked = settings.ManualSave;
        updatingWorkflow = false;
        UpdateSplitLayout();
        UpdateLiveText();
    }

    private void SaveWorkflowSettings()
    {
        try { store.SaveSettings(settings); }
        catch (Exception ex) { ShowNotice("Couldn't save the view preference. " + ex.Message); }
    }

    private void ManualSave_Changed(object sender, RoutedEventArgs e)
    {
        if (settings is null || updatingWorkflow) return;
        if (busy || penDown || Ink.IsStrokeActive || recoveryRequired) { ApplyWorkflowSettings(); return; }
        settings.ManualSave = ManualSaveToggle.IsChecked == true;
        // Bring back any ink that faded while waiting for whole-word recognition.
        if (settings.ManualSave)
        {
            var started = flightPeriod?.Started;
            RestoreUnrecognizedInk();
            if (started is DateTimeOffset originalStart) burstStarted = originalStart;
        }
        else lastInput = DateTime.UtcNow;
        SaveWorkflowSettings();
    }

    private void Split_Click(object sender, RoutedEventArgs e)
    {
        if (penDown || Ink.IsStrokeActive || recoveryRequired) return;
        var offset = reading ? Reader.VerticalOffset : LiveText.VerticalOffset;
        if (!SaveDocument()) return;
        settings.SplitView = true;
        // Mix is a writing view; Read remains the full-page view.
        reading = false;
        UpdateMode(); UpdateLiveText(); SaveWorkflowSettings();
        LiveText.UpdateLayout(); LiveText.ScrollToVerticalOffset(offset);
    }

    private void Marks_Click(object sender, RoutedEventArgs e)
    {
        if (busy || penDown || Ink.IsStrokeActive || recoveryRequired) return;
        settings.ShowParagraphMarks = !settings.ShowParagraphMarks;
        if (reading) RenderReading();
        UpdateLiveText(); UpdateSplitLayout(); SaveWorkflowSettings();
        ReadingCursor.InvalidateVisual(); MixedCursor.InvalidateVisual();
    }

    private void UpdateSplitLayout()
    {
        var split = settings.SplitView && !reading;
        var changed = (SplitPane.Visibility == Visibility.Visible) != split;
        SplitPane.Visibility = SplitDivider.Visibility = split ? Visibility.Visible : Visibility.Collapsed;
        if (changed)
        {
            WorkspaceGrid.RowDefinitions[0].Height = new GridLength(1, GridUnitType.Star);
            WorkspaceGrid.RowDefinitions[0].MinHeight = split ? 180 : 0;
            WorkspaceGrid.RowDefinitions[1].Height = new GridLength(split ? 8 : 0);
            WorkspaceGrid.RowDefinitions[2].MinHeight = split ? 130 : 0;
            WorkspaceGrid.RowDefinitions[2].MaxHeight = split ? 300 : double.PositiveInfinity;
            WorkspaceGrid.RowDefinitions[2].Height = new GridLength(split ? 180 : 0);
        }
        System.Windows.Controls.Grid.SetRow(PaperHost, split ? 2 : 0);
        PaperHeading.Visibility = PaperFooter.Visibility = split ? Visibility.Collapsed : Visibility.Visible;
        ContextStrip.Visibility = !reading && !split ? Visibility.Visible : Visibility.Collapsed;
        PaperHeading.Margin = split ? new Thickness(20, 10, 20, 0) : new Thickness(32, 22, 28, 0);
        PaperFooter.Margin = split ? new Thickness(20, 4, 20, 8) : new Thickness(30, 12, 28, 20);
        WritingSurface.Margin = new Thickness(0, split ? 4 : 10, 0, 0);
        SplitButton.Background = new SolidColorBrush((Color)ColorConverter.ConvertFromString(split ? "#574834" : "#332F29"));
        MarksButton.Background = new SolidColorBrush((Color)ColorConverter.ConvertFromString(settings.ShowParagraphMarks ? "#574834" : "#332F29"));
    }

    private void UpdateLiveText()
    {
        if (SplitPane.Visibility != Visibility.Visible) return;
        LiveText.FontFamily = Reader.FontFamily;
        LiveText.FontSize = Reader.FontSize;
        var current = (text, metadata, Reader.FontFamily.Source, Reader.FontSize, settings.PaperTheme, settings.ShowParagraphMarks);
        if (mixedDocument != current)
        {
            var follow = LiveText.VerticalOffset + LiveText.ViewportHeight >= LiveText.ExtentHeight - 2;
            var offset = LiveText.VerticalOffset;
            SetEditorDocument(LiveText);
            mixedDocument = current;
            if (follow) LiveText.ScrollToEnd(); else LiveText.ScrollToVerticalOffset(offset);
        }
        SyncSelection(LiveText);
    }

}
