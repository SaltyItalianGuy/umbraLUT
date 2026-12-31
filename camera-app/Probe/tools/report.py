# umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
"""python -B report.py [--all] [--no-photos] FOLDER

One table of a session with Umbra Probe: test, verdict, value, pass rule, what it decides. FOLDER is the card, a copy of it, or its UPROBE folder.
On the card it also reads the logs of umbraLUT in A7PROBE, and every photo of the probe in DCIM to its last row, about 7 seconds each.
--all prints every result of every test. Only reads. Serial numbers and places are shown as x.
"""
import os, re, shutil, sys, textwrap
import hide, jpegcheck

LIMIT = 1 << 20  # The apps write files of 256 KB, a spare log up to 600 KB. Nothing larger is read.
SIZE = 128  # One record of the journal, see Journal.java.

# The design's rules. A test that is not listed here is shown as well, without a rule.
TESTS = [(a[0], a[1], a[2]) for a in (x.split(' | ') for x in '''
PC1 | Only a count of what old logs say | What is known already without a test
PC2 | The number climbs by one per photo: the bug of every 8th save is real | Whether RAW photo 8 loses its notes
F1 | ILCE-7, platform 2.3, API 10, ILDCSC_MUSASHI8Gb, 24 | Whether the other tests may run on this body
F2 | A list | Which dials, levers and MF aids the body has
F3 | A list | Which families of memory tables exist
F4 | On the a7 the file begins with 69a732e2 | Whether it has the same Sony library as other bodies
F5 | On the a7: 4 of 5 names | Old or new way to the image memory
F6 | A list. On the a7 no StoreImageCompleteListener | Which of Sony's calls exist
F7 | A list | Which processor code may run, how many cores
F8 | A list | What fills the address space
F9 | One process of each app | LITTLE MEMORY: how large the leftover is
F10 | A list | Where notes about the user's settings may lie
F11 | Yes or no | A second way to a memory table
F12 | nanoTime never goes back | Whether all later times can be trusted
F13 | About 100 ms at most, or fewer steps get a record | What a journal record costs
F14 | A time | Whether listing the photo folder is worth a fix
F15 | Bug: 0 or 8 layers next to photos with 7 and 1 | Whether every save adds a layer, so that save 8 fails
F16 | Any such block | How urgent the fix for equal places is
F17 | As on the a7: 8.3 names only, no move by renaming | Names of files and folders
F18 | A list | Layout of the body
F19 | A list | Codes of the buttons, and how late they are heard
B0 | No PAUSE in 75 s | How long a part may run without a press
B1 | Times | Size and speed of the caches
B2 | Times | What the clock readings in each row and small jobs cost
B3 | Every byte the same. One different byte and the loop is out | Which loops may be used at all
B4 | Within 3% | Whether the two libraries can be compared
B5 | Times on three strips | Which loop is fastest
B6 | Times | Width of the columns
B7 | Times | Where the table lies, page tiles or not
B8 | Smaller worst lateness, less than 1% slower | Size of a job
B9 | Times | commit() or apply()
B10 | Times | Whether to change how a RAW is written
B11 | Memory is back after 500 ms | Proof for the LITTLE MEMORY fix
B13 | Times | What a clean-up of Java's memory costs
B14 | Times | Prefetch in the RAW look
L1 | Sony's live view is there after closing | The base line for other cameras
L2 | It answers | When the live view is really back
L3 | About 35 ms was expected | Order of the small speed fixes
L4 | A time | Code for the mode dial on other bodies
L5 | A list | Finder and screen
L6 | Comes back, live view goes on, closing works | Whether P5 and P6 may run
L7 | Both settings read as before | Text of the refusal with HDR and Multi Frame NR
L8 | Opens 3 times | Whether "try again" is sound
D1 | The second reading is much faster: cached | Whether prefetch and bursts can help at all
D2 | Times | Which copy loop
D3 | Times for 1, 2, 3 threads | Whether each core waits, or the bus
D4 | At least 3% faster on all three strips, B3 passed, B8 not worse | THE NEW LOOP: yes or no
D5 | The same bytes | Whether the chip sees what was written
P1 | Whole JPEG, 6064,4000,6000,4000,0,0,0,50331648 | Whether any other photo test may run
P2 | All rows equal, the JPEG looks normal | Mapping with Sony's own memory table
P3 | The chip's bytes equal the mapped ones, colours as in Studio | The look by mapping alone, for one-photo mode and other bodies
P4 | 24 rows done again with plain code are the same | THE NEW LOOP on a real photo, and where its time goes
P5 | PreviewStart earlier with the call than without, the next photo works | native_cancelAutoPictureReview: use it or not
P6 | The next photo works | The same
P7 | Saved as it is. 3936 x 2624 is a guess | The look for APS-C
P8 | Saved as it is | The look for JPEG M
P9 | Saved as it is. Are there offsets above 0? | The look for 16:9
U1 | 9 photos, no freeze, all on the card. Exposure 40 to 120 ms, ready 600 to 900 ms, look 800 to 1400 ms | Whether the fixed app is as good as 0.19.1
U2 | 10 ARWs, none lost, save 8 with its white balance | Release of RAW-LUT as ARW
U4 | 6 photos, as U1 | RAW + JPEG
U5 | RAW-LUT opens for six photos each time | LITTLE MEMORY is fixed
G1 | storeImage back within 5 s, the JPEG whole to its end, about 13 MB | How strong grain may be
G2 | The same with 18 to 20 MB | The same. If it fails, grain gets a limit
X1 | Sony's live view, focus and one photo are normal | Ending the process when the app closes
X2 | A list | Which screen comes back
X3 | The old process is gone | LITTLE MEMORY
X4 | The marker is still there | Where notes about the user's settings may lie
X5 | How long the records go on | How long the app may still save at power-off
'''.strip().splitlines())]
FROZEN = ('FROZE', 'PROBABLY HUNG', 'HUNG')


