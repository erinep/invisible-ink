using System.Diagnostics;
using System.IO;
using System.Text;
using System.Text.Json;
using System.Windows.Ink;

namespace InvisibleInk;

// Native Windows recognition runs in a disposable process. No WinRT ink object
// or callback crosses into the writing window, including language discovery.
public sealed class HandwritingService : IDisposable
{
    private readonly SemaphoreSlim requests = new(1, 1);
    private Process? worker;
    private string? language;
    private bool disposed;
    public string? UnavailableReason { get; private set; }
    public IReadOnlyList<string> Languages { get; private set; } = [];
    internal int? WorkerProcessId => worker?.Id;
    internal int WorkerRestarts { get; private set; }
    public HandwritingService()
    {
        try
        {
            var reply = ExchangeWithRetryAsync(new RecognitionRequest("languages")).GetAwaiter().GetResult();
            Languages = reply.Languages ?? [];
            UnavailableReason = reply.Error;
        }
        catch (Exception ex) { UnavailableReason = "Handwriting recognition could not start. " + ex.Message; }
    }
    public void SelectLanguage(string? name) => language = name;
    public async Task<string> RecognizeAsync(StrokeCollection strokes)
    {
        if (UnavailableReason is not null) throw new InvalidOperationException(UnavailableReason);
        ObjectDisposedException.ThrowIf(disposed, this);
        var request = new RecognitionRequest("recognize", Convert.ToBase64String(NotebookStore.EncodeInk(strokes)), language);
        var response = await ExchangeWithRetryAsync(request);
        if (response.Error is not null) throw new InvalidOperationException(response.Error);
        if (string.IsNullOrWhiteSpace(response.Text)) throw new InvalidOperationException("No text was recognized. Your ink has been kept.");
        return response.Text;
    }
    private async Task<RecognitionResponse> ExchangeWithRetryAsync(RecognitionRequest request)
    {
        await requests.WaitAsync().ConfigureAwait(false);
        try
        {
            for (var attempt = 0; ; attempt++)
            {
                ObjectDisposedException.ThrowIf(disposed, this);
                try { return await ExchangeAsync(request).ConfigureAwait(false); }
                catch (Exception ex) when (ex is IOException or OperationCanceledException or JsonException or InvalidOperationException)
                {
                    StopWorker(); WorkerRestarts++;
                    if (attempt >= 1) throw new IOException("The handwriting worker stopped responding. Your ink is kept; retry Save ink or use Transcribe.", ex);
                }
            }
        }
        finally { requests.Release(); }
    }
    private async Task<RecognitionResponse> ExchangeAsync(RecognitionRequest request)
    {
        if (worker is null)
        {
            var start = new ProcessStartInfo(Environment.ProcessPath ?? throw new IOException("Cannot find the app executable."))
            {
                UseShellExecute = false, CreateNoWindow = true, WindowStyle = ProcessWindowStyle.Hidden,
                RedirectStandardInput = true, RedirectStandardOutput = true,
                StandardInputEncoding = new UTF8Encoding(false), StandardOutputEncoding = Encoding.UTF8
            };
            start.ArgumentList.Add("--recognition-worker");
            start.ArgumentList.Add(Environment.ProcessId.ToString());
            using var current = Process.GetCurrentProcess();
            start.ArgumentList.Add(current.StartTime.ToUniversalTime().Ticks.ToString());
            worker = Process.Start(start) ?? throw new IOException("Cannot start the handwriting worker.");
        }
        using var deadline = new CancellationTokenSource(TimeSpan.FromSeconds(20));
        await worker.StandardInput.WriteLineAsync(JsonSerializer.Serialize(request).AsMemory(), deadline.Token).ConfigureAwait(false);
        await worker.StandardInput.FlushAsync(deadline.Token).ConfigureAwait(false);
        var line = await worker.StandardOutput.ReadLineAsync(deadline.Token).ConfigureAwait(false);
        if (line is null) throw new IOException("The handwriting worker exited.");
        return JsonSerializer.Deserialize<RecognitionResponse>(line) ?? throw new IOException("The handwriting worker returned an empty reply.");
    }
    private void StopWorker()
    {
        var process = worker; worker = null;
        if (process is null) return;
        try { if (!process.HasExited) process.Kill(entireProcessTree: true); }
        catch (Exception ex) when (ex is InvalidOperationException or System.ComponentModel.Win32Exception) { }
        finally { process.Dispose(); }
    }
    public void Dispose() { disposed = true; StopWorker(); }
}

internal sealed record RecognitionRequest(string Operation, string? Ink = null, string? Language = null);
internal sealed record RecognitionResponse(string? Text = null, List<string>? Languages = null, string? Error = null);
