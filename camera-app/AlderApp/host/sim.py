# umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
"""Runs the simulation (build.ps1 -Simulation) through fixed scenarios in an Android 2.3.3 emulator and checks each one.
python host/sim.py ADB [--apk build/mock/Alder.apk] [--looks host/looks] [--only name,name] [--out folder]
It only ever talks to emulator-5554, never to a camera. It says nothing about speed, colours or freezes on a real a7."""
import argparse, re, subprocess, sys, time
from pathlib import Path

here = Path(__file__).resolve().parent
ap = argparse.ArgumentParser()
ap.add_argument('adb'); ap.add_argument('--apk', default=str(here.parent / 'build/mock/Alder.apk')); ap.add_argument('--looks', default=str(here / 'looks'))
ap.add_argument('--package', default='cam.alder.appsim'); ap.add_argument('--activity', default='cam.alder.intercept.SimMain'); ap.add_argument('--prefs', default='alder')
ap.add_argument('--folder', default='ALDER'); ap.add_argument('--action', default='alder.sim'); ap.add_argument('--only', default=''); ap.add_argument('--out', default='build/sim')
a = ap.parse_args(); out = Path(a.out); out.mkdir(parents=True, exist_ok=True)
SHUTTER, BIN = 518, 595


def adb(*args, limit=60, tries=3):
    for left in range(tries - 1, -1, -1):
        try:
            return subprocess.run([a.adb, '-s', 'emulator-5554', *args], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, stdin=subprocess.DEVNULL, timeout=limit).stdout.decode('utf-8', 'replace').replace('\r', '')
        except subprocess.TimeoutExpired:
            if not left: raise


sh = lambda s, **k: adb('shell', s, **k)
press = lambda code, times=1: sh(f'am broadcast -a {a.action} --ei turn {code} --ei times {times}', tries=1, limit=90)
log = lambda: re.sub(r'\n[ \0]*\n+', '\n', sh('cat /sdcard/A7PROBE/APP*.TXT').replace('\0', ' '))
running = lambda: [l.split() for l in sh('ps').splitlines() if a.package in l]


def until(what, limit, text=log):
    end = time.time() + limit
    while time.time() < end:
        t = text()
        if re.search(what, t): return t
        time.sleep(1)
    return None


def prefs(raw, lut, dng, look='GOLD200.ALT'):
    b = lambda k, v: f"<boolean name='{k}' value='{str(v).lower()}'/>"
    xml = "<?xml version='1.0' encoding='utf-8'?><map>" + b('setup', True) + b('raw', raw) + b('rawlut', lut) + b('dng', dng) + b('preview', True) + f"<string name='rawwhite'>daylight,0</string><string name='look'>{look}</string></map>"
    d = f'/data/data/{a.package}/shared_prefs'; f = out / 'prefs.xml'; f.write_text(xml, encoding='ascii')
    sh(f'mkdir {d}'); adb('push', str(f), f'{d}/{a.prefs}.xml'); sh(f'chmod 777 {d}; chmod 666 {d}/{a.prefs}.xml')


# name, (raw, rawlut, dng), flags, presses at a time, JPEGs, RAW files, may lose the look, words the log must have
ALL = [
    ('jpeg1', (0, 0, 0), '', [1], 1, 0, 0, ''),
    ('jpeg6', (0, 0, 0), '', [6], 6, 0, 0, 'ORDER six quick photos'),
    ('jpeg6-6', (0, 0, 0), '', [6, 6], 12, 0, 0, ''),
    ('raw6', (1, 0, 0), '', [6], 6, 6, 0, 'ORDER'),
    ('lut-arw10', (1, 1, 0), '', [1, 2, 5, 2], 10, 10, 0, 'RAW-LUT'),
    ('lut-dng3', (1, 1, 1), '', [3], 3, 3, 0, 'RAW-LUT'),
    ('slow-save', (0, 0, 0), 'SLOWSAVE', [6], 6, 0, 0, ''),
    ('late-jpeg', (0, 0, 0), 'LATEJPEG', [3], 3, 0, 0, ''),
    ('no-dsp', (0, 0, 0), 'NOPIECES', [2], 2, 0, 1, ''),
    ('fail-pour', (0, 0, 0), 'FAILPOUR', [4], 4, 0, 1, ''),
    ('bad-piece', (0, 0, 0), 'BADPIECE', [2], 2, 0, 1, ''),
    ('two-raw', (1, 0, 0), 'TWORAW', [3], 3, 3, 1, ''),
    ('cancel', (0, 0, 0), 'CANCEL', [1], 0, 0, 1, ''),
]
only = set(filter(None, a.only.split(',')))