# ---- Reading ----
def look_in(folder):
    """UPROBE, A7PROBE and DCIM, as far as they are there."""
    folder = os.path.abspath(folder)
    name = os.path.basename(folder).upper()
    up = os.path.dirname(folder) if name in ('UPROBE', 'A7PROBE') else folder
    found = {n.upper(): os.path.join(up, n) for n in os.listdir(up) if os.path.isdir(os.path.join(up, n))}
    if 'UPROBE' not in found and any(re.fullmatch(r'JOUR\d{4}\.TXT', n.upper()) for n in os.listdir(folder)):
        found['UPROBE'] = folder
    return [found.get(n) for n in ('UPROBE', 'A7PROBE', 'DCIM')]


class Folder:
    """The text files of one folder, cleaned from serial numbers and places."""
    def __init__(self, path):
        self.path, self.found, self.left = path, [], []
        self.names = sorted(os.listdir(path)) if path else []

    def files(self, form):
        for n in self.names:
            if not re.fullmatch(form, n.upper()):
                continue
            path = os.path.join(self.path, n)
            if os.path.getsize(path) > LIMIT:
                self.left.append(n)
                continue
            s = hide.read(path)
            s, found = hide.text(n.upper(), s if hide.journal(n) else s.replace('\0', ' '))
            if found:
                self.found.append((n, found))
            yield n.upper()[:-4], s


class Rec:
    def __init__(self, a):
        self.seq, self.boot, self.elapsed, self.tag, self.test, self.text = int(a[0]), a[1], int(a[2]), a[3], a[4], a[5]


def journal(folder):
    """All good records, oldest first, and how many are torn. As Journal.read()."""
    good, torn = [], 0
    for _, s in folder.files(r'JOUR\d{4}\.TXT'):
        for at in range(0, len(s) - SIZE + 1, SIZE):
            r = s[at:at + SIZE]
            if not r.strip(' '):
                break
            head, _, crc = r.strip().rpartition(';')
            a = head.split(';', 5)
            if len(a) == 6 and hide.check(head) == crc:
                good.append(Rec(a))
            else:
                torn += 1
    return good, torn


