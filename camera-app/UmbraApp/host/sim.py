# umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
"""Runs the simulation (build.ps1 -Simulation) through fixed scenarios in an Android 2.3.3 emulator and checks each one.
python host/sim.py ADB [--apk build/mock/Umbra.apk] [--looks host/looks] [--only name,name] [--out folder]
It only ever talks to an emulator, never to a camera. It says nothing about speed, colours or freezes on a real a7."""
import argparse, re, subprocess, sys, time
from pathlib import Path

here = Path(__file__).resolve().parent
ap = argparse.ArgumentParser()
ap.add_argument('adb'); ap.add_argument('--apk', default=str(here.parent / 'build/mock/Umbra.apk')); ap.add_argument('--looks', default=str(here / 'looks'))
ap.add_argument('--package', default='cam.umbra.appsim'); ap.add_argument('--activity', default='cam.umbra.intercept.SimMain'); ap.add_argument('--prefs', default='umbra')
ap.add_argument('--folder', default='UMBRA'); ap.add_argument('--action', default='umbra.sim'); ap.add_argument('--only', default=''); ap.add_argument('--out', default='build/sim'); ap.add_argument('--port', type=int, default=5554)
a = ap.parse_args(); out = Path(a.out); out.mkdir(parents=True, exist_ok=True)
SHUTTER, BIN = 518, 595


def adb(*args, limit=60, tries=3):
    for left in range(tries - 1, -1, -1):
        try:
            return subprocess.run([a.adb, '-s', f'emulator-{a.port}', *args], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, stdin=subprocess.DEVNULL, timeout=limit).stdout.decode('utf-8', 'replace').replace('\r', '')
        except subprocess.TimeoutExpired:
            if not left: raise


sh = lambda s, **k: adb('shell', s, **k)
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
    ('cancel', (0, 0, 0), 'CANCEL', [1], 0, 0, 1, ''),
]
only = set(filter(None, a.only.split(',')))
start = lambda: sh(f'am start -n {a.package}/{a.activity}')


def tell(extra):
    # The broadcast never comes back when the process that gets it ends meanwhile, and adb hangs now and then.
    try: sh(f'am broadcast -a {a.action} {extra}', tries=1, limit=25)
    except subprocess.TimeoutExpired: pass


press = lambda code: tell(f'--ei turn {code}')


def fresh(plan, flags):
    sh(f'am force-stop {a.package}'); [sh(f'kill -9 {p[1]}') for p in running()]
    sh('rm /sdcard/A7PROBE/*; rm /sdcard/DCIM/100MSDCF/*; rm /sdcard/DCIM/999TESTS/*'); adb('logcat', '-c')
    for f in flags.split(): sh(f'echo x > /sdcard/A7PROBE/{f}')
    prefs(*map(bool, plan))


def finish(name, bad, what):
    text = log(); cat = adb('logcat', '-d', '-v', 'time')
    (out / f'{name}.log').write_text(text, encoding='utf-8'); (out / f'{name}.logcat').write_text(cat, encoding='utf-8')
    for l in cat.splitlines():
        if 'FATAL' in l or 'E/MOCK' in l: bad.append(l[19:200])
    for l in text.splitlines():
        if re.search(r'WATCH|LITTLE MEMORY|NOT CONFIRMED|CRASH in', l): bad.append(l.strip()[:160])
    left = [p[-1] for p in running() if ':' in p[-1]]  # the first process may stay, Android keeps it empty
    if left: bad.append('second process left: ' + ' '.join(left))
    print(f'{"FAIL" if bad else "PASS"} {name}: {what}' + ''.join('\n     ' + b for b in dict.fromkeys(bad)), flush=True)
    return not bad


def armed(want, limit=60):
    """Waits until the camera is open in this way of shooting. Returns what the app says about itself, or None."""
    end = time.time() + limit
    while time.time() < end:
        tell('--ez state true'); time.sleep(1)
        l = [x for x in adb('logcat', '-d', '-s', 'SIM').splitlines() if ' STATE ' in x]
        if l and 'armed=true' in l[-1] and f'mode={want} ' in l[-1]: return l[-1]
    return None


def change(w):
    # Asked again when adb lost the first time. For the way that is already there nothing happens.
    for _ in range(3):
        tell(f'--ei way {w}'); l = armed(WAYS[w], 40)
        if l: return l
    return None


WAYS = ('JPEG', 'RAW+JPEG', 'RAW-LUT'); ROWS = (1500, 750, 850)


def switch():
    """Six changes of the way of shooting. Each process has to go when the next one is there."""
    bad = []; fresh((0, 0, 0), ''); start()
    if not armed(WAYS[0], 90): bad.append('never ready')
    for w in (1, 2, 0, 1, 2, 0):
        l = change(w)
        if not l: bad.append(f'{WAYS[w]} not ready after a change'); break
        time.sleep(5); l = armed(WAYS[w]) or l; n = len(re.findall(r' / \d+ ', l.split('processes')[-1]))
        if n != 1: bad.append(f'{n} processes in {WAYS[w]}')
        if f'rows={ROWS[w]} ' not in l: bad.append(f'{WAYS[w]} has ' + re.search(r'rows=\d+', l)[0])
    change(2); tell('--ez leave true'); time.sleep(8)
    return finish('switch', bad, 'seven changes of mode')


