// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// Safe removal, as Windows does it. Never forced: when something still uses the card, nothing happens and the reason is given.
using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Runtime.InteropServices;
using System.Text;
using System.Threading;
static class Eject {
  /** What a drive letter belongs to. camera: the whole USB device is a Sony camera, its card and its small PMHOME drive.
      Otherwise it is a card in a reader, where only that one card is ejected, because a reader can hold others. */
  public class Drive { public string Root, Usb; public bool Camera; public uint Node; }
  const uint Number = 0x2D1080, Lock = 0x90018, Unlock = 0x9001C, Dismount = 0x90020, Allow = 0x2D4804, Out = 0x2D4808;
  [StructLayout(LayoutKind.Sequential)] struct Info { public int Size; public Guid Class; public uint Node; public IntPtr Reserved; }
  [DllImport("kernel32", CharSet = CharSet.Unicode, SetLastError = true)] static extern IntPtr CreateFile(string name, uint access, uint share, IntPtr security, uint how, uint flags, IntPtr template);
  [DllImport("kernel32", SetLastError = true)] static extern bool DeviceIoControl(IntPtr h, uint code, byte[] send, int sent, byte[] get, int size, out int got, IntPtr overlapped);
  [DllImport("kernel32")] static extern bool CloseHandle(IntPtr h);
  [DllImport("kernel32")] static extern bool FlushFileBuffers(IntPtr h);
  [DllImport("setupapi", CharSet = CharSet.Unicode)] static extern IntPtr SetupDiGetClassDevs(ref Guid kind, IntPtr e, IntPtr w, uint flags);
  [DllImport("setupapi")] static extern bool SetupDiEnumDeviceInterfaces(IntPtr set, IntPtr dev, ref Guid kind, int i, ref Info data);
  [DllImport("setupapi", CharSet = CharSet.Unicode)] static extern bool SetupDiGetDeviceInterfaceDetail(IntPtr set, ref Info data, IntPtr detail, int size, out int need, ref Info dev);
  [DllImport("setupapi")] static extern bool SetupDiDestroyDeviceInfoList(IntPtr set);
  [DllImport("cfgmgr32")] static extern int CM_Get_Parent(out uint parent, uint node, int flags);
  [DllImport("cfgmgr32", CharSet = CharSet.Unicode)] static extern int CM_Get_Device_IDW(uint node, StringBuilder id, int size, int flags);
  [DllImport("cfgmgr32", CharSet = CharSet.Unicode)] static extern int CM_Locate_DevNodeW(out uint node, string id, int flags);
  [DllImport("cfgmgr32", CharSet = CharSet.Unicode)] static extern int CM_Request_Device_EjectW(uint node, out int veto, StringBuilder name, int size, int flags);
  [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode)] struct Process { public int Id; public System.Runtime.InteropServices.ComTypes.FILETIME Start; [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 256)] public string App; [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 64)] public string Service; public int Type; public uint Status, Session; [MarshalAs(UnmanagedType.Bool)] public bool Restart; }
  [DllImport("rstrtmgr", CharSet = CharSet.Unicode)] static extern int RmStartSession(out uint session, int flags, StringBuilder key);
  [DllImport("rstrtmgr", CharSet = CharSet.Unicode)] static extern int RmRegisterResources(uint session, uint files, string[] names, uint apps, IntPtr a, uint services, string[] s);
  [DllImport("rstrtmgr")] static extern int RmGetList(uint session, out uint need, ref uint count, [In, Out] Process[] list, ref uint reasons);
  [DllImport("rstrtmgr")] static extern int RmEndSession(uint session);

  static IntPtr OpenVolume(string path, uint access) { IntPtr h = CreateFile(path, access, 3, IntPtr.Zero, 3, 0, IntPtr.Zero); return h == new IntPtr(-1) ? IntPtr.Zero : h; }
  static int DiskNumber(string path) {
    IntPtr h = OpenVolume(path, 0); if (h == IntPtr.Zero) return -1;
    try { byte[] b = new byte[12]; int n; return DeviceIoControl(h, Number, null, 0, b, 12, out n, IntPtr.Zero) && BitConverter.ToInt32(b, 0) == 7 ? BitConverter.ToInt32(b, 4) : -1; } finally { CloseHandle(h); }
  }
  static string Id(uint node) { StringBuilder s = new StringBuilder(400); return CM_Get_Device_IDW(node, s, 400, 0) == 0 ? s.ToString().ToUpperInvariant() : ""; }
  /** Finds the device of a drive letter, or null when it is not certain. */
  public static Drive Find(string root) {
    if (root.Length != 3) return null;
    int number = DiskNumber(@"\\.\" + root.Substring(0, 2)); if (number < 0) return null;
    Guid disks = new Guid("53F56307-B6BF-11D0-94F2-00A0C91EFB8B"); IntPtr set = SetupDiGetClassDevs(ref disks, IntPtr.Zero, IntPtr.Zero, 0x12);
    if (set == new IntPtr(-1)) return null;
    try {
      Info i = new Info(); i.Size = Marshal.SizeOf(typeof(Info));
      for (int k = 0; SetupDiEnumDeviceInterfaces(set, IntPtr.Zero, ref disks, k, ref i); k++) {
        Info dev = new Info(); dev.Size = i.Size; int need; SetupDiGetDeviceInterfaceDetail(set, ref i, IntPtr.Zero, 0, out need, ref dev);
        IntPtr p = Marshal.AllocHGlobal(need);
        try {
          Marshal.WriteInt32(p, IntPtr.Size == 8 ? 8 : 6);
          if (!SetupDiGetDeviceInterfaceDetail(set, ref i, p, need, out need, ref dev) || DiskNumber(Marshal.PtrToStringUni(IntPtr.Add(p, 4))) != number) continue;
          uint usb; if (CM_Get_Parent(out usb, dev.Node, 0) != 0) return null;
          string disk = Id(dev.Node), parent = Id(usb);
          if (!disk.StartsWith(@"USBSTOR\") && !disk.StartsWith(@"SD\") && !disk.StartsWith(@"SCSI\")) return null;
          return new Drive { Root = root, Usb = parent, Node = usb, Camera = disk.StartsWith(@"USBSTOR\DISK&VEN_SONY&PROD_DSC") && parent.StartsWith(@"USB\VID_054C&") };
        } finally { Marshal.FreeHGlobal(p); }
      }
    } finally { SetupDiDestroyDeviceInfoList(set); }
    return null;
  }
  public static bool Plugged(Drive d) { uint n; return d.Camera ? CM_Locate_DevNodeW(out n, d.Usb, 0) == 0 : new DriveInfo(d.Root).IsReady; }
  /** Asks Windows to let go of it. False when a program still uses it. */
  public static bool Go(Drive d) {
    for (int i = 0; i < 4; i++) { if (i > 0) Thread.Sleep(700); if (d.Camera ? Device(d) : Card(d)) return true; } // short uses, such as a thumbnail, pass by themselves
    return false;
  }
  static bool Device(Drive d) { int veto; return CM_Request_Device_EjectW(d.Node, out veto, new StringBuilder(260), 260, 0) == 0 && veto == 0; }
  static bool Card(Drive d) {
    IntPtr h = OpenVolume(@"\\.\" + d.Root.Substring(0, 2), 0xC0000000); if (h == IntPtr.Zero) return false;
    try {
      int n; if (!DeviceIoControl(h, Lock, null, 0, null, 0, out n, IntPtr.Zero)) return false; // only works when nobody has a file open
      if (!DeviceIoControl(h, Dismount, null, 0, null, 0, out n, IntPtr.Zero)) { DeviceIoControl(h, Unlock, null, 0, null, 0, out n, IntPtr.Zero); return false; }
      DeviceIoControl(h, Allow, new byte[1], 1, null, 0, out n, IntPtr.Zero);
      return DeviceIoControl(h, Out, null, 0, null, 0, out n, IntPtr.Zero);
    } finally { CloseHandle(h); }
  }
  /** Writes out what is left and has Windows close the card's file system, without ejecting: the camera stays reachable for the installer.
      False when a program still uses the card. A card that is locked or gone has nothing left to write. */
  public static bool Release(string root) {
    for (int i = 0; i < 5; i++) {
      if (i > 0) System.Threading.Thread.Sleep(700);
      IntPtr h = OpenVolume(@"\\.\" + root.Substring(0, 2), 0xC0000000); if (h == IntPtr.Zero) { if (Marshal.GetLastWin32Error() == 32) continue; return true; }
      try {
        int n; FlushFileBuffers(h);
        if (DeviceIoControl(h, Lock, null, 0, null, 0, out n, IntPtr.Zero)) return DeviceIoControl(h, Dismount, null, 0, null, 0, out n, IntPtr.Zero); // closing it unlocks it
        if (Marshal.GetLastWin32Error() == 19) return true;
      } finally { CloseHandle(h); }
    }
    return false;
  }
  /** Names of the programs that have a file on the card open. Windows cannot always tell. */
  public static string[] Users(string root) {
    uint session; if (RmStartSession(out session, 0, new StringBuilder(64)) != 0) return new string[0];
    try {
      List<string> files = new List<string>(); Collect(new DirectoryInfo(root), files);
      uint need, reasons = 0, count = 20; Process[] list = new Process[20];
      if (files.Count == 0 || RmRegisterResources(session, (uint)files.Count, files.ToArray(), 0, IntPtr.Zero, 0, null) != 0 || RmGetList(session, out need, ref count, list, ref reasons) != 0) return new string[0];
      return list.Take((int)count).Select(p => p.App).Where(n => !string.IsNullOrEmpty(n)).Distinct().ToArray();
    } catch { return new string[0]; } finally { RmEndSession(session); }
  }
  static void Collect(DirectoryInfo d, List<string> files) {
    try {
      foreach (FileInfo f in d.GetFiles().OrderByDescending(f => f.LastWriteTimeUtc)) { if (files.Count >= 3000) return; files.Add(f.FullName); }
      foreach (DirectoryInfo s in d.GetDirectories()) Collect(s, files);
    } catch { }
  }
}