class Session:
    """One start of an app: its log, over as many files as it filled."""
    def __init__(self, name, app, lines):
        self.names, self.app, self.lines = [name], app, lines

    def name(self):
        return self.names[0] + ('' if len(self.names) == 1 else ' to ' + self.names[-1])

    def all(self, form):
        """What the brackets of the form find, for each line that has it."""
        f = re.compile(form)
        return [m.groups() if f.groups > 1 else m.group(f.groups) for _, t in self.lines for m in [f.search(t)] if m]

    def ms(self, form):
        return [int(x) for x in self.all(form)]


def lines(s):
    """The lines of a log as time and text. A line without a time goes on with the one before."""
    end = s.rfind('\r\nEND OF LOG\r\n')
    r = []
    for l in (s if end < 0 else s[:end]).split('\n'):
        l = l.rstrip()
        m = re.match(r'(\d+) ms  (.*)', l)
        if m:
            r.append((int(m.group(1)), m.group(2)))
        elif l and r:
            r[-1] = r[-1][0], r[-1][1] + '\n' + l
    return r


def head(l):
    """Name and version of the app, and the name of the log it began in. Both stand near the start, see Trace.open()."""
    for i, (_, t) in enumerate(l[:200]):
        if re.search(r' / Android \S* ?API \d+$', t):
            app = next((x for _, x in reversed(l[max(0, i - 4):i]) if re.fullmatch(r'\S.* \d+\.\S+', x)), None)
            log = next((m.group(1) for _, x in l[i:i + 4] for m in [re.search(r' / log \w+/(\w{8})\.TXT$', x)] if m), None)
            return app, log
    return None, None


def sessions(folder, form):
    """The logs of one kind, oldest first. A spare log is only used for one that is missing or shorter, as after a freeze."""
    r, by = [], {}
    for name, s in folder.files(form):
        l = lines(s)
        app, _ = head(l)
        if app is None and r:
            r[-1].lines += l
            r[-1].names.append(name)
        elif l:
            r.append(Session(name, app or 'unknown', l))
            by[name] = r[-1]
    for name, s in folder.files(r'LOST\d{3}\.TXT'):
        l = lines(s)
        app, log = head(l)
        if app is None:
            continue
        if log not in by:
            r.append(Session(log or name, app, l))
            by[r[-1].names[0]] = r[-1]
        elif len(l) > len(by[log].lines) and l[0][0] == by[log].lines[0][0]:
            by[log].lines = l
    return sorted(r, key=lambda x: (not re.search(r'\d', x.names[0]), x.names[0]))


# ---- The probe ----
def verdicts(recs):
    """For each test, and each part that was closed: the verdict and the text of its last end. As Plan and Journal.open()."""
    r, begun = {}, None
    for x in recs:
        if x.tag == 'BEGIN':
            begun = x
        elif x.tag in ('END', 'FAIL', 'SKIP'):
            word = {'END': 'pass', 'FAIL': 'FAIL'}.get(x.tag)
            if word is None:
                word = next((w for w in FROZEN + ('APP ERROR', 'APP DIED') if x.text.startswith(w)), None)
            if word is None:
                word = 'run again' if x.text.startswith(('INTERRUPTED', 'STOPPED', 'lifted')) else 'left out'
            r[x.test] = word, x.text
            if begun and begun.test == x.test:
                begun = None
    if begun:
        r[begun.test] = left_open(recs, begun)
    return r


def left_open(recs, begun):
    """The app settles this at its next start. Without one it is told here, with the same words."""
    step, end, pause, last = 'the start', None, None, begun
    for x in recs:
        if x.seq > begun.seq and x.test == begun.test:
            last = x
            if x.tag == 'STEP':
                step, pause = x.text, None
            elif x.tag == 'PAUSE':
                pause = x
            elif x.tag in ('WATCH', 'CRASH') and (end is None or x.tag == 'WATCH'):
                end = x
    if end:
        return ('HUNG', 'HUNG at %s, the app closed itself' % step) if end.tag == 'WATCH' else ('APP ERROR', 'APP ERROR at %s: %s' % (step, end.text))
    if pause:
        m = re.fullmatch(r'quiet=(\d+)\s*', pause.text)
        return ('run again', 'INTERRUPTED at %s' % step) if m and int(m.group(1)) < 6000 else ('PROBABLY HUNG', 'PROBABLY HUNG at %s' % step)
    later = [x for x in recs if x.seq > last.seq and x.boot.strip('-')]
    if later and last.boot.strip('-'):
        return ('APP DIED', 'APP DIED at %s' % step) if later[0].boot == last.boot else ('FROZE', 'FROZE at %s, or the battery went out' % step)
    return 'OPEN', 'OPEN at %s. It froze, the app died, or the card was taken out. Open Umbra Probe again with this card' % step


