# umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
"""report.py on a made-up card. Records are written as Journal.java writes them, logs as Trace.java does. All values are invented."""
import os, re, sys, tempfile, unittest, zlib
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:0] = [os.path.join(HERE, '..'), HERE]
import report as R
from test_jpegcheck import jpeg

A, B = 'aaaaaaaa', 'bbbbbbbb'
DEVICE = 'Sony ScalarA / dslr-diadem / Android 2.3.7 API 10'


def record(seq, boot, tag, test, text=''):
    h = ('%04d;%s;%09d;%s;%s;%s' % (seq, boot, 1000 + 10 * seq, tag, test, text))[:117]
    return ('%s;%08x' % (h, zlib.crc32(h.encode()))).ljust(126) + '\r\n'


def log(app, folder, name, lines, whole=True):
    """whole: the app was closed normally. Otherwise the file keeps its full size, as after a freeze."""
    l = [app, DEVICE, 'Media external / null / log %s/%s.TXT' % (folder, name)] + lines
    s = ''.join('%d ms  %s\r\n' % (100 + 7 * i, x) for i, x in enumerate(l))
    return s if whole else (s + '\r\nEND OF LOG\r\n').ljust(262144)


class Card:
    def __init__(self, d):
        self.d = d

    def put(self, name, content):
        p = os.path.join(self.d, *name.split('/'))
        os.makedirs(os.path.dirname(p), exist_ok=True)
        with open(p, 'wb') as f:
            f.write(content if isinstance(content, bytes) else content.encode())

    def journal(self, *recs, name='JOUR0001'):
        self.put('UPROBE/%s.TXT' % name, ''.join(record(i, *r) for i, r in enumerate(recs)).ljust(131072))

    def run(self, n, *lines, whole=True):
        self.put('UPROBE/RUN%05d.TXT' % n, log('Umbra Probe 1.0', 'UPROBE', 'RUN%05d' % n, list(lines), whole))

    def app(self, n, *lines, whole=True, version='umbraLUT 0.20'):
        self.put('A7PROBE/APP%04d.TXT' % n, log(version, 'A7PROBE', 'APP%04d' % n, list(lines), whole))

    def report(self, **k):
        return '\n'.join(R.report(self.d, wide=170, **k))


class Made(unittest.TestCase):
    def setUp(self):
        t = tempfile.TemporaryDirectory()
        self.addCleanup(t.cleanup)
        self.card = Card(t.name)

    def row(self, text, test):
        """Test, verdict and value of one row in the table, on one line."""
        l = text.splitlines()
        wide = l[next(i for i, x in enumerate(l) if x.startswith('-----'))].index('  -', 18)
        at = next((i for i, x in enumerate(l) if x.startswith(test + '  ')), None)
        self.assertIsNotNone(at, test + ' is not in the table:\n' + text)
        end = next(i for i in range(at + 1, len(l)) if not l[i].startswith(' ' * 6))
        return ' '.join(' '.join(x[:wide] for x in l[at:end]).split())


