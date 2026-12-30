// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// The standalone app: serves the page to its own window and writes looks to the SD card.
// The window is the Edge engine that is part of Windows, with a separate profile: no tabs, no address bar, no link to
// the user's browsing. The server only answers this PC, and only requests that know this run's random address.
using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.Linq;
using System.Net;
using System.Net.Sockets;
using System.Reflection;
using System.Security.Cryptography;
using System.Text;
using System.Text.RegularExpressions;
using System.Threading;
using System.Windows.Forms;
[assembly: AssemblyTitle("Umbra Studio")]
[assembly: AssemblyProduct("Umbra Studio")]
[assembly: AssemblyVersion("1.0.0.0")]
static class Launcher {
  const string Name = "Umbra Studio";
  static string testFolder, chosen, secret, home = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.MyDocuments), "Alder Studio");
  static int port, windows;
  static bool testing;
  static DateTime lastSeen;
  static readonly object gate = new object();
  [System.Runtime.InteropServices.DllImport("user32.dll", CharSet = System.Runtime.InteropServices.CharSet.Unicode)] static extern IntPtr FindWindow(string kind, string title);
  [System.Runtime.InteropServices.DllImport("user32.dll")] static extern bool SetForegroundWindow(IntPtr window);
  [System.Runtime.InteropServices.DllImport("user32.dll")] static extern bool IsIconic(IntPtr window);
  [System.Runtime.InteropServices.DllImport("user32.dll")] static extern bool ShowWindow(IntPtr window, int how);

  [STAThread] static int Main(string[] args) {
    try {
      string extra = "";
      foreach (string a in args) if (a.StartsWith("--test-folder=")) testFolder = a.Substring(14); else if (a.StartsWith("--test-library=")) { home = a.Substring(15); testing = true; } else extra += " " + a; // all only used by the tests
      // Only one copy runs at a time, because two would write to the same library and card.
      bool first; Mutex one = new Mutex(true, "AlderStudio" + (testing ? Process.GetCurrentProcess().Id.ToString() : ""), out first);
      if (!first) { IntPtr w = FindWindow(null, Name); if (IsIconic(w)) ShowWindow(w, 9); SetForegroundWindow(w); return 0; }
      GC.KeepAlive(one);
      byte[] r = new byte[16]; using (RandomNumberGenerator g = RandomNumberGenerator.Create()) g.GetBytes(r);
      secret = string.Concat(r.Select(b => b.ToString("x2")));
      TcpListener probe = new TcpListener(IPAddress.Loopback, 0); probe.Start(); port = ((IPEndPoint)probe.LocalEndpoint).Port; probe.Stop();
      HttpListener server = new HttpListener(); server.Prefixes.Add("http://localhost:" + port + "/" + secret + "/"); server.Start();
      Thread t = new Thread(() => { while (true) { HttpListenerContext c = server.GetContext(); ThreadPool.QueueUserWorkItem(_ => Answer(c)); } }) { IsBackground = true };
      t.Start();
      OpenWindow(extra);
      lastSeen = DateTime.UtcNow.AddSeconds(30); // time to start up
      while (true) { Thread.Sleep(500); lock (gate) if (windows == 0 && !Installer.Running && DateTime.UtcNow > lastSeen.AddSeconds(5)) { one.ReleaseMutex(); return 0; } }
    } catch (Exception e) { MessageBox.Show(e.Message, Name, MessageBoxButtons.OK, MessageBoxIcon.Error); return 1; }
  }
  static void OpenWindow(string extra) {
    string edge = new[] { Environment.GetEnvironmentVariable("ProgramFiles(x86)"), Environment.GetEnvironmentVariable("ProgramFiles"), Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData) }
      .Select(p => Path.Combine(p ?? "", @"Microsoft\Edge\Application\msedge.exe")).FirstOrDefault(File.Exists);
    if (edge == null) throw new Exception("Microsoft Edge was not found. Windows normally includes it.");
    string profile = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "AlderStudio", "window");
    if (testing) profile = Path.Combine(home, "window"); // never shares a window with the real app
    Process.Start(new ProcessStartInfo(edge, "--app=http://localhost:" + port + "/" + secret + "/index.html --user-data-dir=\"" + profile + "\" --no-first-run --no-default-browser-check --disable-sync --disable-extensions --window-size=1440,900" + extra) { UseShellExecute = false });
  }

  static readonly string[] Calls = { "looks", "look", "remove", "settings", "photo", "sample", "drives", "cards", "folder", "open", "save", "eject", "back", "app", "camera", "install", "licences" };
  static string Do(string what, HttpListenerRequest q) {
    if (what == "drives") return Drives();
    if (what == "cards") return Cards();
    if (what == "folder") return Choose();
    if (what == "open") return Open();
    if (what == "save") lock (cardGate) return Save(q);
    if (what == "eject") lock (cardGate) return EjectCard(q);
    if (what == "back") { lock (gone) gone.RemoveAll(o => o.Drive.Root == q.QueryString["root"]); return "true"; }
    if (what == "app") return Installer.State(testing ? home : null);
    if (what == "camera") return Find();
    if (what == "licences") return Installer.Licences();
    if (what == "install") lock (cardGate) return Install(q);
    lock (libraryGate) return Library(what, q);
  }
  static readonly object cardGate = new object(), libraryGate = new object();

  // ---- The library: Documents\Alder Studio, one .look.json file per look ----
  static string Library(string what, HttpListenerRequest q) {
    string looks = Path.Combine(home, "Looks"), settings = Path.Combine(home, "settings.json"), photo = Path.Combine(home, what == "sample" ? "camera-picture.jpg" : "preview.jpg");
    if (what == "looks") {
      bool fresh = !Directory.Exists(looks); Directory.CreateDirectory(looks);
      return "{\"fresh\":" + (fresh ? "true" : "false") + ",\"folder\":" + Text(looks) + ",\"looks\":[" + string.Join(",", Directory.GetFiles(looks, "*.look.json").Select(f => "{\"id\":" + Text(Path.GetFileName(f).Substring(0, Path.GetFileName(f).Length - 10)) + ",\"text\":" + Text(File.ReadAllText(f)) + "}")) + "]}";
    }
    if (what == "settings" || what == "photo" || what == "sample") {
      string file = what == "settings" ? settings : photo;
      if (q.HttpMethod == "POST") { Directory.CreateDirectory(home); Write(file, Body(q, what == "photo" ? 80000000 : 8000000)); return "true"; }
      if (!File.Exists(file)) return "null";
      return Text(what == "settings" ? File.ReadAllText(file) : Convert.ToBase64String(File.ReadAllBytes(file)));
    }
    string id = q.QueryString["id"];
    if (q.HttpMethod != "POST" || id == null || !Regex.IsMatch(id, @"\A[a-z0-9][a-z0-9-]{0,40}\z")) throw new Exception("That look has a file name the library cannot use.");
    string path = Path.Combine(looks, id + ".look.json");
    if (what == "look") { Directory.CreateDirectory(looks); Write(path, Body(q, 8000000)); return "true"; }
    // Deleted looks move to a folder of their own, so they can always be found again.
    string bin = Path.Combine(home, "Deleted looks"); Directory.CreateDirectory(bin);
    if (File.Exists(path)) File.Move(path, Path.Combine(bin, id + " " + DateTime.Now.ToString("yyyy-MM-dd HH.mm.ss.fff") + ".look.json"));
    return "true";
  }
  static byte[] Body(HttpListenerRequest q, int most) {
    MemoryStream m = new MemoryStream(); byte[] part = new byte[65536]; int n;
    while ((n = q.InputStream.Read(part, 0, part.Length)) > 0) { m.Write(part, 0, n); if (m.Length > most) throw new Exception("That file is too large."); }
    if (q.ContentLength64 >= 0 && m.Length != q.ContentLength64) throw new Exception("The file did not arrive whole.");
    return m.ToArray();
  }
  /** Writes next to the old file and swaps, so a crash leaves either the old one or the new one. */
  static void Write(string file, byte[] data) {
    string temp = file + ".tmp";
    using (FileStream f = new FileStream(temp, FileMode.Create, FileAccess.Write, FileShare.None)) { f.Write(data, 0, data.Length); f.Flush(true); }
    if (File.Exists(file)) File.Replace(temp, file, null); else File.Move(temp, file);
  }

  static void Answer(HttpListenerContext c) {
    try {
      string what = c.Request.Url.AbsolutePath.Substring(secret.Length + 2);
      if (c.Request.UserHostName != "localhost:" + port) { c.Response.StatusCode = 403; c.Response.Close(); return; }
      c.Response.Headers["Cache-Control"] = "no-store";
      if (what == "alive") { Alive(c); return; }
      if (Calls.Contains(what)) {
        // Another web page cannot add this header, so it cannot make the browser write files.
        if (c.Request.Headers["X-Alder"] != "1") { c.Response.StatusCode = 403; c.Response.Close(); return; }
        string answer;
        try { answer = Do(what, c.Request); }
        catch (Exception e) { c.Response.StatusCode = 400; answer = Text(e.Message); }
        Send(c, Encoding.UTF8.GetBytes(answer), "application/json"); return;
      }
      using (Stream s = Assembly.GetExecutingAssembly().GetManifestResourceStream("app." + what)) {
        if (s == null) { c.Response.StatusCode = 404; c.Response.Close(); return; }
        MemoryStream m = new MemoryStream(); s.CopyTo(m);
        Send(c, m.ToArray(), (what.EndsWith(".js") ? "text/javascript" : what.EndsWith(".css") ? "text/css" : what.EndsWith(".yuv") ? "application/octet-stream" : "text/html") + "; charset=utf-8");
      }
    } catch { try { c.Response.Abort(); } catch { } }
  }
  static void Send(HttpListenerContext c, byte[] data, string type) { c.Response.ContentType = type; c.Response.ContentLength64 = data.Length; c.Response.OutputStream.Write(data, 0, data.Length); c.Response.Close(); }
  /** Stays open as long as the window does, so the program can end with it. */
  static void Alive(HttpListenerContext c) {
    lock (gate) windows++;
    try { c.Response.SendChunked = true; while (true) { c.Response.OutputStream.WriteByte(46); c.Response.OutputStream.Flush(); Thread.Sleep(1500); } }
    catch { } finally { lock (gate) { windows--; lastSeen = DateTime.UtcNow; } }
  }

  public static string Home { get { return home; } }
  public static string Text(string s) { StringBuilder b = new StringBuilder("\""); foreach (char ch in s) if (ch == '"' || ch == '\\') b.Append('\\').Append(ch); else if (ch < 32) b.Append("\\u" + ((int)ch).ToString("x4")); else b.Append(ch); return b.Append('"').ToString(); }
  // ---- The camera card ----
  static List<string> Roots() {
    // A test run never sees real cards.
    List<string> l = testFolder != null ? (Directory.Exists(testFolder) ? new List<string> { testFolder } : new List<string>()) : DriveInfo.GetDrives().Where(d => d.DriveType == DriveType.Removable && d.IsReady).Select(d => d.RootDirectory.FullName).ToList();
    if (chosen != null && !l.Contains(chosen) && Directory.Exists(chosen)) l.Add(chosen);
    // An ejected camera stays out until it was really gone, also when Windows shows it again by itself.
    lock (gone) { gone.RemoveAll(o => DateTime.UtcNow > o.At.AddSeconds(testing ? 1 : 5) && !Plugged(o.Drive)); return l.Where(r => !gone.Any(o => o.Drive.Root == r)).ToList(); }
  }
  class Gone { public Eject.Drive Drive; public DateTime At; }
  static readonly List<Gone> gone = new List<Gone>();
  static bool Plugged(Eject.Drive d) { try { return testFolder != null ? Directory.Exists(d.Root) : Eject.Plugged(d); } catch { return false; } }
  static bool Paused() { string hold = Path.Combine(home, "card-in-use.txt"); return File.Exists(hold) && DateTime.UtcNow - File.GetLastWriteTimeUtc(hold) < TimeSpan.FromMinutes(10); }
  static Camera.Found Seen() { string state = Path.Combine(home, "test-state.txt"); return testing || testFolder != null ? Camera.Pretend(testFolder ?? "", File.Exists(state) ? File.ReadAllText(state) : testFolder == null ? "none" : "ok") : Camera.Look(); }
  /** Which camera is connected, and where looks can go before the camera app is installed. */
  static string Find() {
    Camera.Found f = Seen();
    return "{\"state\":" + Text(f.State) + ",\"model\":" + Text(f.Name) + ",\"cards\":[" + string.Join(",", f.Cards.Select(c => "{\"path\":" + Text(c.Root) + ",\"label\":" + Text(c.Label) + ",\"free\":" + c.Free + "}")) + "]}";
  }
  /** Installs the camera app. The camera must be free first, because it leaves its card mode for this. */
  static string Install(HttpListenerRequest q) {
    if (q.HttpMethod != "POST") throw new Exception("Press Install to start.");
    if (Paused()) throw new Exception("Another umbraLUT program is using the card. Install when it is done.");
    Environment.CurrentDirectory = Path.GetPathRoot(Environment.SystemDirectory);
    // Everything must be on the card, and Windows must have let go of it, before the camera takes it back.
    foreach (string root in Seen().Roots) if (testFolder != null ? Eject.Users(root).Length > 0 : !Eject.Release(root)) {
      InUse(Eject.Users(root), "camera", "install"); throw new Exception("Another program still uses the camera’s card. Close windows that show its photos or folders, then install again.");
    }
    string plan = Path.Combine(home, "test-camera.txt");
    if (testing && !File.Exists(plan)) throw new Exception("A test needs a pretend camera."); // never the real one
    Installer.Start(testing ? home : null, testing ? File.ReadAllLines(plan) : null); return "true";
  }
  static void InUse(string[] who, string thing, string then) {
    if (who.Length > 0) throw new Exception(string.Join(" and ", who) + (who.Length > 1 ? " still use the " : " still uses the ") + thing + ". Close " + (who.Length > 1 ? "them" : "it") + ", then " + then + " again.");
  }
  static string EjectCard(HttpListenerRequest q) {
    if (Installer.Running) throw new Exception("The camera app is being installed. Eject the camera when that is done.");
    string root = q.QueryString["root"];
    if (q.HttpMethod != "POST" || !Roots().Contains(root) || root == chosen && root != testFolder && root.Length != 3) throw new Exception("The camera is no longer connected.");
    if (Paused()) throw new Exception("Another umbraLUT program is using the card. Eject the camera when it is done.");
    // A test run only pretends: a file that is open counts as in use.
    Eject.Drive d = testFolder != null ? new Eject.Drive { Root = root, Camera = true } : Eject.Find(root);
    if (d == null) throw new Exception("Umbra Studio could not tell for certain which device this is, so nothing was ejected. Use Safely Remove Hardware in Windows.");
    Environment.CurrentDirectory = Path.GetPathRoot(Environment.SystemDirectory); // a file window can leave this program inside a folder of the card
    if (!(testFolder != null ? Eject.Users(root).Length == 0 : Eject.Go(d))) {
      string thing = d.Camera ? "camera" : "card"; InUse(Eject.Users(root), thing, "eject");
      throw new Exception("Another program still uses the " + thing + ". Close windows that show its photos or folders, then eject again.");
    }
    lock (gone) gone.Add(new Gone { Drive = d, At = DateTime.UtcNow });
    if (chosen == root) chosen = null;
    return "true";
  }
  /** Quick check, made every few seconds. Another program can pause syncing with a file named card-in-use.txt. */
  static string Drives() {
    List<string> roots = Roots(); string[] back; lock (gone) back = gone.Select(o => "{\"path\":" + Text(o.Drive.Root) + ",\"back\":" + (Directory.Exists(o.Drive.Root) ? "true" : "false") + "}").ToArray();
    return "{\"paused\":" + (Paused() ? "true" : "false") + ",\"ejected\":[" + string.Join(",", back) + "],\"roots\":[" + string.Join(",", roots.Select(Text)) + "]}";
  }
  static string Target(string root) { return Path.GetFileName(root.TrimEnd('\\')).ToUpperInvariant() == "ALDER" ? root : Path.Combine(root, "ALDER"); }
  static readonly Regex LookName = new Regex(@"\A(?!P\d\d\.)[A-Z0-9]{1,8}\.(ALT|ALD|ALR)\z");
  // The pictures for the camera's look menu are in ALDER\\SAMPLE. Each is named after the checksum of its look.
  static readonly Regex SampleName = new Regex(@"\A([0-9A-F]{8}|BEFORE)\.SMP\z");
  /** Which plain picture and which look a menu picture belongs to. Empty for a damaged or foreign file. */
  static string DescribeSample(string file) {
    try {
      using (FileStream f = File.OpenRead(file)) {
        byte[] h = new byte[32];
        if (f.Read(h, 0, 32) == 32 && Encoding.ASCII.GetString(h, 0, 4) == "SMP1" && f.Length == 32L + BitConverter.ToUInt32(h, 20)) return BitConverter.ToUInt32(h, 8).ToString("x8") + BitConverter.ToUInt32(h, 12).ToString("x8");
      }
    } catch { }
    return "";
  }
  /** The checksum stored inside a look file, and its readable name. Damaged or foreign files give an empty checksum. */
  static string Describe(string file) {
    string sum = "", name = "";
    try {
      using (FileStream f = File.OpenRead(file)) {
        if (file.EndsWith(".ALT", StringComparison.OrdinalIgnoreCase)) {
          byte[] h = new byte[64];
          if ((f.Length == 1048640 || f.Length == 8388672 || f.Length == 2317894) && f.Read(h, 0, 64) == 64 && h[0] == 65 && h[1] == 76 && h[2] == 84) { sum = BitConverter.ToUInt32(h, 12).ToString("x8"); name = Encoding.UTF8.GetString(h, 16, 32).TrimEnd('\0'); }
        } else if (file.EndsWith(".ALR", StringComparison.OrdinalIgnoreCase)) {
          // Finished RAW tables: the checksum of the header, which holds the one of every table.
          byte[] h = new byte[12];
          if (f.Read(h, 0, 12) == 12 && Encoding.ASCII.GetString(h, 0, 4) == "ALR1" && f.Length == 4096L + h[6] * 2097152L) sum = BitConverter.ToUInt32(h, 8).ToString("x8");
        } else if (f.Length == 2074) { byte[] t = new byte[4]; f.Seek(-4, SeekOrigin.End); if (f.Read(t, 0, 4) == 4) sum = string.Concat(t.Select(b => b.ToString("x2"))); }
      }
    } catch { }
    return "{\"sum\":" + Text(sum == "" ? "?" : sum) + ",\"name\":" + Text(name) + "}";
  }
  /** Whether the camera app on this card reads 128-step looks. It says so in ALDER\APP.TXT, for example "Alder 0.9 steps 64 128". */
  static bool Fine(string dir) { return Reads(dir, @"\bsteps\b.*\b128\b"); }
  /** "look 2" in the same line: it reads the new look files, "look 3": also finished RAW tables, "film 1": grain and halation, see docs/LOOK-FILE.md. */
  static bool Reads(string dir, string what) {
    try { string f = Path.Combine(dir, "APP.TXT"); return File.Exists(f) && new FileInfo(f).Length < 200 && Regex.IsMatch(File.ReadAllText(f), what); } catch { return false; }
  }
  /** The version the camera app wrote there when it was last opened, or nothing. */
  static string AppVersion(string dir) {
    try { string f = Path.Combine(dir, "APP.TXT"); if (File.Exists(f) && new FileInfo(f).Length < 200) return Regex.Match(File.ReadAllText(f), @"\A[A-Za-z][A-Za-z ]* (\d+(\.\d+)+)\b").Groups[1].Value; } catch { } return "";
  }
  static bool IsCamera(string root) { try { Eject.Drive d = Eject.Find(root); return d != null && d.Camera; } catch { return false; } }
  static string Cards() {
    lock (cardGate) return "[" + string.Join(",", Roots().Select(r => {
      string label = r, dir = Target(r); try { if (r.Length == 3) { string v = new DriveInfo(r).VolumeLabel; label = v != "" ? v + " (" + r.Substring(0, 2) + ")" : "Card " + r.Substring(0, 2); } } catch { }
      // The camera's own card has photos and at least one Alder folder. A plain USB stick has neither.
      bool camera = r != chosen && Directory.Exists(Path.Combine(r, "DCIM")) && (Directory.Exists(Path.Combine(r, "ALDER")) || Directory.Exists(Path.Combine(r, "A7PROBE")));
      string[] files = Directory.Exists(dir) ? Directory.GetFiles(dir).Where(f => LookName.IsMatch(Path.GetFileName(f).ToUpperInvariant())).ToArray() : new string[0];
      string menu = Path.Combine(dir, "SAMPLE"); string[] samples = Directory.Exists(menu) ? Directory.GetFiles(menu).Where(f => SampleName.IsMatch(Path.GetFileName(f).ToUpperInvariant())).ToArray() : new string[0];
      return "{\"path\":" + Text(r) + ",\"label\":" + Text(label) + ",\"camera\":" + (camera ? "true" : "false") + ",\"sony\":" + (r != chosen && Directory.Exists(Path.Combine(r, "DCIM")) && IsCamera(r) ? "true" : "false") + ",\"reader\":" + (camera && testFolder == null && !IsCamera(r) ? "true" : "false") + ",\"app\":" + Text(AppVersion(dir)) + ",\"fine\":" + (Fine(dir) ? "true" : "false") + ",\"blue\":" + (Reads(dir, @"\blook [23]\b") ? "true" : "false") + ",\"raw\":" + (Reads(dir, @"\blook 3\b") ? "true" : "false") + ",\"film\":" + (Reads(dir, @"\bfilm 1\b") ? "true" : "false") + ",\"files\":{" + string.Join(",", files.Select(f => Text(Path.GetFileName(f).ToUpperInvariant()) + ":" + Describe(f))) + "},\"samples\":{" + string.Join(",", samples.Select(f => Text(Path.GetFileName(f).ToUpperInvariant()) + ":" + Text(DescribeSample(f)))) + "}}";
    })) + "]";
  }
  /** Asks for look files. The .ALT files next to a picked .ALD come along, marked near, so the page can use the full look. */
  static string Open() {
    string[] picked = null;
    if (testing) { string list = Path.Combine(home, "test-open.txt"); if (File.Exists(list)) picked = File.ReadAllLines(list); }
    else {
      Thread t = new Thread(() => {
        using (Form top = new Form { TopMost = true, ShowInTaskbar = false, Opacity = 0, StartPosition = FormStartPosition.CenterScreen }) using (OpenFileDialog d = new OpenFileDialog { Title = "Import looks", Multiselect = true, RestoreDirectory = true, Filter = "Looks and LUTs|*.cube;*.3dl;*.look;*.csp;*.spi1d;*.spi3d;*.vlt;*.m3d;*.mga;*.dat;*.cub;*.clf;*.ctf;*.cdl;*.cc;*.ccc;*.lut;*.txt;*.xmp;*.lrtemplate;*.dcp;*.dng;*.png;*.tif;*.tiff;*.alt;*.ald;*.json|All files|*.*" }) {
          top.Show(); if (d.ShowDialog(top) == DialogResult.OK) picked = d.FileNames;
        }
      });
      t.SetApartmentState(ApartmentState.STA); t.Start(); t.Join();
    }
    if (picked == null) return "null";
    HashSet<string> mine = new HashSet<string>(picked, StringComparer.OrdinalIgnoreCase);
    List<string> near = picked.Where(f => f.EndsWith(".ald", StringComparison.OrdinalIgnoreCase)).Select(Path.GetDirectoryName).Distinct(StringComparer.OrdinalIgnoreCase)
      .SelectMany(d => Directory.GetFiles(d, "*.alt")).Where(f => !mine.Contains(f) && (new FileInfo(f).Length == 1048640 || new FileInfo(f).Length == 8388672 || new FileInfo(f).Length == 2317894)).Take(40).ToList();
    return "[" + string.Join(",", picked.Concat(near).Select(f => { if (new FileInfo(f).Length > 40000000) throw new Exception(Path.GetFileName(f) + " is too large to be a look."); return "{\"name\":" + Text(Path.GetFileName(f)) + ",\"near\":" + (mine.Contains(f) ? "false" : "true") + ",\"data\":\"" + Convert.ToBase64String(File.ReadAllBytes(f)) + "\"}"; })) + "]";
  }
  static string Choose() {
    string path = null;
    Thread t = new Thread(() => {
      using (Form top = new Form { TopMost = true, ShowInTaskbar = false, Opacity = 0, StartPosition = FormStartPosition.CenterScreen }) using (FolderBrowserDialog d = new FolderBrowserDialog { Description = "Choose the SD card or a folder. The look goes into a folder named ALDER inside it." }) {
        top.Show(); if (d.ShowDialog(top) == DialogResult.OK) path = d.SelectedPath;
      }
    });
    t.SetApartmentState(ApartmentState.STA); t.Start(); t.Join();
    if (path != null) chosen = path;
    return path == null ? "null" : Text(path);
  }
  /** Writes one file. fresh=1: only when there is none with that name. */
  static string Save(HttpListenerRequest q) {
    string root = q.QueryString["root"], name = q.QueryString["name"];
    if (q.HttpMethod != "POST" || !Roots().Contains(root)) throw new Exception("The card is no longer there. Insert it again.");
    if (Installer.Running) throw new Exception("The camera app is being installed.");
    bool sample = q.QueryString["sample"] == "1";
    if (name == null || !(sample ? SampleName : LookName).IsMatch(name)) throw new Exception("That file name cannot be used on the camera.");
    byte[] data = Body(q, 140000000); string dir = sample ? Path.Combine(Target(root), "SAMPLE") : Target(root);
    if (data.Length == 0) { File.Delete(Path.Combine(dir, name)); return "true"; } // removes this one file
    Camera.Put(dir, name, data, q.QueryString["fresh"] == "1");
    return "true";
  }
}
