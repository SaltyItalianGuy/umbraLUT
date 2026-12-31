# umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
"""hide.py on made-up lines. All numbers, places and names in here are invented."""
import os, sys, tempfile, unittest
from unittest import mock
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'))
import hide

SECRET = [
    ('Serial\t\t: 00ab12cd34ef5678', '00ab12cd34ef5678', 'serial number'),
    ('12 ms  F2 ro.serialno=4012345', '4012345', 'serial number'),
    ('body serial number 4012345', '4012345', 'serial number'),
    ('179:1|/mnt/sdcard#035344534431364780112233440105ff', '035344534431364780112233440105ff', 'serial number'),
    ('cid=0353445344313647', '0353445344313647', 'serial number'),
    ('3 ms  Media 7712001 / null / log A7PROBE/APP0001.TXT', '7712001', 'card name'),
    ('wlan 00:1A:80:12:34:56 up', '00:1A:80:12:34:56', 'network'),
    ('persist.wifi.ssid=HomeNet;x=1', 'HomeNet', 'network'),
    ('address 192.168.1.20', '192.168.1.20', 'network'),
    ('net.hostname=android-77', 'android-77', 'network'),
    ('write to someone@example.org', 'someone@example.org', 'e-mail'),
    ('gps-latitude=41.123456;gps-longitude=12.654321', '41.123456', 'place'),
    ('at 41.123456, 12.654321', '41.123456, 12.654321', 'place'),
    ('taken at 41.1234 N', '41.1234 N', 'place'),
    ('persist.sys.timezone=Europe/Lisbon', 'Europe/Lisbon', 'place'),
    ('Artist=Jane Example;Model=ILCE-7', 'Jane Example', 'name'),
    (r'from C:\Users\jane\card', 'jane', 'name'),
]
PLAIN = [
    '0007;3f9c21aa;000184233;BEGIN;P3;photo=3 of 11;9d01c2ef',
    '1 ms  F4 sha256=69a732e2aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa',
    '5 ms  LUT PIECES ready ms=12.50 first at 6a400000 last at 6c800000 links=2',
    '5 ms  F8 maps=40000000-40001000 r-xp 00000000 libc.so',
    '6 ms  F7 model name=ARMv7 Processor rev 1 (v7l)',
    '7 ms  P1 memory=6064,4000,6000,4000,0,0,0,50331648',
    '8 ms  F1 PROP_VERSION_FIRMWARE=3.20',
    '9 ms  Media external / null / log UPROBE/RUN00001.TXT',
    '9 ms  D2 ns=412345678901 median 1.2345, 1.3456',
    '9 ms  focus-mode-values=auto,macro;macro=off',
    '9 ms  CHECKED DCIM/100MSDCF/_DSC1234.JPG 9123456 bytes, photo 1 with NIGHT',
    '9 ms  F10 user=null serial=unknown gps=off',
    '9 ms  RESULT Closing / 6 photos / photos=6 without look=0 missed=0',
    '9 ms  Loopback 127.0.0.1',
]


class Hide(unittest.TestCase):
    def test_finds(self):
        for s, secret, kind in SECRET:
            with self.subTest(s):
                clean, kinds = hide.line(s)
                self.assertNotIn(secret, clean)
                self.assertIn(kind, kinds)
                self.assertEqual(len(clean), len(s))
                self.assertEqual(hide.line(clean), (clean, []), 'clean the second time')

    def test_leaves(self):
        for s in PLAIN:
            with self.subTest(s):
                self.assertEqual(hide.line(s), (s, []))

    def test_own_word(self):
        clean, found = hide.text('RUN00001.TXT', 'LOOK Example Town in use\nnothing', hide.own(['example town']))
        self.assertEqual((clean, found), ('LOOK xxxxxxxxxxxx in use\nnothing', [(1, 'your word')]))

    def test_journal(self):
        """A record stays a good record of the same length."""
        def record(text):
            h = '0001;3f9c21aa;000000100;FAIL;F2;' + text
            return (h + ';' + hide.check(h)).ljust(126) + '\r\n'
        clean, found = hide.text('JOUR0001.TXT', record('serial=4012345') + record('fine'))
        self.assertEqual(clean, record('serial=xxxxxxx') + record('fine'))
        self.assertEqual(found, [(1, 'serial number')])
        torn = record('serial=4012345').replace('FAIL', 'FA\0L')
        self.assertNotIn(hide.check(hide.text('JOUR0001.TXT', torn)[0].rstrip().rsplit(';', 1)[0]), hide.text('JOUR0001.TXT', torn)[0])

    def test_folder(self):
        with tempfile.TemporaryDirectory() as d, mock.patch('builtins.print') as p:
            a, b = os.path.join(d, 'UPROBE'), os.path.join(d, 'SHARE')
            os.mkdir(a)
            with open(os.path.join(a, 'RUN00001.TXT'), 'wb') as f:
                f.write(b'1 ms  F2 serial=4012345\r\n2 ms  \xff fine\r\n')
            with open(os.path.join(a, 'PHOTO.JPG'), 'wb') as f:
                f.write(b'x')
            self.assertEqual(hide.main([a, os.path.join(a, 'IN')]), 2)
            self.assertEqual(hide.main([a, b]), 0)
            self.assertEqual(hide.main([a, b]), 2)
            self.assertEqual(os.listdir(b), ['RUN00001.TXT'])
            with open(os.path.join(b, 'RUN00001.TXT'), 'rb') as f:
                self.assertEqual(f.read(), b'1 ms  F2 serial=xxxxxxx\r\n2 ms  \xff fine\r\n')
            with open(os.path.join(a, 'RUN00001.TXT'), 'rb') as f:
                self.assertIn(b'4012345', f.read())
            said = '\n'.join(str(c.args[0]) for c in p.call_args_list if c.args)
            self.assertIn('RUN00001.TXT: serial number in line 1', said)
            self.assertNotIn('4012345', said)


if __name__ == '__main__':
    unittest.main()