class Journal(Made):
    def verdict(self, *after):
        self.card.journal((A, 'BEGIN', 'P3'), (A, 'STEP', 'P3', 'map'), *after)
        return R.verdicts(R.journal(R.Folder(os.path.join(self.card.d, 'UPROBE')))[0])['P3']

    def test_ends(self):
        self.assertEqual(self.verdict((A, 'END', 'P3', 'ms=12')), ('pass', 'ms=12'))
        self.assertEqual(self.verdict((A, 'FAIL', 'P3', 'Row 3 differs')), ('FAIL', 'Row 3 differs'))
        for text, word in (('FROZE at map, or the battery went out', 'FROZE'), ('PROBABLY HUNG at map', 'PROBABLY HUNG'), ('HUNG at map, the app closed itself', 'HUNG'),
                           ('APP ERROR: NullPointerException', 'APP ERROR'), ('APP DIED at map', 'APP DIED'), ('INTERRUPTED at map', 'run again'),
                           ('STOPPED by the owner or the camera', 'run again'), ('lifted by the owner', 'run again')):
            self.assertEqual(self.verdict((B, 'SKIP', 'P3', text)), (word, text))

    def test_left_open(self):
        """The same verdicts as Journal.verdict(), for a card that was taken out before the app was opened again."""
        self.assertEqual(self.verdict()[0], 'OPEN')
        self.assertEqual(self.verdict((A, 'WATCH', 'P3', 'ms=20000'))[1], 'HUNG at map, the app closed itself')
        self.assertEqual(self.verdict((A, 'CRASH', 'P3', 'IOException'))[1], 'APP ERROR at map: IOException')
        self.assertEqual(self.verdict((A, 'PAUSE', 'P3', 'quiet=300'))[1], 'INTERRUPTED at map')
        self.assertEqual(self.verdict((A, 'PAUSE', 'P3', 'quiet=6000'))[1], 'PROBABLY HUNG at map')
        self.assertEqual(self.verdict((A, 'PAUSE', 'P3', 'quiet=300'), (A, 'STEP', 'P3', 'store'))[0], 'OPEN')
        self.assertEqual(self.verdict((B, 'SKIP', 'F2', 'lifted'))[0], 'FROZE')
        self.assertEqual(self.verdict((A, 'SKIP', 'F2', 'lifted'))[0], 'APP DIED')

    def test_empty_place(self):
        """A place full of zeros counts as torn, a place full of spaces is the end, as in Journal.read()."""
        l = [record(i, A, *x) for i, x in enumerate((('BEGIN', 'F1'), ('END', 'F1'), ('BEGIN', 'F2'), ('END', 'F2')))]
        self.card.put('UPROBE/JOUR0001.TXT', (l[0] + l[1] + '\0' * 128 + l[2] + l[3]).ljust(131072))
        good, torn = R.journal(R.Folder(os.path.join(self.card.d, 'UPROBE')))
        self.assertEqual(([x.seq for x in good], torn), ([0, 1, 2, 3], 1))

    def test_torn_and_two_files(self):
        self.card.journal((A, 'BEGIN', 'F1'), (A, 'STEP', 'F1', 'one'), (A, 'END', 'F1', 'ms=1'))
        p = os.path.join(self.card.d, 'UPROBE', 'JOUR0001.TXT')
        with open(p, 'r+b') as f:
            f.seek(128 + 20)
            f.write('\u00e9\u00e9'.encode() + bytes(8))
        self.card.put('UPROBE/JOUR0002.TXT', (record(3, A, 'BEGIN', 'F2') + record(4, A, 'FAIL', 'F2', 'no')).ljust(131072))
        good, torn = R.journal(R.Folder(os.path.dirname(p)))
        self.assertEqual(([x.seq for x in good], torn), ([0, 2, 3, 4], 1))
        self.assertEqual({k: v[0] for k, v in R.verdicts(good).items()}, {'F1': 'pass', 'F2': 'FAIL'})


