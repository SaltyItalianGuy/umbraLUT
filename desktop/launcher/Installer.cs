// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// Puts the camera app on the camera. The work is done by ma1co's Sony-PMCA-RE (installer\, inside this exe as installer.zip).
// A build without installer.zip has no installer, and nothing else in Umbra Studio needs it.
using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.IO.Compression;
using System.Linq;
using System.Reflection;
using System.Security.Cryptography.Pkcs;
using System.Text;
using System.Text.RegularExpressions;
using System.Threading;
static class Installer {
  // The camera app's name and files. When the app gets another name, change it here and in build.ps1.
  const string App = "umbraLUT", Package = "cam.alder.app", Folder = "alder app", Files = "*-A7-v*.apk";

  class Apk { public byte[] Data, Cert; public string Package, Version, From; public long Code; }
  static readonly object gate = new object();
  static Apk inside; static readonly Dictionary<string, Apk> seen = new Dictionary<string, Apk>();
  static bool running; static string step = "", had, now, error, detail; static int percent;
  public static bool Running { get { lock (gate) return running; } }

  static byte[] Resource(string name) { using (Stream s = Assembly.GetExecutingAssembly().GetManifestResourceStream(name)) { if (s == null) return null; MemoryStream m = new MemoryStream(); s.CopyTo(m); return m.ToArray(); } }
  static bool Has(string name) { return Assembly.GetExecutingAssembly().GetManifestResourceInfo(name) != null; }