class Run:
    """What one run of a test wrote into the log."""
    def __init__(self, title, where):
        self.title, self.where, self.tag, self.values, self.notes, self.other = title, where, None, [], [], []


def runs(all_):
    """By test, oldest first."""
    r = {}
    for s in all_:
        now = name = None
        for _, t in s.lines:
            m = re.match(r'(BEGIN|END|FAIL|SKIP) ([A-Z]\d{1,2})(?: (.*))?$', t, re.S)
            if m and m.group(1) == 'BEGIN':
                name, now = m.group(2), Run(m.group(3) or '', s.name())
                r.setdefault(name, []).append(now)
            elif m and name == m.group(2):
                now.tag = m.group(1)
                name = now = None
            elif now:
                if t.startswith(name + ' NOTE '):
                    now.notes.append(t[len(name) + 6:])
                elif t.startswith(name + ' ') and '=' in t:
                    now.values.append(tuple(t[len(name) + 1:].split('=', 1)))
                else:
                    now.other.append(t)
    return r


def matching(l, verdict):
    """The run that the verdict is about. A test that froze has no end in its log."""
    tag = {'pass': 'END', 'FAIL': 'FAIL'}.get(verdict)
    l = [x for x in l if x.tag == tag or tag is None and x.tag in (None, 'SKIP')]
    return l[-1] if l else None


STEPS = re.compile(r'(?:\w+ )?\d+ of \d+\b')  # Notes such as "Strip 1 of 3", which only say how far a test is.
SETTINGS = re.compile(r'picture-|image-|jpeg-quality|open_ms|map_ms|.*apsc')  # What every photo test writes. --all shows it.


def value(test, verdict, text, run):
    """The words for the table: why it did not pass, then what the test showed on the screen. Results only where the screen does not tell
    them: when it showed nothing, and in the tests that open the camera."""
    s = [] if verdict == 'pass' else [text]
    if run:
        s += [n for n in run.notes if not STEPS.match(n)]
        if test[0] not in 'FB' or not run.notes:
            s += ['%s=%s' % x for x in run.values if not SETTINGS.match(x[0])]
    elif verdict in ('pass', 'FAIL'):
        s.append('its log is missing')
    return s


class Shot:
    """One line of SHOTS.TXT, see Shot.java: P1 100MSDCF/_DSC1234.JPG bytes=9123456 size=6000x4000 ... layers=1 / what"""
    def __init__(self, l):
        self.test, self.file = l.split(' ', 2)[:2]
        self.facts = dict(re.findall(r'(\w+)=(\S+)', l.split(' / ')[0]))
        self.ok, self.what = False, 'NOT FOUND ON THE CARD by the probe'
        if not re.fullmatch(r'\w{8}/\w{8}\.JPG', self.file):
            self.file = 'photo'

    def read(self, dcim):
        if self.file == 'photo':
            return
        path = os.path.join(dcim, *self.file.split('/'))
        if not os.path.isfile(path):
            self.what = 'IS NOT IN THIS DCIM'
            return
        self.ok, self.what = jpegcheck.file(path)
        size = self.facts.get('size', '')
        if self.ok and (', %s,' % size not in self.what or str(os.path.getsize(path)) != self.facts.get('bytes')):
            self.ok, self.what = False, self.what + '. ANOTHER FILE than the probe saved, it had %s and %s bytes' % (size, self.facts.get('bytes'))

    def line(self):
        """Times in ms, -1 is not known."""
        names = ('shutter', 'raw', 'develop', 'step', 'store', 'file', 'preview', 'layers')
        return '  %s  %s  %s.  %s' % (self.test, self.file, self.what, ' '.join('%s=%s' % (n, self.facts[n]) for n in names if n in self.facts))


