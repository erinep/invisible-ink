using System.Windows;
using System.Threading;

namespace InvisibleInk;

public partial class App : Application
{
    public bool OpenMainWindowOnStartup { get; init; } = true;
    private Mutex? instance;
    protected override void OnStartup(StartupEventArgs e)
    {
        if (e.Args.Contains("--recognition-worker"))
        {
            base.OnStartup(e);
            RecognitionWorker.Start(this);
            return;
        }
        if (OpenMainWindowOnStartup)
        {
            instance = new Mutex(true, "Local\\InvisibleInk.Notebooks.v1", out var first);
            if (!first) { MessageBox.Show("Another Invisible Ink window is already running. Close it, then open this version again. Your writing will be kept.", "Invisible Ink · v25"); Shutdown(); return; }
        }
        DispatcherUnhandledException += (_, args) =>
        {
            MessageBox.Show("Invisible Ink couldn't complete that action. Any pending ink is kept for recovery.\n\n" + args.Exception.Message, "Invisible Ink", MessageBoxButton.OK, MessageBoxImage.Warning);
            args.Handled = true;
        };
        base.OnStartup(e);
        if (OpenMainWindowOnStartup) new MainWindow().Show();
    }
    protected override void OnExit(ExitEventArgs e) { instance?.Dispose(); base.OnExit(e); }
}
