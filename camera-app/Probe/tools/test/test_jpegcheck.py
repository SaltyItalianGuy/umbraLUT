# umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
"""jpegcheck.py on made-up JPEGs, whole ones and ones with every kind of damage. No photo of a camera is in here."""
import io, os, random, struct, sys, tempfile, unittest
from unittest import mock
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'))
import jpegcheck as J

DC = [(4, s) for s in range(12)]
AC = [(2, 0x00)] + [(8, r << 4 | s) for s in range(1, 7) for r in range(16)] + [(16, r << 4 | s) for s in range(7, 11) for r in range(16)] + [(16, 0xf0)]


def table(kind, l):
    """A code table and its codes, short ones first."""
    codes, code, long_ = {}, 0, 0
    for n, v in l:
        code <<= n - long_
        long_ = n
        codes[v] = n, code
        code += 1
    return bytes([kind]) + bytes(sum(1 for n, _ in l if n == i) for i in range(1, 17)) + bytes(v for _, v in l), codes


def part(kind, b):
    return bytes([0xff, kind]) + struct.pack('>H', len(b) + 2) + b


def jpeg(w, h, form=((2, 1), (1, 1), (1, 1)), every=0, seed=1, busy=6):
    """Any values, stored as a camera would store them. busy: how many values a block has."""
    r = random.Random(seed)
    dc, dcs = table(0x00, DC)
    ac, acs = table(0x10, AC)
    if len(form) == 1:
        across, down, units = -(-w // 8), -(-h // 8), [(0, 1)]
    else:
        wide, high = max(f[0] for f in form), max(f[1] for f in form)
        across, down, units = -(-w // (8 * wide)), -(-h // (8 * high)), [(i, f[0] * f[1]) for i, f in enumerate(form)]
    out, bits, have, last = bytearray(), 0, 0, [0] * len(form)

    def put(n, v):
        nonlocal bits, have
        bits, have = bits << n | v, have + n
        while have >= 8:
            have -= 8
            x = bits >> have & 255
            out.append(x)
            if x == 255:
                out.append(0)
        bits &= (1 << have) - 1

    def number(codes, run, v):
        size = abs(v).bit_length()
        put(*codes[run << 4 | size])
        if size:
            put(size, v if v > 0 else v + (1 << size) - 1)

    for n in range(across * down):
        if every and n and n % every == 0:
            put(-have % 8, (1 << -have % 8) - 1)
            out += bytes([0xff, 0xd0 + (n // every - 1) % 8])
            last = [0] * len(form)
        for i, count in units:
            for _ in range(count):
                v = max(-500, min(500, last[i] + r.randint(-60, 60)))
                number(dcs, 0, v - last[i])
                last[i] = v
                k = 1
                for _ in range(r.randint(0, busy)):
                    run = r.choice((0, 0, 0, 1, 2, 15, 20))
                    if k + run > 63:
                        break
                    k += run + 1
                    if run > 15:
                        put(*acs[0xf0])
                        run -= 16
                    number(acs, run, r.choice((-1, 1)) * r.randint(1, 1 << r.randint(0, 9)))
                if k < 64:
                    put(*acs[0])
    put(-have % 8, (1 << -have % 8) - 1)
    frame = struct.pack('>BHHB', 8, h, w, len(form)) + b''.join(bytes([i + 1, f[0] << 4 | f[1], 0]) for i, f in enumerate(form))
    scan = bytes([len(form)]) + b''.join(bytes([i + 1, 0]) for i in range(len(form))) + bytes([0, 63, 0])
    return (b'\xff\xd8' + part(0xe1, b'Exif\0\0made up') + part(0xdb, bytes([0]) + bytes([4] * 64)) + part(0xc0, frame) + part(0xc4, dc + ac)
            + (part(0xdd, struct.pack('>H', every)) if every else b'') + part(0xda, scan) + bytes(out) + b'\xff\xd9')


class Check(unittest.TestCase):
    def setUp(self):
        """Without Pillow, as on a PC that has only Python."""
        p = mock.patch.dict(sys.modules, {'PIL': None})
        p.start()
        self.addCleanup(p.stop)

    def damaged(self, b, why):
        with self.assertRaisesRegex(J.Damaged, why):
            J.check(b)

    def test_whole(self):
        for w, h in (624, 416), (160, 111), (17, 9), (1, 1):
            for form in ((2, 1), (1, 1), (1, 1)), ((2, 2), (1, 1), (1, 1)), ((1, 1), (1, 1), (1, 1)), ((1, 1),), ((2, 2),):
                for every in 0, 1, 7:
                    with self.subTest(size=(w, h), form=form, every=every):
                        self.assertEqual(J.check(jpeg(w, h, form, every, w + every)), (w, h, ''))

    def test_full_blocks(self):
        """Blocks that end with their 64th value have no mark for the end."""
        self.assertEqual(J.check(jpeg(320, 200, busy=200)), (320, 200, ''))

    def test_cut(self):
        b = jpeg(624, 416)
        start = b.index(b'\xff\xda') + 14
        r = random.Random(3)
        for at in [r.randrange(start, len(b) - 3) for _ in range(30)]:
            self.damaged(b[:at], 'cut off near row')
        self.damaged(b[:-2], 'has no end, but all rows are there')
        self.damaged(b[:start - 20], 'cut off|no end')
        self.damaged(b[:3], 'no end')
        self.damaged(b'', 'no JPEG')

    def test_cut_row(self):
        b = jpeg(624, 416)
        start = b.index(b'\xff\xda') + 14
        with self.assertRaises(J.Damaged) as e:
            J.check(b[:start + (len(b) - start) // 2])
        self.assertAlmostEqual(int(str(e.exception).split()[-1]), 208, delta=24)

    def test_foreign_bytes(self):
        """4 KB that are empty, foreign or missing, as from a bad place on a card."""
        b = jpeg(624, 416, busy=20)
        start = b.index(b'\xff\xda') + 14
        r = random.Random(4)
        for _ in range(20):
            at = r.randrange(start, len(b) - 5000)
            self.damaged(b[:at] + bytes(4096) + b[at + 4096:], 'row|part')
            self.damaged(b[:at] + r.randbytes(4096) + b[at + 4096:], 'row|part|byte')
            self.damaged(b[:at] + b[at + 4096:], 'row')

    def test_stretch_missing(self):
        b = jpeg(320, 200, every=20)
        a, c = b.index(b'\xff\xd1'), b.index(b'\xff\xd2')
        self.damaged(b[:a] + b[c:], 'a stretch is missing near row')

    def test_behind(self):
        b = jpeg(160, 104)
        self.assertEqual(J.check(b + bytes(700))[2], '700 empty bytes behind it')
        self.assertEqual(J.check(b + bytes(100) + jpeg(32, 24))[2], 'a small picture 32x24 behind it, whole')
        self.assertEqual(J.check(b + bytes(range(1, 33)) + b'\0' + jpeg(32, 24)[1:] + bytes(9))[2], 'a small picture 32x24 behind it, whole')
        self.assertIn('behind it that cut off', J.check(b + jpeg(320, 240)[:-900])[2])
        self.assertEqual(J.check(b + b'something')[2], '9 unknown bytes behind it')

    def test_other_files(self):
        self.damaged(b'\x89PNG' + bytes(100), 'no JPEG')
        b = jpeg(16, 16)
        self.damaged(b.replace(b'\xff\xc0', b'\xff\xc2', 1), 'form')
        self.damaged(b.replace(b'\xff\xc4', b'\xff\xe4', 1), 'table is missing')
        self.damaged(b[:b.index(b'\xff\xda')] + b'\xff\xd9', 'before the picture')

    def test_pillow(self):
        with mock.patch.dict(sys.modules):
            del sys.modules['PIL']
            try:
                from PIL import Image
            except ImportError:
                self.skipTest('Pillow is not installed')
            self.assertEqual(J.check(jpeg(624, 416))[:2], (624, 416))
            o = io.BytesIO()
            Image.effect_noise((333, 222), 60).convert('RGB').save(o, 'JPEG', quality=97, optimize=True)
            self.assertEqual(J.check(o.getvalue()), (333, 222, ''))

    def test_files(self):
        with tempfile.TemporaryDirectory() as d:
            for n, b in ('GOOD0001.JPG', jpeg(64, 48)), ('BAD00001.JPG', jpeg(64, 48)[:-60]):
                with open(os.path.join(d, n), 'wb') as f:
                    f.write(b)
            with mock.patch('builtins.print') as p:
                self.assertEqual(J.main([d]), 1)
                self.assertEqual(J.main([os.path.join(d, 'GOOD0001.JPG')]), 0)
            said = '\n'.join(c.args[0] for c in p.call_args_list if c.args)
            self.assertIn('BAD00001.JPG  DAMAGED', said)
            self.assertIn('GOOD0001.JPG  whole, 64x48', said)


if __name__ == '__main__':
    unittest.main()