def photos(probe, dcim, read):
    """The photos that the probe took, and what the files themselves say."""
    r = [Shot(l) for _, s in probe.files(r'SHOTS\.TXT') for l in s.splitlines() if re.match(r'[A-Z]\d{1,2} \S+ .*bytes=', l)]
    for x in r:
        if read and dcim:
            x.read(dcim)
        elif x.file != 'photo':
            x.ok, x.what = True, 'was not read'
    return r


LOOP = re.compile(r'(\w+) [\d.]+ ms, worst [\d.]+, (\d+)( OTHER BYTES)?')


def loops(run):
    """The ways that a race in the app timed, with their time in 1000ths of today's loop on the slowest strip. None for wrong bytes."""
    r = {}
    for name, v in run.values if run else []:
        l = LOOP.findall(v)
        if len(l) == 3:
            r[name] = None if any(x[2] for x in l) else max(int(x[1]) for x in l)
    return r


def on_photo(run):
    """The times of P4 in ms, each for a whole photo: PhotoTime.java writes rows=1000 ms=812.11 under the name and the number of cores."""
    r = {}
    for name, v in run.values if run else []:
        m = re.match(r'rows=(\d+) ms=([\d.]+)', v)
        if m:
            r[name] = float(m.group(2)) * 4000 / int(m.group(1))
    return r


def decision(done, ran, probe):
    """D4 and P4: is there a new loop?"""
    def word(t):
        return done.get(t, ('not run',))[0]
    out = []
    for t in 'B5', 'B6', 'B7', 'D4', 'P4':
        l = sorted((v, n) for n, v in loops(matching(ran.get(t, []), word(t))).items() if v is not None and v != 1000)
        if l:
            out.append('  %s: %s' % (t, ', '.join('%s %.1f%%' % (n, v / 10) for v, n in l[:3])))
    if word('D4') != 'pass' or word('B3') != 'pass':
        answer = 'Not decided. B3: %s, D4: %s.' % (word('B3'), word('D4'))
    else:
        l = loops(matching(ran['D4'], 'pass')) if 'D4' in ran else {}
        good = sorted((v, n) for n, v in l.items() if v is not None and v <= 970)
        # What D4 wrote down for P4, see Way.java.
        kept = ([s.strip() for _, s in probe.files(r'BEST\d{3}\.TXT')] or [''])[-1]
        if good:
            answer = 'Yes, %s: at least %.1f%% faster on all three strips.' % (good[0][1], 100 - good[0][0] / 10)
        elif l or kept == 'today':
            answer = 'No. No loop is at least 3% faster on all three strips.'
        elif kept:
            answer = 'D4 chose way %s. Compare its times in the table with the rule of 3%%.' % kept
        else:
            answer = 'D4 passed. Its times are in the table, or see --all.'
        answer += ' B8: %s, P4: %s. Read B8 before a loop is taken on.' % (word('B8'), word('P4'))
    if out:
        out.insert(0, "  Time on the slowest strip, today's loop is 100%:")
    p = on_photo(matching(ran.get('P4', []), word('P4')))
    if p:
        out.append('  P4, ms for a whole photo and the number of cores: ' + ', '.join('%s: %.0f' % x for x in p.items()))
        old = p.get('today to memory 3')
        new = next((v for n, v in p.items() if re.fullmatch(r'way \S+ to memory 3', n)), None)
        if old and new:
            out.append('  On this photo the new loop takes %.1f%% of today\'s time.' % (100 * new / old))
    return ['', 'The new loop. ' + answer] + out

# ---- umbraLUT ----
def span(l, unit=' ms'):
    return '-' if not l else '%d%s' % (l[0], unit) if len(set(l)) == 1 else '%d to %d%s' % (min(l), max(l), unit)


