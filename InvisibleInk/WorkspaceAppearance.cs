using System.Windows;
using System.Windows.Controls;
using System.Windows.Media;
using System.Windows.Shell;

namespace InvisibleInk;

public partial class MainWindow
{
    private bool updatingPaper, zenMode;
    private WindowState beforeZenState;
    private Rect beforeZenBounds;
    private ResizeMode beforeZenResize;
    private WindowChrome? beforeZenChrome;

    private void ApplyPaper()
    {
        var paper = PaperStyles.Find(settings.PaperTheme);
        var pattern = settings.PaperPattern ?? (settings.Ruled ? "lined" : "plain");
        if (!PaperStyles.Patterns.Any(p => p.Id == pattern)) pattern = "lined";
        settings.PaperTheme = paper.Id; settings.PaperPattern = pattern;
        settings.Ruled = pattern != "plain";
        updatingPaper = true;
        PaperThemePicker.ItemsSource ??= PaperStyles.Themes;
        PaperPatternPicker.ItemsSource ??= PaperStyles.Patterns;
        PaperThemePicker.SelectedValue = paper.Id; PaperPatternPicker.SelectedValue = pattern;
        updatingPaper = false;
        var background = new LinearGradientBrush(PaperStyles.Brush(paper.Top).Color, PaperStyles.Brush(paper.Bottom).Color, 55);
        background.Freeze(); PaperContent.Background = background;
        Ink.DefaultDrawingAttributes.Color = PaperStyles.Brush(paper.Ink).Color;
        foreach (var stroke in Ink.Strokes.Concat(inFlight)) stroke.DrawingAttributes.Color = Ink.DefaultDrawingAttributes.Color;
        Reader.Foreground = PaperStyles.Brush(paper.Ink);
        SplitPane.Background = background;
        LiveText.Foreground = PaperStyles.Brush(paper.Ink);
        SplitHeading.Foreground = PaperStyles.Brush(paper.Muted);
        PaperHeading.Foreground = WordCount.Foreground = PageFooter.Foreground = WelcomeText.Foreground = PaperStyles.Brush(paper.Muted);
        InsertionContext.Foreground = PaperStyles.Brush(paper.Muted);
        ReadingCursor.InvalidateVisual(); MixedCursor.InvalidateVisual();
        Ruling.Pattern = pattern; Ruling.Ruled = settings.Ruled; Ruling.ShowGrain = paper.Grain;
        Ruling.LineColor = PaperStyles.Brush(paper.Lines).Color; Ruling.MarginColor = PaperStyles.Brush(paper.Margin).Color;
        Ruling.InvalidateVisual();
    }
    private void Paper_Click(object sender, RoutedEventArgs e)
    {
        if (busy || penDown || Ink.IsStrokeActive || recoveryRequired) return;
        PaperPopup.IsOpen = !PaperPopup.IsOpen;
    }
    private void Paper_Changed(object sender, SelectionChangedEventArgs e)
    {
        if (settings is null || updatingPaper || PaperThemePicker?.SelectedValue is not string theme || PaperPatternPicker?.SelectedValue is not string pattern) return;
        if (busy || penDown || Ink.IsStrokeActive || recoveryRequired) { ApplyPaper(); return; }
        settings.PaperTheme = theme; settings.PaperPattern = pattern;
        ApplyPaper();
        if (reading) RenderReading();
        UpdateLiveText();
        try { store.SaveSettings(settings); }
        catch (Exception ex) { ShowNotice("Couldn't save the paper preference. " + ex.Message); }
    }
    private void Zen_Click(object sender, RoutedEventArgs e)
    {
        if (penDown || Ink.IsStrokeActive || recoveryRequired) return;
        SetZenMode(!zenMode);
    }
    private void SetZenMode(bool enabled)
    {
        if (enabled == zenMode) return;
        PaperPopup.IsOpen = false;
        if (enabled)
        {
            CancelSectionTitle_Click(this, new RoutedEventArgs());
            beforeZenState = WindowState;
            beforeZenBounds = WindowState == WindowState.Normal ? new Rect(Left, Top, Width, Height) : RestoreBounds;
            beforeZenResize = ResizeMode; beforeZenChrome = WindowChrome.GetWindowChrome(this);
            zenMode = true;
            reading = false; UpdateMode();
            CaptionBar.Visibility = DeskHeader.Visibility = SectionTabs.Visibility = SectionHeading.Visibility = Visibility.Collapsed;
            ShellRoot.RowDefinitions[0].Height = new GridLength(0); ShellRoot.Margin = new Thickness(0);
            Desk.Margin = new Thickness(12, 0, 12, 0); WorkspaceGrid.MaxWidth = PaperHost.MaxWidth = double.PositiveInfinity;
            WindowState = WindowState.Normal;
            SetValue(WindowBounds.FullScreenProperty, true);
            WindowChrome.SetWindowChrome(this, null); ResizeMode = ResizeMode.NoResize;
            WindowState = WindowState.Maximized;
            ZenButton.Content = "Exit zen";
        }
        else
        {
            zenMode = false;
            WindowState = WindowState.Normal;
            SetValue(WindowBounds.FullScreenProperty, false);
            ResizeMode = beforeZenResize; WindowChrome.SetWindowChrome(this, beforeZenChrome);
            Left = beforeZenBounds.Left; Top = beforeZenBounds.Top; Width = beforeZenBounds.Width; Height = beforeZenBounds.Height;
            CaptionBar.Visibility = DeskHeader.Visibility = SectionTabs.Visibility = SectionHeading.Visibility = Visibility.Visible;
            ShellRoot.RowDefinitions[0].Height = new GridLength(34);
            Desk.Margin = new Thickness(28, 0, 28, 0); WorkspaceGrid.MaxWidth = PaperHost.MaxWidth = 1100;
            WindowState = beforeZenState;
            Window_StateChanged(this, EventArgs.Empty);
            ZenButton.Content = "Zen";
        }
    }
}
