// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// Finds the camera and its card, and writes to that card. Shared by Umbra Studio and the small installer of the web page.
// Only the first Sony a7 counts: umbraLUT works with its memory directly and could freeze another model.
using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Runtime.InteropServices;
using System.Text;
using System.Text.RegularExpressions;
static class Camera {
  public const string Model = "ILCE-7";
  public class Card { public string Root, Label; public long Free; }
  /** State: ok, none, several, model (another camera), mode (connected, but not as a drive), nocard, unused (no photo folder yet) or locked.
      Cards: where the looks can go. More than one when the camera shows more than one card. */
  public class Found { public string State = "none", Name = ""; public List<Card> Cards = new List<Card>(); public List<string> Roots = new List<string>(); }

  [StructLayout(LayoutKind.Sequential)] struct Info { public int Size; public Guid Class; public uint Node; public IntPtr Reserved; }
  [StructLayout(LayoutKind.Sequential)] struct Key { public Guid Group; public uint Id; }
  [DllImport("setupapi", CharSet = CharSet.Unicode)] static extern IntPtr SetupDiGetClassDevsW(IntPtr kind, string bus, IntPtr w, uint flags);
  [DllImport("setupapi")] static extern bool SetupDiEnumDeviceInfo(IntPtr set, int i, ref Info data);
  [DllImport("setupapi")] static extern bool SetupDiDestroyDeviceInfoList(IntPtr set);
  [DllImport("cfgmgr32", CharSet = CharSet.Unicode)] static extern int CM_Get_Device_IDW(uint node, StringBuilder id, int size, int flags);
  [DllImport("cfgmgr32", CharSet = CharSet.Unicode)] static extern int CM_Get_DevNode_PropertyW(uint node, ref Key key, out uint type, byte[] data, ref int size, int flags);
  [DllImport("kernel32", CharSet = CharSet.Unicode)] static extern bool GetVolumeInformationW(string root, StringBuilder name, int nameSize, IntPtr serial, IntPtr most, out uint flags, StringBuilder system, int systemSize);

  /** The Sony cameras that are plugged in: device id and the name they give themselves, such as ILCE-7. Sony's USB sticks, game controllers and headphones are left out. */
  static List<KeyValuePair<string, string>> Plugged() {
    List<KeyValuePair<string, string>> l = new List<KeyValuePair<string, string>>();
    IntPtr set = SetupDiGetClassDevsW(IntPtr.Zero, "USB", IntPtr.Zero, 6); if (set == new IntPtr(-1)) return l;
    try {
      Info i = new Info(); i.Size = Marshal.SizeOf(typeof(Info));
      for (int k = 0; SetupDiEnumDeviceInfo(set, k, ref i); k++) {
        StringBuilder s = new StringBuilder(400); if (CM_Get_Device_IDW(i.Node, s, 400, 0) != 0) continue;
        string id = s.ToString().ToUpperInvariant(); if (!id.StartsWith(@"USB\VID_054C&") || id.Contains("&MI_")) continue;
        Key name = new Key { Group = new Guid("540B947E-8B40-45BC-A8A2-6A0B894CBDA2"), Id = 4 }; uint type; byte[] b = new byte[512]; int size = b.Length; // the name from the device itself
        string says = CM_Get_DevNode_PropertyW(i.Node, ref name, out type, b, ref size, 0) == 0 ? Encoding.Unicode.GetString(b, 0, size).TrimEnd('\0').Trim() : "";
        if (Regex.IsMatch(says, @"\A(ILCE|ILCA|ILME|NEX|SLT|DSLR|DSC|ZV|HDR|FDR)-", RegexOptions.IgnoreCase)) l.Add(new KeyValuePair<string, string>(id, says));
        else if (Drives().Any(d => d.Usb == id && d.Camera)) l.Add(new KeyValuePair<string, string>(id, says)); // calls itself a camera only as a drive
      }
    } finally { SetupDiDestroyDeviceInfoList(set); }
    return l;
  }
  /** Removable drive letters whose device is known. */
  static List<Eject.Drive> Drives() {
    return DriveInfo.GetDrives().Where(d => d.DriveType == DriveType.Removable).Select(d => { try { return Eject.Find(d.RootDirectory.FullName); } catch { return null; } }).Where(d => d != null).ToList();
  }
  static bool Locked(string root) { uint flags; return GetVolumeInformationW(root, null, 0, IntPtr.Zero, IntPtr.Zero, out flags, null, 0) && (flags & 0x80000) != 0; }

