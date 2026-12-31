using System.Text;

namespace WindowsAgent;

internal static class QrCodeEncoder
{
    private readonly record struct VersionSpec(
        int Version,
        int Size,
        int TotalDataBytes,
        int EcBytesPerBlock,
        int Group1Blocks,
        int Group1DataBytes,
        int Group2Blocks,
        int Group2DataBytes,
        int[] AlignmentCenters);

    private static readonly VersionSpec[] Specs =
    [
        new(1, 21, 16, 10, 1, 16, 0, 0, []),
        new(2, 25, 28, 16, 1, 28, 0, 0, [6, 18]),
        new(3, 29, 44, 26, 1, 44, 0, 0, [6, 22]),
        new(4, 33, 64, 18, 2, 32, 0, 0, [6, 26]),
        new(5, 37, 86, 24, 2, 43, 0, 0, [6, 30]),
        new(6, 41, 108, 16, 4, 27, 0, 0, [6, 34])
    ];

    private static readonly byte[] GfExp = new byte[512];
    private static readonly byte[] GfLog = new byte[256];

    static QrCodeEncoder()
    {
        int x = 1;
        for (int i = 0; i < 255; i++)
        {
            GfExp[i] = (byte)x;
            GfLog[x] = (byte)i;
            x <<= 1;
            if ((x & 0x100) != 0)
                x ^= 0x11D;
        }
        for (int i = 255; i < 512; i++)
            GfExp[i] = GfExp[i - 255];
    }

    public static bool[,] Encode(string text)
    {
        var payload = Encoding.UTF8.GetBytes(text);
        var spec = Specs.FirstOrDefault(s => payload.Length + 2 <= s.TotalDataBytes);
        if (spec.Version == 0)
            spec = Specs[^1];

        int maxPayload = spec.TotalDataBytes - 2;
        if (payload.Length > maxPayload)
            payload = payload[..maxPayload];

        var dataBits = new List<bool>(spec.TotalDataBytes * 8);
        AppendBits(dataBits, 0b0100, 4); // Byte mode
        AppendBits(dataBits, payload.Length, 8);
        foreach (var b in payload)
            AppendBits(dataBits, b, 8);

        int maxBits = spec.TotalDataBytes * 8;
        int terminator = Math.Min(4, maxBits - dataBits.Count);
        for (int i = 0; i < terminator; i++)
            dataBits.Add(false);
        while (dataBits.Count % 8 != 0)
            dataBits.Add(false);

        var dataBytes = new List<byte>(spec.TotalDataBytes);
        for (int i = 0; i < dataBits.Count; i += 8)
        {
            byte val = 0;
            for (int bit = 0; bit < 8; bit++)
                val = (byte)((val << 1) | (dataBits[i + bit] ? 1 : 0));
            dataBytes.Add(val);
        }

        byte[] pad = [0xEC, 0x11];
        int padIdx = 0;
        while (dataBytes.Count < spec.TotalDataBytes)
        {
            dataBytes.Add(pad[padIdx]);
            padIdx ^= 1;
        }

        var codewords = InterleaveBlocks(dataBytes.ToArray(), spec);

        int size = spec.Size;
        var modules = new bool[size, size];
        var isFunction = new bool[size, size];

        DrawFunctionPatterns(modules, isFunction, spec);
        PlaceCodewords(modules, isFunction, codewords, size);

        int bestMask = 0;
        int bestPenalty = int.MaxValue;
        for (int mask = 0; mask < 8; mask++)
        {
            var candidate = (bool[,])modules.Clone();
            ApplyMask(candidate, isFunction, mask, size);
            DrawFormatInfo(candidate, mask, size);
            int penalty = EvaluatePenalty(candidate, size);
            if (penalty < bestPenalty)
            {
                bestPenalty = penalty;
                bestMask = mask;
            }
        }

        ApplyMask(modules, isFunction, bestMask, size);
        DrawFormatInfo(modules, bestMask, size);
        return modules;
    }

    private static void AppendBits(List<bool> bits, int value, int count)
    {
        for (int i = count - 1; i >= 0; i--)
            bits.Add(((value >> i) & 1) != 0);
    }