class Table(Made):
    def test_session(self):
        c = self.card
        c.journal((A, 'BEGIN', 'F1'), (A, 'END', 'F1', 'ms=31'), (A, 'BEGIN', 'F2'), (A, 'SKIP', 'F2', 'STOPPED by the owner'), (A, 'BEGIN', 'F2'), (A, 'FAIL', 'F2', 'No dial'),
                  (A, 'BEGIN', 'P2'), (A, 'STEP', 'P2', 'map'), (B, 'SKIP', 'P2', 'FROZE at map, or the battery went out'), (B, 'BEGIN', 'Z9'), (B, 'END', 'Z9', 'ms=1'),
                  (B, 'BEGIN', 'one', 'closing'), (B, 'SKIP', 'one', 'APP ERROR: IOException'))
        c.run(1, 'PART facts / free kB=20000', 'BEGIN F1 Camera and versions', 'F1 model=ILCE-7', 'F1 PROP_VERSION_PLATFORM=2.3', 'F1 PROP_VERSION_FIRMWARE=3.20',
              'F1 device.memory=ILDCSC_MUSASHI8Gb', 'F1 mem.rawimage.size.in.mega.pixel=24', 'F1 Build=model=ScalarA android=2.3.7 api=10', 'F1 NOTE ILCE-7, firmware 3.20', 'END F1 ms=31',
              'BEGIN F2 Other properties', 'F2 dial=old', 'SKIP F2 STOPPED by the owner')
        c.run(2, 'BEGIN F2 Other properties', 'F2 dial=new', 'ERROR java.io.IOException\r\n\tat x', 'FAIL F2 No dial')
        c.run(3, 'BEGIN P2 Mapping, only reading', 'STEP P2 map', 'P2 read_ms=900', whole=False)
        c.run(4, 'BEGIN Z9 A new test', 'Z9 NOTE Strip 1 of 3', 'Z9 NOTE It is blue', 'END Z9 ms=1')
        text = c.report()
        self.assertIn('Umbra Probe 1.0: 13 records, 4 logs, the camera was started 2 x', text)
        self.assertRegex(self.row(text, 'F1'), 'F1 pass ILCE-7, firmware 3.20$')
        self.assertRegex(self.row(text, 'F2'), 'F2 FAIL No dial .*dial=new')
        self.assertRegex(self.row(text, 'P2'), 'P2 FROZE FROZE at map.*read_ms=900')
        self.assertRegex(self.row(text, 'Z9'), 'Z9 pass It is blue$')
        self.assertRegex(text, 'Z9 .* no rule here +A new test')
        self.assertRegex(self.row(text, 'one'), 'one APP ERROR While this part was closed: APP ERROR: IOException')
        self.assertRegex(text, r'Not run, or not in this version: F3, F4, [^.]*X5\n')
        self.assertIn('| ILCE-7 | 2.3 | 24 MP | Facts only: ILDCSC_MUSASHI8Gb, firmware 3.20, Android 2.3.7 (API 10) |', text)
        self.assertIn('nothing personal was found', text)
        self.assertIn('1 of the tests froze', text)
        self.assertNotIn('Strip 1 of 3', text)
        self.assertIn('Strip 1 of 3', c.report(everything=True))
        self.assertTrue(all(len(l) <= 170 for l in text.splitlines()))
        self.assertTrue(text.isascii())

    def test_spare_log(self):
        """After a freeze the RUN file can be empty. The next start saves the spare log, which names the file it belongs to."""
        c = self.card
        c.journal((A, 'BEGIN', 'D1'), (B, 'SKIP', 'D1', 'FROZE at the start'), (B, 'BEGIN', 'D1'), (B, 'END', 'D1', 'ms=5'))
        c.run(1, whole=False)
        c.run(2, 'BEGIN D1 Cached or not', 'D1 NOTE cached', 'END D1 ms=5')
        c.put('UPROBE/LOST001.TXT', log('Umbra Probe 1.0', 'UPROBE', 'RUN00001', ['BEGIN D1 Cached or not', 'D1 NOTE first time']))
        text = c.report(everything=True)
        self.assertRegex(self.row(text, 'D1'), 'D1 pass cached')
        self.assertIn('first time', text)
        self.assertEqual(text.count('D1 Cached or not'), 2)

    def test_private(self):
        c = self.card
        c.journal((A, 'BEGIN', 'F2'), (A, 'END', 'F2', 'ms=1'))
        c.run(1, 'BEGIN F2 Other properties', 'F2 ro.serialno=4012345', 'END F2 ms=1')
        text = c.report(everything=True)
        self.assertNotIn('4012345', text)
        self.assertIn('RUN00001.TXT: serial number in line', text)

    def test_too_large(self):
        self.card.journal((A, 'BEGIN', 'F2'))
        self.card.put('UPROBE/RUN00001.TXT', b' ' * (R.LIMIT + 1))
        self.assertIn('RUN00001.TXT was not read', self.card.report())

    def test_nothing(self):
        self.assertIn('no UPROBE', self.card.report())

    def test_photos(self):
        c = self.card
        c.journal(*[(A, tag, 'P%d' % n, 'class=N photos=1') for n in (1, 2, 3, 4) for tag in ('BEGIN', 'END')])
        good = jpeg(64, 48)
        c.put('DCIM/100MSDCF/_DSC0001.JPG', good)
        c.put('DCIM/100MSDCF/_DSC0002.JPG', good[:-50])
        c.put('DCIM/100MSDCF/_DSC0004.JPG', good)
        line = 'P%d %s bytes=%d size=%s layout=6064,4000 even=true exposure=8 shutter=45 store=600 preview=900 layers=%d / untouched\r\n'
        c.put('UPROBE/SHOTS.TXT', line % (1, 'NOT FOUND', 0, '64x48', -1) + line % (1, '100MSDCF/_DSC0001.JPG', len(good), '64x48', 1) + line % (2, '100MSDCF/_DSC0002.JPG', len(good), '64x48', 2)
              + line % (3, 'NOT FOUND', 0, '64x48', -1) + line % (4, '100MSDCF/_DSC0004.JPG', len(good), '6000x4000', 3))
        text = c.report()
        self.assertRegex(self.row(text, 'P1'), 'P1 pass', 'the first try does not count')
        self.assertRegex(self.row(text, 'P2'), 'P2 FAIL 100MSDCF/_DSC0002.JPG DAMAGED')
        self.assertRegex(self.row(text, 'P3'), 'P3 FAIL photo NOT FOUND')
        self.assertRegex(self.row(text, 'P4'), 'P4 FAIL .*ANOTHER FILE')
        self.assertIn('_DSC0001.JPG  whole, 64x48, 0.0 MB.  shutter=45 store=600 preview=900 layers=1', text)
        self.assertRegex(self.row(c.report(read=False), 'P2'), 'P2 pass')


