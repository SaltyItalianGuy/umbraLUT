// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// The starter looks: putting them on a card that has no looks yet. The large files come from the GitHub release, only when a card needs them.
// looks.bin inside this program (made by looks.js) has the checksums of everything, so nothing else can get onto a card.
using System;
using System.Collections.Generic;
using System.IO;
using System.IO.Compression;
using System.Linq;
using System.Net;
using System.Reflection;
using System.Security.Cryptography;
using System.Text;
static class Starter {
  class Pack { public string Name; public int Size; public byte[] Sha, Data; }
  class Entry { public string Name; public byte How; public int Size, At, Length; public uint Sum; public Pack From; }
  /** The looks could not be fetched. The app can still be installed. */
  public class Missing : Exception { public Missing(string why) : base(why) { } }
  static readonly uint[] crc = Enumerable.Range(0, 256).Select(n => { uint c = (uint)n; for (int k = 0; k < 8; k++) c = (c & 1) != 0 ? 0xEDB88320 ^ c >> 1 : c >> 1; return c; }).ToArray();
  static uint Sum(byte[] b) { uint c = 0xFFFFFFFF; foreach (byte x in b) c = crc[(c ^ x) & 255] ^ c >> 8; return ~c; }
  const string Damaged = "This program is damaged. Download it again.";
  static List<Entry> All() {
    List<Entry> l = new List<Entry>(); Func<BinaryReader, string> text = r => Encoding.ASCII.GetString(r.ReadBytes(r.ReadByte()));
    using (BinaryReader r = new BinaryReader(Assembly.GetExecutingAssembly().GetManifestResourceStream("looks.bin"))) {
      if (Encoding.ASCII.GetString(r.ReadBytes(4)) != "UML2") throw new Exception(Damaged);
      List<Pack> packs = new List<Pack>(); Pack inside = new Pack();
      for (int n = r.ReadUInt16(); n > 0; n--) packs.Add(new Pack { Name = text(r), Size = r.ReadInt32(), Sha = r.ReadBytes(32) });
      for (int n = r.ReadUInt16(); n > 0; n--) {
        Entry e = new Entry { Name = text(r), How = r.ReadByte(), Size = r.ReadInt32(), Sum = r.ReadUInt32() };
        byte p = r.ReadByte(); e.From = p == 255 ? inside : packs[p]; e.At = r.ReadInt32(); e.Length = r.ReadInt32(); l.Add(e);
      }
      inside.Data = r.ReadBytes((int)(r.BaseStream.Length - r.BaseStream.Position));
    }
    return l;
  }
  static bool Right(byte[] b, Pack p) { if (b.Length != p.Size) return false; using (SHA256 h = SHA256.Create()) return h.ComputeHash(b).SequenceEqual(p.Sha); }
  /** Fetches the packs into memory and checks them, before anything is written. A folder "umbraLUT-looks" next to this program is used first, so it also works without internet. */
  static void Fetch(List<Pack> packs, Action<int> progress) {
    long all = packs.Sum(p => (long)p.Size), done = 0; string beside = Path.Combine(Path.GetDirectoryName(Assembly.GetExecutingAssembly().Location), "umbraLUT-looks"), site = Downloads.Address;
#if TEST
    site = Environment.GetEnvironmentVariable("ALDER_SITE") ?? "";
#endif
    ServicePointManager.SecurityProtocol |= (SecurityProtocolType)3072; // TLS 1.2, which .NET 4 does not switch on by itself
    foreach (Pack p in packs) {
      string near = Path.Combine(beside, p.Name);
      if (File.Exists(near)) { byte[] b = File.ReadAllBytes(near); if (Right(b, p)) { p.Data = b; done += p.Size; progress((int)(100 * done / all)); continue; } }
      if (site == "") throw new Missing("The starter looks are not next to this program.");
      for (int go = 0; p.Data == null; go++) {
        try {
          HttpWebRequest q = (HttpWebRequest)WebRequest.Create(site + p.Name); q.Timeout = q.ReadWriteTimeout = 20000; q.UserAgent = "umbraLUT-Installer";
          byte[] b = new byte[p.Size]; int at = 0;
          using (WebResponse a = q.GetResponse()) using (Stream s = a.GetResponseStream()) for (int n; at < b.Length && (n = s.Read(b, at, Math.Min(65536, b.Length - at))) > 0;) { at += n; progress((int)(100 * (done + at) / all)); }
          if (at < b.Length || !Right(b, p)) throw new Missing("The starter looks arrived damaged.");
          p.Data = b; done += p.Size;
        } catch (Exception e) { // one more try, then say what it was
          if (go > 0) { WebException w = e as WebException; throw e is Missing ? e : new Missing(w != null && w.Response != null ? "GitHub did not give out the starter looks." : "The starter looks could not be downloaded. Check the internet connection."); }
        }
      }
    }
  }
  /** What looks.js expected a value to be from its neighbours. */
  static int Guess(int[] v, int i, int x, int y, int a, int b) { return x != 0 && y != 0 ? v[i - a] + v[i - b] - v[i - a - b] : x != 0 ? v[i - a] : y != 0 ? v[i - b] : 0; }
  static byte[] Open(Entry e) {
    byte[] p = new byte[e.Size + (e.How == 1 ? (e.Size - 4096) / 2 : 0)], o; int at = 0;
    using (DeflateStream s = new DeflateStream(new MemoryStream(e.From.Data, e.At, e.Length), CompressionMode.Decompress)) for (int n; at < p.Length && (n = s.Read(p, at, p.Length - at)) > 0;) at += n;
    if (e.How == 0) o = p;
    else if (e.How == 1) {
      int N = (e.Size - 4096) / 4; uint[] all = new uint[N]; int[] v = new int[N], shift = { 21, 11, 0 }, bits = { 11, 10, 11 };
      for (int c = 0; c < 3; c++) for (int i = 0; i < N; i++) {
        int z = p[4096 + c * N + i] | p[4096 + (3 + c) * N + i] << 8; v[i] = ((z & 1) != 0 ? -(z + 1) / 2 : z / 2) + Guess(v, i, i & 63, i >> 6 & 127, 1, 64);
        all[i] |= (uint)(v[i] & (1 << bits[c]) - 1) << shift[c];
      }
      o = new byte[e.Size]; Array.Copy(p, o, 4096); Buffer.BlockCopy(all, 0, o, 4096, 4 * N);
    } else {
      const int T = 5120, N = 64 * 64 * 128; o = new byte[e.Size]; Array.Copy(p, o, T); int[] v = new int[N]; int C = T + 4 * N, M = (e.Size - C) / 2, before;
      for (int c = 0; c < 4; c++) for (int i = 0; i < N; i++) o[T + 4 * i + c] = (byte)(v[i] = p[T + c * N + i] + Guess(v, i, i & 127, i >> 7 & 63, 1, 128) & 255);
      for (int i = 0; i < M; i++) { before = i / 3 % 33 != 0 ? o[C + 2 * i - 6] | o[C + 2 * i - 5] << 8 : 0; int x = (p[C + i] | p[C + M + i] << 8) + before; o[C + 2 * i] = (byte)x; o[C + 2 * i + 1] = (byte)(x >> 8); }
    }
    if (Sum(o) != e.Sum) throw new Exception(Damaged);
    return o;
  }
  static bool Same(string file, Entry e) { return new FileInfo(file).Length == e.Size && Sum(File.ReadAllBytes(file)) == e.Sum; }