class Shooting:
    """What one log of umbraLUT says."""
    def __init__(self, s):
        self.name, self.app = s.name(), s.app
        self.plan = (s.all(r'^PLAN (JPEG|RAW\+JPEG|RAW-LUT) /') or ['?'])[-1]
        self.photos = len([1 for x in s.all(r'^SHUTTER photo \d+ status=(-?\d+)') if x == '0'])
        self.press = s.ms(r'^SHUTTER .*press to exposure ms=(\d+)')
        self.ready = s.ms(r'^FREE ready again ms=(\d+)') + s.ms(r'^FREE put away ms=(\d+).* ready=true')
        self.look = s.ms(r'LOOK done way=\S+ ms=(\d+)') + s.ms(r'^Full LUT ms=(\d+)') + s.ms(r'^RAW \d+ with .* look ms=(\d+)')
        self.store = s.ms(r'^END storeImage .* ms=(\d+)$')
        self.checked = len(s.all(r'^CHECKED DCIM/'))
        self.raws = [k for k in s.all(r'^RAW \d+ (?:is|complete as) \S+\.(ARW|DNG)\b')]
        self.short = bool(s.all(r'^RAW one at a time'))
        # Photo and how often its notes are enciphered, None when the app could not use them.
        self.layers = [(int(n), int(k) if k else None) for n, k in s.all(r'^RAW (\d+) .*?(?:enciphered=(\d+) times|NO HEADER)')]
        self.wrong = []
        for what, form in (('not on the card', r'^NOT CONFIRMED'), ('without its look', r'^LUT FAILED|^RAW \d+ LOOK FAILED'), ('RAW lost', r'^RAW LOST'),
                           ('RAW without notes', r'^RAW \d+ .*NO HEADER'), ('closed by the watch', r'^WATCH'), ('camera error', r'^Camera error'), ('error', r'^ERROR at')):
            n = len(s.all(form))
            if n:
                self.wrong.append('%d x %s' % (n, what))
        if not s.all(r'^RESULT ') or not s.all(r'^Camera closed'):
            self.wrong.append('did not end normally')
        elif self.checked < self.photos:
            self.wrong.append('%d of %d photos seen on the card' % (self.checked, self.photos))


def build(shot, plan, photos_, raw=None):
    """One row for U1, U2 or U4: all logs of the newest build with this plan."""
    l = [x for x in shot if x.plan == plan and x.photos]
    if not l:
        return None
    n = sum(x.photos for x in l)
    press, ready, look = ([v for x in l for v in getattr(x, k)] for k in ('press', 'ready', 'look'))
    s = ['%s, %s: %d photos. Exposure %s, ready %s, look %s' % (l[0].app, ', '.join(x.name for x in l), n, span(press), span(ready), span(look))]
    bad = ['%s: %s' % (x.name, ', '.join(x.wrong)) for x in l if x.wrong]
    if raw:
        k = [r for x in l for r in x.raws]
        s.append('%d ARW, %d DNG' % (k.count('ARW'), k.count('DNG')))
        # Photos with a DNG are no ARW that is missing.
        want = n - k.count('DNG')
        if k.count(raw) < want:
            bad.append('%d of %d %s' % (k.count(raw), want, raw))
    slow = [w for w, v, most in (('exposure', press, 120), ('ready', ready, 900), ('look', look, 1400)) if v and max(v) > most and not (raw and w == 'look')]
    if slow:
        s.append('slower than expected: ' + ', '.join(slow))
    word = 'FAIL' if bad else 'partly' if n < photos_ else 'look at it' if slow else 'pass'
    return word, bad + s