class NewLoop(Made):
    WAY = 'smooth 10.00 ms, worst 11.00, %d / photo 12.00 ms, worst 12.50, %d / noisy 20.00 ms, worst 21.00, %d%s'

    def answer(self, *times, b3='END'):
        self.card.journal((A, 'BEGIN', 'B3'), (A, b3, 'B3', ''), (A, 'BEGIN', 'D4'), (A, 'END', 'D4', ''))
        self.card.run(1, 'BEGIN D4 Loops on chip memory', 'D4 today=' + self.WAY % (1000, 1000, 1000, ''), *['D4 way%d=%s' % (i, self.WAY % t) for i, t in enumerate(times)], 'END D4 ms=9')
        return next(l for l in self.card.report().splitlines() if l.startswith('The new loop'))

    def test_rule(self):
        self.assertIn('Yes, way1: at least 5.0% faster', self.answer((980, 700, 700, ''), (940, 950, 900, '')))
        self.assertIn('No. ', self.answer((980, 700, 700, '')))
        self.assertIn('No. ', self.answer((600, 600, 600, ' OTHER BYTES')))
        self.assertIn('Not decided. B3: FAIL', self.answer((600, 600, 600, ''), b3='FAIL'))

    def test_other_form(self):
        """Times that are written in another way are not guessed at."""
        self.answer()
        self.card.run(1, 'BEGIN D4 Loops on chip memory', 'D4 NOTE something else', 'END D4 ms=9')
        self.assertIn('Its times are in the table', self.card.report())
        self.card.put('UPROBE/BEST001.TXT', '6/1536')
        self.assertIn('D4 chose way 6/1536.', self.card.report())
        self.card.put('UPROBE/BEST002.TXT', 'today')
        self.assertIn('The new loop. No.', self.card.report())

    def test_on_a_photo(self):
        self.card.journal((A, 'BEGIN', 'P4'), (A, 'END', 'P4', ''))
        self.card.run(1, 'BEGIN P4 Time the look on a photo', 'P4 picture-size=6000x4000', 'P4 today to memory 3=rows=4000 ms=800.00', 'P4 way 6/1536 to memory 3=rows=4000 ms=600.00',
                      'P4 today to memory 1=rows=1000 ms=500.00', 'P4 way 6/1536 to memory 1=left out', 'P4 look_ms=610.00', 'P4 NOTE 100MSDCF/_DSC0001.JPG  9 MB', 'END P4 ms=9')
        text = self.card.report()
        self.assertIn('takes 75.0% of today', text)
        self.assertIn('today to memory 1: 2000', text)
        self.assertRegex(self.row(text, 'P4'), 'P4 pass 100MSDCF/_DSC0001.JPG 9 MB .*look_ms=610.00$')
        self.assertNotIn('picture-size', text)


def shots(n, first=1, press=80):
    """What umbraLUT logs for n quick photos."""
    l = []
    for i in range(first, first + n):
        l += ['FREE photo %d press to request ms=20 look=false' % i, 'SHUTTER photo %d status=0 press to exposure ms=%d / app ms=20 camera ms=60 / pressed during live view' % (i, press),
              'FREE put away ms=700 waiting=1 at=0 ready=true', 'LUT LOOK done way=1 ms=1100 chip on 2', 'END storeImage photo %d with NIGHT ms=600' % i,
              'CHECKED DCIM/100MSDCF/_DSC%04d.JPG 9000000 bytes, photo %d with NIGHT' % (i, i)]
    return l


def closed(n):
    return ['RESULT Closing / %d photos / photos=%d without look=0 missed=0' % (n, n), 'Camera closed']