    private static byte[] InterleaveBlocks(byte[] data, VersionSpec spec)
    {
        int totalBlocks = spec.Group1Blocks + spec.Group2Blocks;
        var dataBlocks = new byte[totalBlocks][];
        var ecBlocks = new byte[totalBlocks][];
        var generator = ComputeRsGenerator(spec.EcBytesPerBlock);

        int offset = 0;
        for (int b = 0; b < totalBlocks; b++)
        {
            int len = b < spec.Group1Blocks ? spec.Group1DataBytes : spec.Group2DataBytes;
            var block = new byte[len];
            Array.Copy(data, offset, block, 0, len);
            offset += len;
            dataBlocks[b] = block;
            ecBlocks[b] = ComputeRsRemainder(block, generator, spec.EcBytesPerBlock);
        }

        var result = new List<byte>(data.Length + totalBlocks * spec.EcBytesPerBlock);
        int maxDataLen = Math.Max(spec.Group1DataBytes, spec.Group2DataBytes);
        for (int i = 0; i < maxDataLen; i++)
        {
            for (int b = 0; b < totalBlocks; b++)
            {
                if (i < dataBlocks[b].Length)
                    result.Add(dataBlocks[b][i]);
            }
        }
        for (int i = 0; i < spec.EcBytesPerBlock; i++)
        {
            for (int b = 0; b < totalBlocks; b++)
                result.Add(ecBlocks[b][i]);
        }

        return result.ToArray();
    }

    private static byte[] ComputeRsGenerator(int degree)
    {
        var poly = new byte[degree];
        poly[^1] = 1;
        int root = 1;
        for (int i = 0; i < degree; i++)
        {
            for (int j = 0; j < degree; j++)
            {
                poly[j] = GfMultiply(poly[j], (byte)root);
                if (j + 1 < degree)
                    poly[j] ^= poly[j + 1];
            }
            root = GfMultiply((byte)root, 0x02);
        }
        return poly;
    }

    private static byte[] ComputeRsRemainder(byte[] data, byte[] generator, int ecCount)
    {
        var result = new byte[ecCount];
        foreach (byte b in data)
        {
            byte factor = (byte)(b ^ result[0]);
            Array.Copy(result, 1, result, 0, ecCount - 1);
            result[^1] = 0;
            for (int i = 0; i < ecCount; i++)
                result[i] ^= GfMultiply(generator[i], factor);
        }
        return result;
    }

    private static byte GfMultiply(byte x, byte y)
    {
        if (x == 0 || y == 0)
            return 0;
        return GfExp[GfLog[x] + GfLog[y]];
    }

    private static void DrawFunctionPatterns(bool[,] modules, bool[,] isFunction, VersionSpec spec)
    {
        int size = spec.Size;
        for (int i = 0; i < size; i++)
        {
            SetFunc(modules, isFunction, 6, i, i % 2 == 0);
            SetFunc(modules, isFunction, i, 6, i % 2 == 0);
        }

        DrawFinder(modules, isFunction, 3, 3, size);
        DrawFinder(modules, isFunction, size - 4, 3, size);
        DrawFinder(modules, isFunction, 3, size - 4, size);

        var centers = spec.AlignmentCenters;
        for (int i = 0; i < centers.Length; i++)
        {
            for (int j = 0; j < centers.Length; j++)
            {
                if ((i == 0 && j == 0) ||
                    (i == 0 && j == centers.Length - 1) ||
                    (i == centers.Length - 1 && j == 0))
                    continue;
                DrawAlignment(modules, isFunction, centers[i], centers[j]);
            }
        }

        // Format info reservation
        for (int i = 0; i <= 8; i++)
        {
            if (i != 6)
            {
                SetFunc(modules, isFunction, 8, i, false);
                SetFunc(modules, isFunction, i, 8, false);
            }
        }
        for (int i = size - 8; i < size; i++)
        {
            SetFunc(modules, isFunction, 8, i, false);
            SetFunc(modules, isFunction, i, 8, false);
        }
        SetFunc(modules, isFunction, 8, size - 8, true); // Dark module
    }

    private static void DrawFinder(bool[,] modules, bool[,] isFunction, int cx, int cy, int size)
    {
        for (int dy = -4; dy <= 4; dy++)
        {
            for (int dx = -4; dx <= 4; dx++)
            {
                int x = cx + dx;
                int y = cy + dy;
                if (x < 0 || y < 0 || x >= size || y >= size)
                    continue;
                int dist = Math.Max(Math.Abs(dx), Math.Abs(dy));
                bool dark = dist != 2 && dist != 4;
                SetFunc(modules, isFunction, x, y, dark);
            }
        }
    }

    private static void DrawAlignment(bool[,] modules, bool[,] isFunction, int cx, int cy)
    {
        for (int dy = -2; dy <= 2; dy++)
        {
            for (int dx = -2; dx <= 2; dx++)
            {
                int dist = Math.Max(Math.Abs(dx), Math.Abs(dy));
                SetFunc(modules, isFunction, cx + dx, cy + dy, dist != 1);
            }
        }
    }

