using System.Windows;
using System.Windows.Controls;
using System.Windows.Media;

namespace InvisibleInk;

public static class Dialogs
{
    private static Window Shell(Window owner, string title, double width = 460) => new()
    {
        Owner = owner, Title = title, Width = width, SizeToContent = SizeToContent.Height,
        WindowStartupLocation = WindowStartupLocation.CenterOwner, ResizeMode = ResizeMode.NoResize,
        Background = new SolidColorBrush(Color.FromRgb(40, 37, 31)), Foreground = Brushes.Bisque,
        FontFamily = new FontFamily("Segoe UI"), ShowInTaskbar = false
    };
    public static string? Prompt(Window owner, string title, string label, string value = "", bool multiline = false)
    {
        var window = Shell(owner, title, multiline ? 650 : 460);
        var panel = new StackPanel { Margin = new Thickness(24) };
        panel.Children.Add(new TextBlock { Text = label, TextWrapping = TextWrapping.Wrap, Margin = new Thickness(0, 0, 0, 14) });
        var input = new TextBox { Text = value, AcceptsReturn = multiline, TextWrapping = TextWrapping.Wrap, MinHeight = multiline ? 220 : 38, MaxLength = multiline ? 0 : 120, VerticalScrollBarVisibility = ScrollBarVisibility.Auto };
        panel.Children.Add(input);
        var buttons = new StackPanel { Orientation = Orientation.Horizontal, HorizontalAlignment = HorizontalAlignment.Right, Margin = new Thickness(0, 20, 0, 0) };
        var cancel = new Button { Content = "Cancel", IsCancel = true };
        var ok = new Button { Content = multiline ? "Save text & release ink" : "Save", IsDefault = !multiline };
        ok.Click += (_, _) => { if (!string.IsNullOrWhiteSpace(input.Text)) window.DialogResult = true; };
        buttons.Children.Add(cancel); buttons.Children.Add(ok); panel.Children.Add(buttons); window.Content = panel;
        window.Loaded += (_, _) => { input.Focus(); input.SelectAll(); };
        return window.ShowDialog() == true ? input.Text.Trim() : null;
    }
    public static bool Settings(Window owner, AppSettings settings, IReadOnlyList<string> languages)
    {
        var window = Shell(owner, "Settings", 540);
        var panel = new StackPanel { Margin = new Thickness(28) };
        void Label(string text) => panel.Children.Add(new TextBlock { Text = text, Margin = new Thickness(0, 16, 0, 8), Foreground = Brushes.Tan });
        panel.Children.Add(new TextBlock { Text = "Settings", FontFamily = new FontFamily("Georgia"), FontSize = 25 });
        Label("Pen width");
        var width = new Slider { Minimum = 1, Maximum = 5, Value = settings.PenWidth, TickFrequency = 0.25, IsSnapToTickEnabled = true };
        panel.Children.Add(width);
        Label("Handwriting language (installed in Windows)");
        var language = new ComboBox { ItemsSource = languages, SelectedItem = settings.Recognizer };
        if (language.SelectedIndex < 0 && languages.Count > 0) language.SelectedIndex = 0;
        panel.Children.Add(language);
        var handwriting = new CheckBox { Content = "Use a handwritten font in the reading view", IsChecked = settings.Handwritten, Margin = new Thickness(0, 0, 0, 10), Foreground = Brushes.Bisque };
        var penOnly = new CheckBox { Content = "Pen only (ignore mouse and touch on the paper)", IsChecked = settings.PenOnly, Foreground = Brushes.Bisque };
        panel.Children.Add(handwriting); panel.Children.Add(penOnly);
        panel.Children.Add(new TextBlock { Text = "Wacom: enable Windows Ink in Wacom Tablet Properties.\nNothing is sent to a server. Unprocessed ink is retained for recovery;\nrecognized handwriting is replaced by editable UTF-8 text.", FontSize = 11, Foreground = Brushes.Tan, TextWrapping = TextWrapping.Wrap, Margin = new Thickness(0, 22, 0, 20) });
        var save = new Button { Content = "Save", HorizontalAlignment = HorizontalAlignment.Right, IsDefault = true };
        save.Click += (_, _) =>
        {
            settings.PenWidth = width.Value;
            settings.Handwritten = handwriting.IsChecked == true;
            settings.PenOnly = penOnly.IsChecked == true; settings.Recognizer = language.SelectedItem as string;
            window.DialogResult = true;
        };
        panel.Children.Add(save); window.Content = panel;
        return window.ShowDialog() == true;
    }
}
