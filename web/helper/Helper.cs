// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// umbraLUT-Installer.exe: puts the starter looks and the camera app on the camera without Umbra Studio, and can eject the camera.
// One portable file. The work is done by Installer.cs, Camera.cs and Eject.cs of the desktop program, unchanged, and by Starter.cs. They unpack into the temporary
// folder and delete that again, so nothing stays on the computer but this file. It needs no administrator rights. It uses the internet only to fetch
// the starter looks, when the card has none. Without them it still installs the app.
using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.Linq;
using System.Reflection;
using System.Text;
using System.Threading;
using System.Web.Script.Serialization;
using System.Windows.Forms;
[assembly: AssemblyTitle("umbraLUT Installer")]
[assembly: AssemblyProduct("umbraLUT Installer")]
[assembly: AssemblyDescription("Installs the umbraLUT camera app on a Sony camera")]
[assembly: AssemblyVersion("1.0.0.0")]
/** What Installer.cs uses from the desktop program. Home does not exist, so no problem file is written: the window shows it instead. */
static class Launcher {
  static readonly string none = Path.Combine(Path.GetTempPath(), "AlderInstaller-" + Guid.NewGuid().ToString("N"));
  public static string Home { get { return none; } }
  public static string Text(string s) { StringBuilder b = new StringBuilder("\""); foreach (char ch in s) if (ch == '"' || ch == '\\') b.Append('\\').Append(ch); else if (ch < 32) b.Append("\\u" + ((int)ch).ToString("x4")); else b.Append(ch); return b.Append('"').ToString(); }
}
class Helper : Form {
  // The same texts as "problems" in app.js.
  static readonly Dictionary<string, string> Problems = new Dictionary<string, string> {
    { "none", "No camera found. Connect it by USB and switch it on. In Sony’s menu, USB Connection should be Mass Storage." },
    { "several", "More than one Sony camera is connected. Leave only the one that should get the app." },
    { "busy", "The camera is connected but does not answer. Close other programs that use it, then try again." },
    { "unknown", "The camera did not say which model it is. Unplug it, switch it off and on, connect it and try again." },
    { "unsupported", "This camera does not accept apps." },
    { "switch", "The camera did not come back in install mode. Unplug it, switch it off and on, connect it and try again." },
    { "lost", "The connection to the camera broke off. Check the cable, switch the camera off and on, then try again." },
    { "silent", "The camera stopped answering. Unplug it, take its battery out for ten seconds, then connect it and try again." },
    { "refused", "The camera did not accept the app. Switch it off and on, then try again." },
    { "start", "The installer could not start on this PC." }, { "other", "The installation stopped." }
  };
  // The same texts as "blocked" in app.js.
  static readonly Dictionary<string, string> Blocked = new Dictionary<string, string> {
    { "mode", "Sony a7 found, but its card does not show up as a drive. On the camera, open Menu, Setup, USB Connection and choose Mass Storage. Then try again." },
    { "nocard", "Sony a7 found, but there is no card in it. Put one in, then try again." },
    { "unused", "Sony a7 found, but its card has no photo folder yet. Unplug the camera, take one photo, connect it and try again." },
    { "locked", "Sony a7 found, but its card is locked. Take it out, slide the small switch on its side up, put it back and try again." }
  };
  static string Other(string name) { return "This is a Sony " + name + ". umbraLUT is made only for the first Sony a7 (ILCE-7), so nothing was changed."; }
  static readonly Color Back = Color.FromArgb(43, 43, 43), Control_ = Color.FromArgb(61, 61, 61), Light = Color.FromArgb(239, 239, 239), Quiet = Color.FromArgb(188, 188, 188);
  readonly Label title = new Label(), text = new Label(), message = new Label(); readonly Label[] steps = new Label[3]; readonly Panel bar = new Panel(), fill = new Panel();
  readonly Button go = new Button(), eject = new Button(), close = new Button(), skip = new Button(); readonly LinkLabel more = new LinkLabel(), licences = new LinkLabel();
  readonly System.Windows.Forms.Timer timer = new System.Windows.Forms.Timer { Interval = 200 };
  readonly string app, version; string phase = "ready", details = ""; bool working, without; string missing = ""; int count, looksDone;
  static readonly string[] StepText = { "Copy the looks to its card", "Switch the camera to install mode", "Install the app" };