def reopen():
    """Closing and opening at once, five times, once after a change of mode."""
    bad = []; fresh((0, 0, 0), ''); start(); want = 0
    for i in range(5):
        if not armed(WAYS[want], 90): bad.append(f'not ready at start {i + 1}'); break
        if i == 2:
            want = 2
            if not change(2): bad.append('RAW-LUT not ready'); break
        tell('--ez leave true'); start()
    armed(WAYS[want], 90); tell('--ez leave true'); time.sleep(8)
    return finish('reopen', bad, 'five times closed and opened')


def early():
    """The camera takes the screen away while the app still opens it, which takes 3 s here."""
    bad = []; fresh((0, 0, 0), 'SLOWCAM')
    for i in range(4): start(); time.sleep(1 + i); sh('input keyevent 3'); time.sleep(12)
    text = log(); n = text.count('Camera closed') + text.count('OPENING stopped'); opened = adb('logcat', '-d', '-s', 'MOCK').count('camera opened')
    for f in sh('ls /sdcard/A7PROBE').split():
        if f.startswith('APP0') and 'BEGIN CameraSequence.open' in sh(f'cat /sdcard/A7PROBE/{f}').partition('PAUSE by the camera')[2]: bad.append(f'{f}: the camera was opened after the pause')
    return finish('early', bad, f'4 starts, camera opened {opened} times, closed or stopped {n} times')


def taken():
    """The camera has no room for a second undeveloped photo. The app has to say so and give the camera back."""
    bad = []; fresh((1, 0, 0), 'TWORAW'); start()
    if not until('Camera closed', 90): bad.append('the camera was not closed')
    if 'image memory is taken' not in log(): bad.append('no reason in the log')
    return finish('taken', bad, 'stops with a reason')


def builtin():
    """A card without looks. The app copies its own ones and uses them at once, also in RAW-LUT."""
    good = []
    for name, plan, raws in (('builtin-jpeg', (0, 0, 0), 0), ('builtin-lut', (1, 1, 0), 1)):
        sh(f'rm /sdcard/{a.folder}/*'); good.append(run(name, plan, '', [1], 1, raws, 0, 'BUILT-IN looks copied: GOLD55'))
    return all(good)


def run(name, plan, flags, presses, jpegs, raws, plain, words):
    bad = []; fresh(plan, flags); start()
    if not until('START ready for a photo', 90): bad.append('never ready')
    else:
        for n in presses:
            for _ in range(n): press(SHUTTER); time.sleep(.3)
            time.sleep(6)
        press(BIN)
        if not until('Camera closed', 60):
            press(BIN)
            if not until('Camera closed', 25 * sum(presses)): bad.append('the camera was not closed')
        time.sleep(5)
    text = log()
    files = sh('ls /sdcard/DCIM/999TESTS').split(); j = [f for f in files if f.endswith('.JPG')]; r = [f for f in files if f.endswith(('.ARW', '.DNG'))]; rest = sorted(set(files) - set(j) - set(r))
    # A press without room is ignored, the emulator is slow and adb can lose a press. So what counts is what the app says it heard.
    m = re.search(r'photos=(\d+) without look=(\d+) missed=(\w+)', text); shots = int(m[1]) if m else -1; ignored = len(re.findall('press ignored|press dropped|KEY old', text)); heard = len(re.findall(rf'KEY {SHUTTER}/0 ', text))
    if shots + ignored < heard and name != 'cancel' or not heard or shots * 2 < min(heard, jpegs): bad.append(f'{shots} photos taken, {ignored} presses without a photo, {heard} presses')
    if len(j) != shots: bad.append(f'{len(j)} JPEGs, {shots} photos')
    if len(r) != (shots if raws else 0): bad.append(f'{len(r)} RAW files, {shots} photos')
    if rest: bad.append('left over ' + ' '.join(rest))
    if words and words not in text: bad.append(f'no "{words}" in the log')
    if m and int(m[2]) and not plain: bad.append(m[2] + ' photos without the look')
    if m and m[3] != 'false' and name != 'cancel': bad.append('a photo was missed')
    return finish(name, bad, f'{len(j)} JPEG, {len(r)} RAW, {ignored} presses without a photo')


if a.apk != '-': print(adb('install', '-r', a.apk, limit=200).strip().splitlines()[-1])
sh(f'mkdir /sdcard/DCIM; mkdir /sdcard/DCIM/100MSDCF; mkdir /sdcard/A7PROBE; mkdir /sdcard/{a.folder}')
there = sh(f'ls /sdcard/{a.folder}').split()
for f in sorted(Path(a.looks).glob('GOLD*')):
    if f.name not in there: adb('push', str(f), f'/sdcard/{a.folder}/{f.name}', limit=200)
done = [run(*s) for s in ALL if not only or s[0] in only] + [f() for f in (switch, reopen, early, taken, builtin) if not only or f.__name__ in only]
print(f'{sum(done)} of {len(done)} scenarios pass'); sys.exit(not all(done))