    private static void SetFunc(bool[,] modules, bool[,] isFunction, int x, int y, bool dark)
    {
        modules[y, x] = dark;
        isFunction[y, x] = true;
    }

    private static void PlaceCodewords(bool[,] modules, bool[,] isFunction, byte[] data, int size)
    {
        int bitIdx = 0;
        int totalBits = data.Length * 8;
        for (int right = size - 1; right >= 1; right -= 2)
        {
            if (right == 6)
                right = 5;

            for (int vert = 0; vert < size; vert++)
            {
                bool upward = ((right + 1) & 2) == 0;
                int y = upward ? size - 1 - vert : vert;
                for (int j = 0; j < 2; j++)
                {
                    int x = right - j;
                    if (!isFunction[y, x])
                    {
                        bool dark = bitIdx < totalBits && ((data[bitIdx >> 3] >> (7 - (bitIdx & 7))) & 1) != 0;
                        modules[y, x] = dark;
                        bitIdx++;
                    }
                }
            }
        }
    }

    private static void ApplyMask(bool[,] modules, bool[,] isFunction, int mask, int size)
    {
        for (int y = 0; y < size; y++)
        {
            for (int x = 0; x < size; x++)
            {
                if (isFunction[y, x])
                    continue;

                bool invert = mask switch
                {
                    0 => (x + y) % 2 == 0,
                    1 => y % 2 == 0,
                    2 => x % 3 == 0,
                    3 => (x + y) % 3 == 0,
                    4 => (x / 3 + y / 2) % 2 == 0,
                    5 => (x * y) % 2 + (x * y) % 3 == 0,
                    6 => ((x * y) % 2 + (x * y) % 3) % 2 == 0,
                    7 => ((x + y) % 2 + (x * y) % 3) % 2 == 0,
                    _ => false
                };
                if (invert)
                    modules[y, x] = !modules[y, x];
            }
        }
    }

    private static void DrawFormatInfo(bool[,] modules, int mask, int size)
    {
        // ECL M = 00
        int data = (0b00 << 3) | mask;
        int rem = data;
        for (int i = 0; i < 10; i++)
            rem = (rem << 1) ^ (((rem >> 9) & 1) * 0x537);
        int bits = ((data << 10) | rem) ^ 0x5412;

        // First copy (around top-left finder)
        for (int i = 0; i <= 5; i++)
            modules[8, i] = ((bits >> (14 - i)) & 1) != 0;
        modules[8, 7] = ((bits >> 8) & 1) != 0;
        modules[8, 8] = ((bits >> 7) & 1) != 0;
        modules[7, 8] = ((bits >> 6) & 1) != 0;
        for (int y = 0; y <= 5; y++)
            modules[y, 8] = ((bits >> y) & 1) != 0;

        // Second copy (bottom-left vertical and top-right horizontal)
        for (int i = 0; i < 7; i++)
            modules[size - 1 - i, 8] = ((bits >> (14 - i)) & 1) != 0;
        for (int i = 0; i < 8; i++)
            modules[8, size - 8 + i] = ((bits >> (7 - i)) & 1) != 0;
        modules[size - 8, 8] = true;
    }

    private static int EvaluatePenalty(bool[,] m, int size)
    {
        int penalty = 0;
        for (int y = 0; y < size; y++)
        {
            int runX = 0, runY = 0;
            bool colorX = false, colorY = false;
            for (int x = 0; x < size; x++)
            {
                if (x == 0 || m[y, x] != colorX)
                {
                    if (runX >= 5) penalty += 3 + (runX - 5);
                    colorX = m[y, x];
                    runX = 1;
                }
                else runX++;

                if (x == 0 || m[x, y] != colorY)
                {
                    if (runY >= 5) penalty += 3 + (runY - 5);
                    colorY = m[x, y];
                    runY = 1;
                }
                else runY++;
            }
            if (runX >= 5) penalty += 3 + (runX - 5);
            if (runY >= 5) penalty += 3 + (runY - 5);
        }

        for (int y = 0; y < size - 1; y++)
        {
            for (int x = 0; x < size - 1; x++)
            {
                bool c = m[y, x];
                if (c == m[y, x + 1] && c == m[y + 1, x] && c == m[y + 1, x + 1])
                    penalty += 3;
            }
        }

        int darkCount = 0;
        for (int y = 0; y < size; y++)
            for (int x = 0; x < size; x++)
                if (m[y, x]) darkCount++;
        int percent = darkCount * 100 / (size * size);
        penalty += Math.Abs(percent - 50) / 5 * 10;
        return penalty;
    }
}