  static Dictionary<string, object> State() { return new JavaScriptSerializer().Deserialize<Dictionary<string, object>>(Installer.State("")); } // "" : only the app inside this file
  static string Of(Dictionary<string, object> s, string k) { object v; return s.TryGetValue(k, out v) && v != null ? v.ToString() : ""; }
  Helper() {
    Dictionary<string, object> s = State(); app = Of(s, "name"); version = Of(s, "version");
    AutoScaleMode = AutoScaleMode.Dpi; AutoScaleDimensions = new SizeF(96, 96);
    Text = "umbraLUT Installer"; ClientSize = new Size(500, 500); FormBorderStyle = FormBorderStyle.FixedSingle; MaximizeBox = false; StartPosition = FormStartPosition.CenterScreen; BackColor = Back; ForeColor = Light; Font = new Font("Segoe UI", 10); Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath);
    Put(title, 24, 20, 452, 34); title.Font = new Font("Segoe UI Semibold", 15); Put(text, 24, 58, 452, 84); text.ForeColor = Quiet;
    for (int i = 0; i < 3; i++) Put(steps[i] = new Label(), 24, 150 + 26 * i, 452, 24);
    bar.SetBounds(24, 236, 452, 6); bar.BackColor = Color.FromArgb(29, 29, 29); fill.SetBounds(0, 0, 0, 6); fill.BackColor = Light; bar.Controls.Add(fill); Controls.Add(bar);
    Put(message, 24, 252, 452, 116); Link(more, "Show details", 24, 380); Button(skip, 24, 376, 220); skip.Text = "Install without the looks"; skip.Click += (o, e) => Start(true); more.LinkClicked += (o, e) => Show("Details", details);
    Link(licences, "Licences: installs with Sony-PMCA-RE by ma1co", 24, 468); licences.LinkClicked += (o, e) => Show("Licences", new JavaScriptSerializer().Deserialize<string>(Installer.Licences()));
    Button(close, 372, 422, 104); Button(go, 262, 422, 104); go.BackColor = Light; go.ForeColor = Back; go.FlatAppearance.MouseOverBackColor = Color.White; Button(eject, 24, 422, 150);
    go.Click += (o, e) => { if (phase == "done") CopyAfter(); else Start(false); }; eject.Click += (o, e) => EjectCamera(); close.Click += (o, e) => Close(); eject.Text = "Eject camera"; close.Text = "Close";
    timer.Tick += (o, e) => Watch(); FormClosing += (o, e) => { if (working) { e.Cancel = true; message.Text = "Please wait. Closing now could leave the camera in the middle of the installation."; } };
    Draw(null, "");
  }
  void Put(Label l, int x, int y, int w, int h) { l.SetBounds(x, y, w, h); l.UseMnemonic = false; Controls.Add(l); }
  void Link(LinkLabel l, string t, int x, int y) { l.Text = t; l.AutoSize = true; l.Location = new Point(x, y); l.LinkColor = l.ActiveLinkColor = l.VisitedLinkColor = Quiet; l.Font = new Font("Segoe UI", 9); Controls.Add(l); }
  void Button(Button b, int x, int y, int w) { b.SetBounds(x, y, w, 34); b.FlatStyle = FlatStyle.Flat; b.FlatAppearance.BorderSize = 0; b.BackColor = Control_; b.ForeColor = Light; Controls.Add(b); }
  void Show(string name, string what) {
    using (Form f = new Form { Text = name, ClientSize = new Size(600, 440), StartPosition = FormStartPosition.CenterParent, MinimizeBox = false, MaximizeBox = false, ShowInTaskbar = false }) {
      f.Controls.Add(new TextBox { Multiline = true, ReadOnly = true, ScrollBars = ScrollBars.Vertical, Dock = DockStyle.Fill, Font = new Font("Consolas", 9), Text = what.Replace("\r", "").Replace("\n", "\r\n") }); f.Shown += (o, e) => ((TextBox)f.Controls[0]).Select(0, 0); f.ShowDialog(this);
    }
  }
  /** What the camera's own list of apps calls it: Alder up to version 0.16, Umbra after it. */
  string Title { get { return new Version(version) <= new Version(0, 16) ? "Alder" : "Umbra"; } }
  /** phase: ready, busy, done or failed */
  void Draw(Dictionary<string, object> s, string note) {
    string step = s == null ? "" : Of(s, "step"); int at = step == "looking" || step == "switching" ? 1 : step == "copying" ? 2 : step == "done" ? 3 : 0;
    title.Text = phase == "done" ? app + " " + version + " is installed" : "Install " + app + " " + version + " on the camera";
    text.Text = phase == "done" ? "The camera lists it as " + Title + ". One last step: unplug the camera and take its battery out for a few seconds. This frees up memory. Without it, some features, such as RAW-LUT, may not work at first.\n" + (without ? "Keep this file until the looks are on the card." : "You can delete this file now. If you came from the web version of Umbra Studio, go back to it.")
      : phase == "busy" ? "Leave the camera connected and switched on until this is done." : "Connect the camera by USB and switch it on, with a well charged battery. If its card has no looks yet, the starter looks are downloaded and go onto it first. Then the app is installed. Your looks and photos stay as they are.";
    for (int i = 0; i < 3; i++) { bool left = i == 0 && without && at > 0, done = !left && (phase != "ready" && i < at || phase == "done"), now = phase != "ready" && i == at && !done; steps[i].Text = (done ? "✓  " : now ? phase == "failed" ? "!  " : "›  " : "·  ") + StepText[i] + (left ? ", later" : ""); steps[i].ForeColor = done || now ? Light : Quiet; }
    int percent = phase == "ready" ? 0 : s == null ? looksDone : int.Parse(Of(s, "percent")); fill.Width = bar.Width * percent / 100;
    message.Text = note; more.Visible = phase == "failed" && details != "";
    skip.Visible = false; go.Visible = phase != "done" || without; go.Enabled = close.Enabled = eject.Enabled = !working; go.Text = phase == "done" ? "Copy looks" : phase == "failed" ? "Try again" : "Install";
  }
  static string InUse(List<string> roots) { string[] who = roots.SelectMany(r => Eject.Users(r)).Distinct().ToArray(); return who.Length == 0 ? "" : string.Join(" and ", who) + (who.Length > 1 ? " still use the camera. Close them" : " still uses the camera. Close it") + ", then try again."; }
  /** Slow questions to Windows run beside the window. */
  void Later(Func<string> work, Action<string> then) { new Thread(() => { string r; try { r = work(); } catch (Exception e) { r = e.Message; } try { BeginInvoke((Action)(() => then(r))); } catch { } }) { IsBackground = true }.Start(); }
  /** The only place that looks for a camera. A test gets a folder instead and never reaches a real one. */
  static Camera.Found Seen() {
#if TEST
    return Camera.Pretend(Environment.GetEnvironmentVariable("ALDER_CARD"), Environment.GetEnvironmentVariable("ALDER_STATE"));
#else
    return Camera.Look();
#endif
  }
  void Fail(string why, bool skippable) { working = false; phase = "failed"; Draw(null, why); skip.Visible = skippable; }
  void Find(Action<Camera.Found> then) { Camera.Found f = null; Later(() => { f = Seen(); return ""; }, r => { if (r != "") Fail(r, false); else then(f); }); }
  /** Copies the looks to the found card. then gets "" or what went wrong. */
  void CopyLooks(Camera.Found f, Action<string> then) {
    Camera.Card card = f.Cards.Count == 1 ? f.Cards[0] : Choose(f.Cards); if (card == null) { then("Choose the card that should get the looks."); return; }
    message.Text = "Sony a7 found. Looking at its card."; missing = "";
    Action<string, int> step = (what, mb) => BeginInvoke((Action)(() => { message.Text = what == "copy" ? "Copying the looks to its card. This takes a minute or two." : "Downloading the starter looks, " + mb + " MB."; }));
    Later(() => { try { count = Starter.Copy(card, step, n => BeginInvoke((Action)(() => { looksDone = n; fill.Width = bar.Width * n / 100; }))); } catch (Starter.Missing e) { missing = e.Message; } return ""; }, then);
  }
  Camera.Card Choose(List<Camera.Card> cards) {
    using (Form f = new Form { Text = "umbraLUT Installer", ClientSize = new Size(340, 60 + 44 * cards.Count), StartPosition = FormStartPosition.CenterParent, FormBorderStyle = FormBorderStyle.FixedDialog, MinimizeBox = false, MaximizeBox = false, ShowInTaskbar = false, BackColor = Back, ForeColor = Light, Font = Font }) {
      f.Controls.Add(new Label { Text = "Which card should get the looks?", Location = new Point(16, 16), Size = new Size(308, 24) }); Camera.Card chosen = null; int y = 48;
      foreach (Camera.Card c in cards) { Camera.Card mine = c; Button b = new Button { Text = c.Label, FlatStyle = FlatStyle.Flat, BackColor = Control_ }; b.SetBounds(16, y, 308, 34); b.Click += (o, e) => { chosen = mine; f.Close(); }; f.Controls.Add(b); y += 44; }
      f.ShowDialog(this); return chosen;
    }
  }
  static string Looks(int n) { return n == 1 ? "One look is on the card." : n + " looks are on the card."; }
  /** First the looks, while the camera is still a drive. Then it leaves that mode by itself for the app. */
  void Start(bool skipLooks) {
    working = true; without = skipLooks; missing = ""; phase = "busy"; details = ""; looksDone = 0; Draw(null, "Looking for the camera.");
    Find(f => {
      if (f.State == "model") Fail(Other(f.Name), false);
      else if (f.State == "several") Fail(Problems["several"], false);
      else if (f.State == "none") { without = true; Install(f); } // install.py knows a camera that waits in install mode, and says it when there is none
      else if (without) Install(f);
      else if (f.State != "ok") Fail(Blocked[f.State] + " Or install the app now and copy the looks afterwards.", true);
      else CopyLooks(f, r => { if (r != "") Fail(r + " You can also install the app now and copy the looks afterwards.", true); else { without = missing != ""; Install(f); } }); // without the internet, the app still goes on
    });
  }
  /** Everything must be on the card, and Windows must have let go of it, before the camera takes it back. */
  void Install(Camera.Found f) {
    Later(() => {
#if !TEST
      Environment.CurrentDirectory = Path.GetPathRoot(Environment.SystemDirectory);
      foreach (string root in f.Roots) if (!Eject.Release(root)) { string who = InUse(f.Roots); return who != "" ? who : "Another program still uses the camera’s card. Close windows that show its photos or folders, then try again."; }
#endif
      return "";
    }, r => {
      if (r == "") try {
#if TEST
        Installer.Start("", File.ReadAllLines(Environment.GetEnvironmentVariable("ALDER_PLAN")));
#else
        Installer.Start("", null);
#endif
        timer.Start(); return;
      } catch (Exception e) { r = e.Message; }
      Fail(r, false);
    });
  }
  /** On the last page, when the app went on without the looks. */
  void CopyAfter() {
    working = true; go.Enabled = close.Enabled = eject.Enabled = false; message.Text = "Looking for the camera.";
    Action<string> end = r => { working = false; go.Enabled = close.Enabled = eject.Enabled = true; message.Text = r; };
    Later(() => "", x => { Camera.Found f = null; Later(() => { f = Seen(); return ""; }, r => {
      if (r != "") end(r); else if (f.State == "model") end(Other(f.Name)); else if (f.State != "ok") end(Blocked.ContainsKey(f.State) ? Blocked[f.State] : Problems[f.State]);
      else CopyLooks(f, w => { if (w == "" && missing != "") w = missing + " The looks are still missing. Press Copy looks to try again."; if (w == "") { without = false; Draw(State(), ""); } end(w != "" ? w : Looks(count) + " Eject the camera before you unplug it."); });
    }); });
  }
  void Watch() {
    Dictionary<string, object> s = State(); string step = Of(s, "step"), had = Of(s, "had"), now = Of(s, "now"), error = Of(s, "error"), percent = Of(s, "percent");
    if (Installer.Running) { Draw(s, step == "switching" ? "The camera’s screen changes now. The first time, Windows can need a minute to recognise it." : step == "looking" ? (without ? missing : Looks(count)) : step == "copying" ? (had != "" ? "The camera has " + had + " now. " : "") + (percent != "0" ? percent + "% done." : "") : ""); return; }
    timer.Stop(); working = false; phase = error == "" ? "done" : "failed"; details = error == "" ? "" : error + " after step " + step + ", " + percent + "%\n" + Of(s, "detail");
    Draw(s, error != "" ? (error == "model" ? Other(Of(s, "detail")) : Problems.ContainsKey(error) ? Problems[error] : Problems["other"]) : (now == version ? "" : (now != "" ? "The camera still names version " + now + "." : "The camera did not name the new version.") + " Open " + Title + " there to check. ") + (error != "" ? "" : without ? (missing != "" ? missing + " The looks are not on the card yet. To try again," : "The looks are not on the card yet. After the last step,") + " connect the camera with USB Connection set to Mass Storage and press Copy looks." : Looks(count)));
  }
  void EjectCamera() {
    working = true; go.Enabled = eject.Enabled = close.Enabled = false; message.Text = "Ejecting…"; more.Visible = false;
    Later(() => {
#if TEST
      return "The camera is ejected. You can unplug it.";
#else
      List<string> roots = Camera.Look().Roots; if (roots.Count == 0) return "Windows shows no camera drive, so there is nothing to eject.";
      Environment.CurrentDirectory = Path.GetPathRoot(Environment.SystemDirectory);
      if (Eject.Go(Eject.Find(roots[0]))) return "The camera is ejected. You can unplug it.";
      string who = InUse(roots); return who != "" ? who : "Another program still uses the camera. Close windows that show its photos or folders, then try again.";
#endif
    }, r => { working = false; go.Enabled = eject.Enabled = close.Enabled = true; message.Text = r; });
  }