  /** The newest camera app: the one inside this exe, or a newer one in the folder "alder app" on the desktop, if the same person signed it. */
  static Apk Newest(string test) {
    if (inside == null) { inside = Read(Resource("camera.apk")); inside.From = "inside"; }
    Apk best = inside; string dir = test ?? Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.DesktopDirectory), Folder);
    if (Directory.Exists(dir)) foreach (string f in Directory.GetFiles(dir, Files)) try {
      FileInfo i = new FileInfo(f); string key = f + "|" + i.Length + "|" + i.LastWriteTimeUtc.Ticks; Apk a;
      if (!seen.TryGetValue(key, out a)) { a = i.Length > 60000000 ? new Apk() : Read(File.ReadAllBytes(f)); a.Data = null; a.From = f; seen[key] = a; }
      if (a.Package == inside.Package && a.Code > best.Code && a.Cert.SequenceEqual(inside.Cert)) best = a;
    } catch { } // half-copied or damaged: the one inside is still there
    return best;
  }
  static Apk Read(byte[] data) {
    using (ZipArchive z = new ZipArchive(new MemoryStream(data))) {
      Func<ZipArchiveEntry, byte[]> all = e => { using (Stream s = e.Open()) { MemoryStream m = new MemoryStream(); s.CopyTo(m); return m.ToArray(); } };
      Apk a = new Apk { Data = data }; Manifest(all(z.GetEntry("AndroidManifest.xml")), a);
      SignedCms c = new SignedCms(); c.Decode(all(z.Entries.Single(e => Regex.IsMatch(e.FullName, @"\AMETA-INF/[^/]+\.RSA\z")))); a.Cert = c.Certificates[0].RawData;
      return a;
    }
  }
  /** Reads package and version from Android's packed manifest: a list of texts, then the first element with its attributes. */
  static void Manifest(byte[] b, Apk a) {
    Func<int, int> i4 = p => BitConverter.ToInt32(b, p), i2 = p => BitConverter.ToUInt16(b, p);
    List<string> texts = new List<string>();
    for (int at = 8; at + 8 <= b.Length; at += i4(at + 4)) {
      int kind = i2(at);
      if (kind == 1) {
        bool utf8 = (i4(at + 16) & 256) != 0; int start = at + i4(at + 20);
        for (int n = 0; n < i4(at + 8); n++) {
          int p = start + i4(at + 28 + 4 * n), len;
          if (utf8) { p += (b[p] & 128) != 0 ? 2 : 1; len = b[p++]; if ((len & 128) != 0) len = (len & 127) << 8 | b[p++]; texts.Add(Encoding.UTF8.GetString(b, p, len)); }
          else { len = i2(p); texts.Add(Encoding.Unicode.GetString(b, p + 2, len * 2)); }
        }
      } else if (kind == 0x102) {
        for (int n = 0; n < i2(at + 28); n++) {
          int p = at + 16 + i2(at + 24) + n * i2(at + 26); string name = texts[i4(p + 4)]; int raw = i4(p + 8);
          if (name == "package") a.Package = texts[raw]; else if (name == "versionName") a.Version = texts[raw >= 0 ? raw : i4(p + 16)]; else if (name == "versionCode") a.Code = i4(p + 16);
        }
        return;
      }
    }
  }

  static string Text(string s) { return s == null ? "null" : Launcher.Text(s); }
  public static string State(string test) {
    if (!Has("installer.zip") || !Has("camera.apk")) return "{\"available\":false}";
    lock (gate) {
      Apk a = Newest(test);
      return "{\"available\":true,\"name\":" + Text(App) + ",\"version\":" + Text(a.Version) + ",\"from\":" + Text(a.From == "inside" ? "" : Path.GetFileName(a.From)) + ",\"running\":" + (running ? "true" : "false") + ",\"step\":" + Text(step) + ",\"percent\":" + percent + ",\"had\":" + Text(had) + ",\"now\":" + Text(now) + ",\"error\":" + Text(error) + ",\"detail\":" + Text(detail) + "}";
    }
  }
  public static string Licences() { return Text(Encoding.UTF8.GetString(Resource("licences.txt") ?? new byte[0])); }

  /** test: the pretend camera's script and behaviour. A test run without it never gets as far as a camera. */
  public static void Start(string testApps, string[] test) {
    byte[] apk;
    lock (gate) {
      if (running) throw new Exception("The app is already being installed.");
      Apk a = Newest(testApps); apk = a.Data ?? File.ReadAllBytes(a.From);
      if (a.Data == null && !(Read(apk).Cert.SequenceEqual(inside.Cert) && Read(apk).Code == a.Code)) throw new Exception("The app file changed just now. Try again.");
      running = true; step = "looking"; percent = 0; had = now = error = detail = null;
    }
    new Thread(() => { try { Run(apk, test); } catch (Exception e) { lock (gate) { error = error ?? "start"; detail = e.Message; } } finally { lock (gate) running = false; } }).Start(); // not a background thread: closing the window does not cut an installation short
  }
  static void Run(byte[] apk, string[] test) {
    string dir = Path.Combine(Path.GetTempPath(), "AlderStudio-" + Guid.NewGuid().ToString("N"));
    try {
      using (ZipArchive z = new ZipArchive(new MemoryStream(Resource("installer.zip")))) z.ExtractToDirectory(dir);
      string file = Path.Combine(dir, "camera.apk"); File.WriteAllBytes(file, apk);
      ProcessStartInfo i = new ProcessStartInfo(Path.Combine(dir, "python.exe"), "-B \"" + (test != null ? test[0] : Path.Combine(dir, "install.py")) + "\" \"" + file + "\" " + Package) { UseShellExecute = false, CreateNoWindow = true, RedirectStandardOutput = true, RedirectStandardError = true, WorkingDirectory = dir };
      if (test != null) { i.EnvironmentVariables["ALDER_INSTALLER"] = dir; foreach (string s in test.Skip(1)) i.EnvironmentVariables[s.Split('=')[0]] = s.Split('=')[1]; }
      StringBuilder trouble = new StringBuilder(); bool ended = false;
      using (Process p = new Process { StartInfo = i }) {
        p.ErrorDataReceived += (o, e) => { if (e.Data != null && trouble.Length < 4000) trouble.AppendLine(e.Data); };
        p.Start(); p.BeginErrorReadLine();
        for (string line; (line = p.StandardOutput.ReadLine()) != null;) lock (gate) {
          Match m = Regex.Match(line, "\\A\\{\"(\\w+)\": (?:\"((?:[^\"\\\\]|\\\\.)*)\"|(\\d+))(?:, \"\\w+\": \"((?:[^\"\\\\]|\\\\.)*)\")?\\}\\z"); if (!m.Success) continue;
          string value = m.Groups[2].Value;
          switch (m.Groups[1].Value) {
            case "step": step = value; break;
            case "percent": percent = Math.Min(100, int.Parse(m.Groups[3].Value)); break;
            case "had": had = value; break;
            case "done": now = value; step = "done"; percent = 100; ended = true; break;
            case "error": error = value; detail = m.Groups[4].Value; ended = true; break;
          }
        }
        p.WaitForExit();
      }
      if (!ended) lock (gate) { error = "start"; detail = trouble.ToString(); }
      if (error != null) try { File.WriteAllText(Path.Combine(Launcher.Home, "last install problem.txt"), DateTime.Now.ToString("yyyy-MM-dd HH:mm") + "\r\n" + error + " after step " + step + ", " + percent + "%\r\n" + detail + "\r\n" + trouble); } catch { }
    } finally { for (int n = 0; n < 10 && Directory.Exists(dir); n++) try { Directory.Delete(dir, true); } catch { Thread.Sleep(300); } }
  }
}