class UmbraLut(Made):
    def test_jpeg(self):
        c = self.card
        c.app(1, 'PLAN JPEG / free kB=20000 cached kB=60000', *shots(4), *closed(4), version='umbraLUT 0.19.1')
        c.app(2, 'PLAN JPEG / free kB=20000 cached kB=60000', 'SPARE needs MB=11 may take MB=30 / free', *shots(1), *closed(1))
        c.app(3, 'PLAN JPEG / free kB=20000 cached kB=60000', *shots(8), 'CHECK of the card ms=45', 'PLAN changes to RAW-LUT, the app starts anew', *closed(8))
        text = c.report()
        self.assertRegex(self.row(text, 'U1'), 'U1 pass umbraLUT 0.20, APP0002, APP0003: 9 photos. Exposure 80 ms, ready 700 ms, look 1100 ms')
        self.assertRegex(self.row(text, 'PC1'), 'PC1 counted 3 logs of umbraLUT look on a photo: 13 x, 1100 ms.*check of the card: 1 x, 45 ms.*memory asked for 1 x, too little 0 x')
        self.assertNotIn('U2', text)

    def test_trouble(self):
        c = self.card
        c.app(1, 'PLAN JPEG / free', *shots(9, press=200), *closed(9))
        self.assertRegex(self.row(c.report(), 'U1'), 'U1 look at it .*slower than expected: exposure')
        c.app(1, 'PLAN JPEG / free', *shots(3), *closed(3))
        self.assertRegex(self.row(c.report(), 'U1'), 'U1 partly')
        c.app(1, 'PLAN JPEG / free', *shots(9), 'BEGIN storeImage photo 9 with NIGHT', whole=False)
        self.assertRegex(self.row(c.report(), 'U1'), 'U1 FAIL APP0001: did not end normally')
        c.app(1, 'PLAN JPEG / free', *shots(9)[:-1], 'NOT CONFIRMED photo 9 / none', *closed(9))
        self.assertRegex(self.row(c.report(), 'U1'), r'U1 FAIL APP0001: 1 x not on the card, 8 of 9 photos seen')

    def raw(self, layers):
        l = []
        for i, k in enumerate(layers, 1):
            l += ['RAW %d NO HEADER IOException / Unknown white balance note' % i] if k is None else ['RAW %d front ms=9 / notes copied=60 enciphered=%d times, white balance 2412 1024 1688 preview=90000 in front' % (i, k)]
            l += ['RAW %d is 100MSDCF/_DSC%04d.ARW bytes=24800000' % (i, i), 'RAW %d with NIGHT complete, table ms=0 look ms=1500 on cores=2 everything ms=2300' % i]
        return l

    def test_layers(self):
        c = self.card
        c.app(1, 'PLAN RAW-LUT / free', *shots(10), *self.raw([1, 2, 3, 4, 5, 6, 7, None, 1, 2]), *closed(10))
        text = c.report()
        self.assertRegex(self.row(text, 'PC2'), 'PC2 climbs .*7=7 8=none 9=1')
        self.assertRegex(self.row(text, 'U2'), 'U2 FAIL APP0001: 1 x RAW without notes')
        c.app(1, 'PLAN RAW-LUT / free', *shots(10), *self.raw([1, 2, 3, 4, 5, 6, 7, 8, 1, 2]), *closed(10))
        text = c.report()
        self.assertRegex(self.row(text, 'U2'), 'U2 pass .*10 ARW, 0 DNG')
        self.assertRegex(self.row(text, 'PC2'), 'PC2 climbs')
        c.app(1, 'PLAN RAW-LUT / free', 'RAW one at a time after ms=1600', *shots(3), *self.raw([1, 1, 1]), *closed(3))
        text = c.report()
        self.assertRegex(self.row(text, 'PC2'), 'PC2 not so')
        self.assertRegex(self.row(text, 'U5'), 'U5 FAIL .*opened 1 x, 1 x with little memory')

    def test_old_logs(self):
        """Logs of older test apps lie in the same folder."""
        self.card.put('A7PROBE/APP0001.TXT', 'Umbra Probe 0.34\r\nanything\r\n')
        self.card.put('A7PROBE/APP0002.TXT', b'\xff\xfe\0\0')
        self.card.put('A7PROBE/README.TXT', 'x')
        self.assertIn('Before you share', self.card.report())


class Rules(unittest.TestCase):
    def test_every_test_has_a_rule(self):
        """Each test of the app is in the list of report.py. B12 was dropped."""
        app = os.path.join(HERE, '..', '..', 'app')
        ids = set()
        for n in os.listdir(app):
            with open(os.path.join(app, n), encoding='utf-8') as f:
                ids |= set(re.findall(r'\bsuper\("([A-Z]\d{1,2})"', f.read()))
        self.assertTrue(ids)
        self.assertEqual(ids - {t for t, _, _ in R.TESTS}, set())


if __name__ == '__main__':
    unittest.main()