def run(name, plan, flags, presses, jpegs, raws, plain, words):
    bad = []
    sh(f'am force-stop {a.package}'); [sh(f'kill -9 {p[1]}') for p in running()]
    sh('rm /sdcard/A7PROBE/*; rm /sdcard/DCIM/100MSDCF/*; rm /sdcard/DCIM/999TESTS/*'); adb('logcat', '-c')
    for f in flags.split(): sh(f'echo x > /sdcard/A7PROBE/{f}')
    prefs(*map(bool, plan)); sh(f'am start -n {a.package}/{a.activity}')
    if not until('START ready for a photo', 90): bad.append('never ready')
    else:
        sent = 0
        for n in presses:
            for _ in range(n): press(SHUTTER); time.sleep(.3)
            sent += n; time.sleep(6)
        press(BIN)
        if not until(r'Camera closed', 60 + 25 * sum(presses)): bad.append('the camera was not closed')
        time.sleep(5)
    text = log(); cat = adb('logcat', '-d', '-v', 'time')
    (out / f'{name}.log').write_text(text, encoding='utf-8'); (out / f'{name}.logcat').write_text(cat, encoding='utf-8')
    files = sh('ls /sdcard/DCIM/999TESTS').split(); j = [f for f in files if f.endswith('.JPG')]; r = [f for f in files if f.endswith(('.ARW', '.DNG'))]; rest = sorted(set(files) - set(j) - set(r))
    # A press without room is ignored, and the emulator is slow. So what counts is what the app says it took.
    m = re.search(r'photos=(\d+) without look=(\d+) missed=(\w+)', text); shots = int(m[1]) if m else -1; ignored = text.count('press ignored')
    if shots + ignored < jpegs or shots * 3 < jpegs * 2: bad.append(f'{shots} photos taken, {ignored} presses ignored, {jpegs} presses')
    if len(j) != shots: bad.append(f'{len(j)} JPEGs, {shots} photos')
    if len(r) != (shots if raws else 0): bad.append(f'{len(r)} RAW files, {shots} photos')
    if rest: bad.append('left over ' + ' '.join(rest))
    for l in cat.splitlines():
        if 'FATAL' in l or 'E/MOCK' in l: bad.append(l[19:200])
    for l in text.splitlines():
        if re.search(r'WATCH|LITTLE MEMORY|NOT CONFIRMED', l): bad.append(l.strip()[:160])
    if words and words not in text: bad.append(f'no "{words}" in the log')
    if m and int(m[2]) and not plain: bad.append(m[2] + ' photos without the look')
    if m and m[3] != 'false': bad.append('a photo was missed')
    left = [p[-1] for p in running() if ':' in p[-1]]  # the first process may stay, Android keeps it empty
    if left: bad.append('second process left: ' + ' '.join(left))
    print(f'{"FAIL" if bad else "PASS"} {name}: {len(j)} JPEG, {len(r)} RAW, {ignored} ignored' + ''.join('\n     ' + b for b in dict.fromkeys(bad)), flush=True)
    return not bad


if a.apk != '-': print(adb('install', '-r', a.apk, limit=200).strip().splitlines()[-1])
sh(f'mkdir /sdcard/DCIM; mkdir /sdcard/DCIM/100MSDCF; mkdir /sdcard/A7PROBE; mkdir /sdcard/{a.folder}')
there = sh(f'ls /sdcard/{a.folder}').split()
for f in sorted(Path(a.looks).glob('GOLD*')):
    if f.name not in there: adb('push', str(f), f'/sdcard/{a.folder}/{f.name}', limit=200)
done = [run(*s) for s in ALL if not only or s[0] in only]
print(f'{sum(done)} of {len(done)} scenarios pass'); sys.exit(not all(done))
