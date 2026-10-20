using System.Diagnostics;
using System.IO;
using System.Runtime.InteropServices;
using System.Text;
using System.Text.Json;
using System.Windows;
using System.Windows.Ink;

namespace InvisibleInk;

public static class RecognitionWorker
{
    public static int Run()
    {
        var app = new Application { ShutdownMode = ShutdownMode.OnExplicitShutdown };
        app.Startup += (_, _) => Start(app);
        return app.Run();
    }
    public static async void Start(Application app)
    {
        app.ShutdownMode = ShutdownMode.OnExplicitShutdown;
        SetErrorMode(0x0002);
        using var input = new StreamReader(Console.OpenStandardInput(), new UTF8Encoding(false));
        using var output = new StreamWriter(Console.OpenStandardOutput(), new UTF8Encoding(false)) { AutoFlush = true };
        using var parentWatch = WatchParent();
        try
        {
            var recognizer = new NativeHandwritingRecognizer();
            while (await input.ReadLineAsync() is string line)
            {
                RecognitionResponse response;
                try
                {
                    var request = JsonSerializer.Deserialize<RecognitionRequest>(line) ?? throw new InvalidDataException("Empty recognition request.");
                    if (request.Operation == "languages") response = new(Languages: recognizer.Languages.ToList(), Error: recognizer.UnavailableReason);
                    else if (request.Operation == "recognize")
                    {
                        using var inkStream = new MemoryStream(Convert.FromBase64String(request.Ink ?? ""));
                        var strokes = new StrokeCollection(inkStream);
                        recognizer.SelectLanguage(request.Language);
                        response = new(Text: await recognizer.RecognizeAsync(strokes));
                    }
                    else throw new InvalidDataException("Unknown recognition request.");
                }
                catch (Exception ex) { response = new(Error: ex.Message); }
                await output.WriteLineAsync(JsonSerializer.Serialize(response));
            }
        }
        catch (IOException) { }
        finally { app.Shutdown(); }
    }
    private static Timer? WatchParent()
    {
        var args = Environment.GetCommandLineArgs();
        var flag = Array.IndexOf(args, "--recognition-worker");
        if (flag < 0 || args.Length <= flag + 2 || !int.TryParse(args[flag + 1], out var pid) || !long.TryParse(args[flag + 2], out var started)) return null;
        return new Timer(_ =>
        {
            try
            {
                using var parent = Process.GetProcessById(pid);
                if (!parent.HasExited && parent.StartTime.ToUniversalTime().Ticks == started) return;
            }
            catch (Exception ex) when (ex is ArgumentException or InvalidOperationException or System.ComponentModel.Win32Exception) { }
            Environment.Exit(0);
        }, null, 1000, 1000);
    }
    [DllImport("kernel32.dll")] private static extern uint SetErrorMode(uint mode);
}