#if TEST
  /** Presses the buttons by itself, for test.js: pictures of the window, then its texts. */
  void Drive(string to) {
    Action<string> shot = n => { using (Bitmap b = new Bitmap(Width, Height)) { DrawToBitmap(b, new Rectangle(0, 0, Width, Height)); b.Save(Path.Combine(to, n + ".png")); } };
    System.Windows.Forms.Timer t = new System.Windows.Forms.Timer { Interval = 300 }; int at = 0; bool again = false;
    t.Tick += (o, e) => {
      if (at == 0) { shot("ready"); at = 1; go.PerformClick(); } else if (at == 1 && fill.Width > 60) { shot("busy"); Close(); at = 2; }
      else if (phase == "done" || phase == "failed") { if (skip.Visible && !working && Environment.GetEnvironmentVariable("ALDER_SKIP") != null) { shot("blocked"); File.WriteAllText(Path.Combine(to, "blocked.txt"), message.Text); Environment.SetEnvironmentVariable("ALDER_STATE", "ok"); at = 1; skip.PerformClick(); }
        else if (phase == "done" && without && !again && !working) { again = true; shot("without"); File.WriteAllText(Path.Combine(to, "without.txt"), message.Text); go.PerformClick(); } else if (working) { } else if (at < 3) { shot(phase); at = 3; File.WriteAllText(Path.Combine(to, "result.txt"), phase + "\n" + title.Text + "\n" + message.Text + "\n" + details + "\n"); eject.PerformClick(); } else if (!working) { File.AppendAllText(Path.Combine(to, "result.txt"), "eject: " + message.Text); t.Stop(); Close(); } }
    }; t.Start();
  }
#endif
  [STAThread] static void Main() {
    Application.EnableVisualStyles(); Application.SetCompatibleTextRenderingDefault(false);
    try { bool first; string only = "AlderInstaller";
#if TEST
      only += Process.GetCurrentProcess().Id;
#endif
      using (Mutex one = new Mutex(true, only, out first)) { if (!first) { MessageBox.Show("umbraLUT Installer is already open.", "umbraLUT Installer"); return; }
      Helper h = new Helper();
#if TEST
      h.Shown += (o, e) => h.Drive(Environment.GetEnvironmentVariable("ALDER_OUT"));
#endif
      Application.Run(h); } }
    catch (Exception e) { MessageBox.Show(e.Message, "umbraLUT Installer", MessageBoxButtons.OK, MessageBoxIcon.Error); }
  }
}