  /** Looks for the one camera and only reads. */
  public static Found Look() {
    Found f = new Found(); List<KeyValuePair<string, string>> all = Plugged();
    if (all.Count == 0) return f;
    f.Name = all.Select(c => c.Value).FirstOrDefault(n => n != Model) ?? Model;
    if (all.Count > 1) { f.State = "several"; return f; }
    if (f.Name != Model) { f.State = "model"; return f; }
    List<string> mine = Drives().Where(d => d.Camera && d.Usb == all[0].Key).Select(d => d.Root).ToList();
    if (mine.Count == 0) { f.State = "mode"; return f; }
    bool unused = false, locked = false;
    foreach (string root in mine) try {
      DriveInfo d = new DriveInfo(root); if (!d.IsReady || d.VolumeLabel == "PMHOME") continue; // the a7 also shows a small drive of its own
      f.Roots.Add(root);
      if (Locked(root)) locked = true; else if (!Directory.Exists(Path.Combine(root, "DCIM"))) unused = true;
      else f.Cards.Add(new Card { Root = root, Free = d.AvailableFreeSpace, Label = (d.VolumeLabel != "" ? d.VolumeLabel + " " : "") + root.Substring(0, 2) + ", " + (d.TotalSize / 1000000000.0).ToString("0") + " GB" });
    } catch (IOException) { }
    f.State = f.Cards.Count > 0 ? "ok" : locked ? "locked" : unused ? "unused" : "nocard";
    return f;
  }
  /** For the tests: a folder instead of the card, and a state such as "locked" or "model ILCE-6000". */
  public static Found Pretend(string folder, string state) {
    string[] p = (state ?? "ok").Trim().Split(' '); Found f = new Found { State = p[0], Name = p.Length > 1 && p[0] == "model" ? p[1] : Model };
    if (p[0] != "ok") return f;
    foreach (string r in folder.Split('|')) { f.Roots.Add(r); f.Cards.Add(new Card { Root = r, Label = Path.GetFileName(r), Free = p.Length > 1 ? long.Parse(p[1]) : 100000000000 }); }
    return f;
  }

  /** Writes one file, reads it back, and only then gives it its name. fresh: never in place of a file that is there. */
  public static void Put(string dir, string name, byte[] data, bool fresh) {
    string file = Path.Combine(dir, name), temp = Path.Combine(dir, name.Substring(0, name.Length - 3) + "TMP"); bool sample = name.EndsWith(".SMP"), own = false;
    if (fresh && File.Exists(file)) throw new Exception(name + " is already on the card, so it was left as it is.");
    try {
      Directory.CreateDirectory(dir);
      // A leftover from an interrupted copy starts like a look file. Anything else belongs to someone else.
      if (File.Exists(temp)) using (FileStream f = File.OpenRead(temp)) { byte[] h = new byte[2]; int n = f.Read(h, 0, 2); if (n > 0 && !(n == 2 && h[0] == (sample ? 83 : 65) && h[1] == (sample ? 77 : 76))) throw new Exception(Path.GetFileName(temp) + " on the card belongs to another program, so " + name + " was not saved."); }
      own = true;
      using (FileStream f = new FileStream(temp, FileMode.Create, FileAccess.Write, FileShare.None, 65536, FileOptions.WriteThrough)) { f.Write(data, 0, data.Length); f.Flush(true); }
      if (!File.ReadAllBytes(temp).SequenceEqual(data)) throw new Exception(name + " did not save correctly. Try again or check the card.");
      if (!fresh) File.Delete(file);
      File.Move(temp, file);
      using (FileStream f = new FileStream(file, FileMode.Open, FileAccess.ReadWrite)) f.Flush(true); // the new name reaches the card too
    } catch (IOException e) {
      int code = e.HResult & 0xFFFF;
      if (code == 112 || code == 39) throw new Exception("The card is full. Make some room on it, then try again.");
      if (code == 19) throw new Exception("The card is locked. Slide the small switch on its side up, then try again.");
      throw;
    } finally { if (own) try { if (File.Exists(temp)) File.Delete(temp); } catch { } }
  }
}
