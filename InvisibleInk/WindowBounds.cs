using System.Runtime.InteropServices;
using System.Windows;
using System.Windows.Interop;

namespace InvisibleInk;

internal static class WindowBounds
{
    public static readonly DependencyProperty FullScreenProperty = DependencyProperty.RegisterAttached("FullScreen", typeof(bool), typeof(WindowBounds), new PropertyMetadata(false));
    public static void Attach(Window window) => window.SourceInitialized += (_, _) =>
        HwndSource.FromHwnd(new WindowInteropHelper(window).Handle)?.AddHook((IntPtr hwnd, int message, IntPtr wParam, IntPtr lParam, ref bool handled) => Hook(window, hwnd, message, lParam, ref handled));

    private static IntPtr Hook(Window window, IntPtr hwnd, int message, IntPtr lParam, ref bool handled)
    {
        if (message != 0x0024) return IntPtr.Zero; // WM_GETMINMAXINFO, in physical pixels.
        var monitor = MonitorFromWindow(hwnd, 2);
        var info = new MonitorInfo { Size = Marshal.SizeOf<MonitorInfo>() };
        if (!GetMonitorInfo(monitor, ref info)) return IntPtr.Zero;
        var limits = Marshal.PtrToStructure<MinMaxInfo>(lParam);
        var bounds = (bool)window.GetValue(FullScreenProperty) ? info.Monitor : info.Work;
        limits.MaxPosition = new PointInt { X = bounds.Left - info.Monitor.Left, Y = bounds.Top - info.Monitor.Top };
        limits.MaxSize = new PointInt { X = bounds.Right - bounds.Left, Y = bounds.Bottom - bounds.Top };
        Marshal.StructureToPtr(limits, lParam, false);
        handled = true;
        return IntPtr.Zero;
    }
    [StructLayout(LayoutKind.Sequential)] private struct PointInt { public int X, Y; }
    [StructLayout(LayoutKind.Sequential)] private struct RectInt { public int Left, Top, Right, Bottom; }
    [StructLayout(LayoutKind.Sequential)] private struct MonitorInfo { public int Size; public RectInt Monitor, Work; public int Flags; }
    [StructLayout(LayoutKind.Sequential)] private struct MinMaxInfo { public PointInt Reserved, MaxSize, MaxPosition, MinTrackSize, MaxTrackSize; }
    [DllImport("user32.dll")] private static extern IntPtr MonitorFromWindow(IntPtr hwnd, uint flags);
    [DllImport("user32.dll", CharSet = CharSet.Auto)] [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool GetMonitorInfo(IntPtr monitor, ref MonitorInfo info);
}