  /** Puts the looks on a card without any, or finishes an interrupted copy. A card with looks of its own stays as it is, and no file is ever replaced.
      Returns how many looks are on the card afterwards. step gets "download" with the size in MB, then "copy". progress: 0 to 100. */
  public static int Copy(Camera.Card card, Action<string, int> step, Action<int> progress) {
    string dir = Path.Combine(card.Root, "ALDER"); List<Entry> all = All(), todo = new List<Entry>();
    Func<string, bool> look = n => n.EndsWith(".ALT", StringComparison.OrdinalIgnoreCase);
    Func<int> count = () => Directory.Exists(dir) ? Directory.GetFiles(dir).Count(look) : 0;
    foreach (string f in Directory.Exists(dir) ? Directory.GetFiles(dir).Where(look) : new string[0]) { Entry e = all.Find(x => x.Name == Path.GetFileName(f).ToUpperInvariant()); if (e == null || !Same(f, e)) return count(); }
    Func<Entry, string> path = e => Path.Combine(dir, e.Name.Replace('/', '\\'));
    foreach (IGrouping<string, Entry> g in all.Where(e => !e.Name.Contains("/")).GroupBy(e => e.Name.Split('.')[0]))
      if (g.All(e => !File.Exists(path(e)) || Same(path(e), e))) todo.AddRange(g.Where(e => !File.Exists(path(e))));
    // Next to another plain picture, the camera would ignore these pictures, and it makes missing ones itself.
    Entry plain = all.Find(e => e.Name == "SAMPLE/BEFORE.SMP");
    if (!File.Exists(path(plain)) || Same(path(plain), plain)) todo.AddRange(all.Where(e => e.Name.Contains("/") && !File.Exists(path(e))));
    long need = todo.Sum(e => (long)e.Size + 262144), done = 0;
    if (todo.Count > 0 && card.Free < need + 2000000) throw new Exception("The card has too little room. The looks need " + (need / 1000000 + 2) + " MB, and " + card.Free / 1000000 + " MB are free.");
    List<Pack> fetch = todo.Select(e => e.From).Distinct().Where(p => p.Data == null).ToList();
    if (fetch.Count > 0) { step("download", (int)((fetch.Sum(p => (long)p.Size) + 999999) / 1000000)); Fetch(fetch, progress); }
    if (todo.Count > 0) { step("copy", 0); progress(0); }
    foreach (Entry e in todo) { string f = path(e); Camera.Put(Path.GetDirectoryName(f), Path.GetFileName(f), Open(e), true); done += e.Size; progress((int)Math.Min(100, 100 * done / need)); }
    return count();
  }
}
