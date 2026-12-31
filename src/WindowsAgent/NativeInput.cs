using System.Runtime.InteropServices;

namespace WindowsAgent;

internal enum MouseButton
{
    Left,
    Right
}

internal static partial class NativeInput
{
    [Flags]
    private enum MouseEvent : uint
    {
        Move = 0x0001,
        LeftDown = 0x0002,
        LeftUp = 0x0004,
        RightDown = 0x0008,
        RightUp = 0x0010,
        Wheel = 0x0800
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct Input
    {
        public int Type;
        public InputUnion Union;
    }

    [StructLayout(LayoutKind.Explicit)]
    private struct InputUnion
    {
        [FieldOffset(0)] public MouseInput Mouse;
        [FieldOffset(0)] public KeyboardInput Keyboard;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct MouseInput
    {
        public int X;
        public int Y;
        public uint MouseData;
        public uint Flags;
        public uint Time;
        public nuint ExtraInfo;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct KeyboardInput
    {
        public ushort VirtualKey;
        public ushort ScanCode;
        public uint Flags;
        public uint Time;
        public nuint ExtraInfo;
    }

    [LibraryImport("user32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool SendInput(uint count, Input[] inputs, int size);

    [LibraryImport("user32.dll")]
    private static partial short GetSystemMetrics(int index);

    public static void Move(int dx, int dy)
    {
        var input = new Input
        {
            Type = 0,
            Union = new InputUnion
            {
                Mouse = new MouseInput
                {
                    X = dx,
                    Y = dy,
                    Flags = (uint)MouseEvent.Move
                }
            }
        };
        SendInput(1, [input], Marshal.SizeOf<Input>());
    }

    public static void Mouse(MouseButton button, bool down)
    {
        var flags = button switch
        {
            MouseButton.Left => down ? MouseEvent.LeftDown : MouseEvent.LeftUp,
            _ => down ? MouseEvent.RightDown : MouseEvent.RightUp
        };
        var input = new Input
        {
            Type = 0,
            Union = new InputUnion { Mouse = new MouseInput { Flags = (uint)flags } }
        };
        SendInput(1, [input], Marshal.SizeOf<Input>());
    }

    public static void Scroll(int dy)
    {
        var input = new Input
        {
            Type = 0,
            Union = new InputUnion
            {
                Mouse = new MouseInput
                {
                    MouseData = unchecked((uint)(dy * 120)),
                    Flags = (uint)MouseEvent.Wheel
                }
            }
        };
        SendInput(1, [input], Marshal.SizeOf<Input>());
    }

    public static void Key(ushort virtualKey, bool down)
    {
        var input = new Input
        {
            Type = 1,
            Union = new InputUnion
            {
                Keyboard = new KeyboardInput
                {
                    VirtualKey = virtualKey,
                    Flags = down ? 0u : 0x2u
                }
            }
        };
        SendInput(1, [input], Marshal.SizeOf<Input>());
    }

    public static void Text(string text)
    {
        foreach (var character in text)
        {
            var down = new Input
            {
                Type = 1,
                Union = new InputUnion
                {
                    Keyboard = new KeyboardInput
                    {
                        ScanCode = character,
                        Flags = 0x4
                    }
                }
            };
            var up = down;
            up.Union.Keyboard.Flags = 0x4 | 0x2;
            var downArray = new Input[] { down };
            var upArray = new Input[] { up };
            SendInput(1, downArray, Marshal.SizeOf<Input>());
            SendInput(1, upArray, Marshal.SizeOf<Input>());
        }
    }
}
