namespace InvisibleInk;

public sealed record PenPacketTrace(int StrokeSamples, int PacketSamples, int? DeliveryAgeMs, double ProcessingMs);
public sealed record PenInputTrace(string Input, DateTimeOffset Started, int Samples, int Packets, int LargestPacket,
    int? MaximumDeliveryAgeMs, double MaximumProcessingMs, int RenderedSamples, int RenderFrames,
    int DeferredFrames, double MaximumRasterWorkMs, IReadOnlyList<PenPacketTrace> FirstPackets, IReadOnlyList<PenPacketTrace> LastPackets);