def umbralut(all_):
    """Rows for PC1, PC2 and the U tests."""
    rows = {}
    logs = [s for s in all_ if s.all(r'^PLAN (JPEG|RAW\+JPEG|RAW-LUT) /')]
    if not logs:
        return rows, []
    shot = [Shooting(s) for s in logs]
    found = []
    for what, form in (('look on a photo', r'LOOK done way=\S+ ms=(\d+)'), ('check of the card', r'^CHECK of the card ms=(\d+)'),
                       ('save held back', r'^SAVE held back ms=(\d+)'), ("Java's clean-up", r'^SWEEP \d+ ms=(\d+)'), ('storeImage', r'^END storeImage .* ms=(\d+)$'),
                       ('asking for a free area', r'AREA is free, asked in ms=([\d]+)')):
        v = sorted(x for s in logs for x in s.ms(form))
        if v:
            found.append('%s: %d x, %s, half under %d' % (what, len(v), span(v), v[len(v) // 2]))
    room = [int(a) - int(b) for s in logs for b, a in s.all(r'^SPARE needs MB=(\d+) may take MB=(-?\d+)')]
    if room:
        found.append('memory asked for %d x, too little %d x' % (len(room), len([x for x in room if x < 0])))
    for x in shot:
        if x.wrong:
            found.append('%s: %s' % (x.name, ', '.join(x.wrong)))
    rows['PC1'] = 'counted', ['%d logs of umbraLUT' % len(logs)] + found
    steps, layers = [], []
    for x in shot:
        if x.layers:
            layers.append('%s: %s' % (x.name, ' '.join('%d=%s' % (n, 'none' if k is None else k) for n, k in x.layers)))
        for (a, i), (b, k) in zip(x.layers, x.layers[1:]):
            if a != b:
                steps.append(((k or 0) - (i or 0) - (b - a)) % 8 == 0)
    if layers:
        rows['PC2'] = 'too few' if not steps else 'climbs' if all(steps) else 'not so' if not any(steps) else 'look at it', ['photo=layers'] + layers
    newest = shot[-1].app
    now = [x for x in shot if x.app == newest]
    for id_, row in (('U1', build(now, 'JPEG', 9)), ('U2', build(now, 'RAW-LUT', 10, 'ARW')), ('U4', build(now, 'RAW+JPEG', 6, 'ARW'))):
        if row:
            rows[id_] = row
    l = [x for x in now if x.plan == 'RAW-LUT']
    if l:
        n = len([x for x in l if x.short])
        rows['U5'] = 'FAIL' if n else 'pass' if len(l) > 3 else 'partly', ['%s: RAW-LUT opened %d x, %d x with little memory' % (newest, len(l), n)]
    return rows, shot


# ---- Printing ----
def table(rows, wide):
    heads = ('test', 'verdict', 'value', 'pass rule', 'what it decides')
    a, b = 5, 10
    rest = max(60, wide - a - b - 8)
    size = (a, b, rest * 46 // 100, rest * 28 // 100, rest - rest * 46 // 100 - rest * 28 // 100)
    out = []
    for r in [heads, None] + rows:
        if r is None:
            out.append('  '.join('-' * n for n in size))
            continue
        cells = [[w for l in (c if isinstance(c, list) else [c]) for w in textwrap.wrap(l, n) or ['']] for c, n in zip(r, size)]
        for i in range(max(map(len, cells))):
            out.append('  '.join((c[i] if i < len(c) else '').ljust(n) for c, n in zip(cells, size)).rstrip())
    return out


def short(l, most=8):
    half = most // 2
    return l if len(l) <= most else l[:half] + ['(%d more, see --all)' % (len(l) - 2 * half)] + l[-half:]


def camera(run):
    """The line for docs/OTHER-CAMERAS.md, from F1."""
    v = dict(run.values)
    b = v.get('Build', '')
    api = re.search(r'android=(\S+) api=(\d+)', b)
    return '| %s | %s | %s MP | Facts only: %s, firmware %s%s |' % (v.get('model', '?'), v.get('PROP_VERSION_PLATFORM', '?'), v.get('mem.rawimage.size.in.mega.pixel', '?'),
        v.get('device.memory', '?'), v.get('PROP_VERSION_FIRMWARE', '?'), ', Android %s (API %s)' % api.groups() if api else '')


def report(folder, everything=False, read=True, wide=150):
    """All lines of the report."""
    up, old, dcim = look_in(folder)
    if not up and not old:
        return ['There is no UPROBE and no A7PROBE in this folder.']
    out, rows = [], {}
    probe, lut = Folder(up), Folder(old)
    recs, torn = journal(probe)
    logs = sessions(probe, r'RUN\d{5}\.TXT')
    done, ran, titles = verdicts(recs), runs(logs), {}
    if up:
        app = logs[-1].app if logs else 'Umbra Probe'
        starts = len({x.boot for x in recs if x.boot.strip('-')})
        out.append('%s: %d records, %d logs%s%s' % (app, len(recs), len(logs), ', the camera was started %d x' % starts if starts else '', ', %d torn records' % torn if torn else ''))
        n = len([1 for w, _ in done.values() if w in FROZEN])
        if n:
            out.append('%d of the tests froze or hung.' % n)
    pictures = photos(probe, dcim, read)
    # Lines of earlier tries stay in SHOTS.TXT. Only the last ones belong to the verdict, as many as the test takes photos.
    takes = {x.test: int(m.group(1)) for x in recs if x.tag == 'BEGIN' for m in [re.search(r'\bphotos=(\d+)', x.text)] if m}
    for t, (word, text) in done.items():
        run = matching(ran.get(t, []), word)
        if ran.get(t):
            titles[t] = ran[t][-1].title
        if not re.fullmatch(r'[A-Z]\d{1,2}', t):
            if word != 'pass':
                rows[t] = word, ['While this part was closed: ' + text]
            continue
        l = short(value(t, word, text, run), 14 if t[0] in 'DP' else 8)
        mine = [x for x in pictures if x.test == t]
        bad = [x.file + ' ' + x.what for x in mine[max(0, len(mine) - takes.get(t, 0)):] if not x.ok]
        rows[t] = 'FAIL' if bad and word == 'pass' else word, bad + l
    more, shot = umbralut(sessions(lut, r'APP\d{4}\.TXT'))
    for t, (word, l) in more.items():
        rows[t] = word, short(l, 12)
    rules = {t: (a, b) for t, a, b in TESTS}
    rules.update((t, ('Closes', 'Whether the tests of this part may run again')) for t in ('facts', 'bench', 'live', 'one', 'six'))
    order = [t for t in rules if t in rows] + [t for t in rows if t not in rules]
    out += [''] + table([(t, rows[t][0], rows[t][1]) + rules.get(t, ('no rule here', titles.get(t, ''))) for t in order], wide)
    if up:
        missing = [t for t, _, _ in TESTS if t not in rows and re.match(r'[FBLDPGX]\d', t)]
        if missing:
            out += [''] + textwrap.wrap('Not run, or not in this version: ' + ', '.join(missing), wide)
    if any(t[0] in 'BDP' for t in done):
        out += decision(done, ran, probe)
    if pictures:
        out += ['', 'Photos of the probe, times in ms'] + [x.line() for x in pictures]
    if shot:
        out += ['', 'Logs of umbraLUT']
        for x in shot:
            out.append('  %s  %s  %s  %d photos, exposure %s, ready %s, look %s, storeImage %s%s' % (x.name, x.app, x.plan, x.photos, span(x.press), span(x.ready), span(x.look), span(x.store),
                       '.  ' + ', '.join(x.wrong) if x.wrong else ''))
    f1 = [x for x in ran.get('F1', []) if x.values]
    if f1:
        out += ['', 'For docs/OTHER-CAMERAS.md', '  ' + camera(f1[-1])]
    if everything:
        for t in ran:
            for x in ran[t]:
                out += ['', '%s %s, %s, %s' % (t, x.title, x.where, x.tag or 'no end')]
                out += ['  ' + l for l in x.notes + ['%s=%s' % v for v in x.values] + x.other]
    for f in probe, lut:
        for n in f.left:
            out += ['', '%s was not read, it is larger than 1 MB.' % n]
    found = [(n, hide.told(l)) for f in (probe, lut) for n, l in f.found]
    out += ['', 'Before you share these files: ' + ('found something personal. hide.py makes copies without it.' if found else 'nothing personal was found, but look through them yourself.')]
    out += ['  %s: %s' % x for x in found]
    return out


def main(args):
    flags = [a for a in args if a.startswith('--')]
    folders = [a for a in args if not a.startswith('--')]
    if len(folders) != 1 or set(flags) - {'--all', '--no-photos'} or not os.path.isdir(folders[0]):
        print(__doc__)
        return 2
    sys.stdout.reconfigure(errors='replace')
    print('\n'.join(report(folders[0], '--all' in flags, '--no-photos' not in flags, max(100, shutil.get_terminal_size((150, 24)).columns - 1))))
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
