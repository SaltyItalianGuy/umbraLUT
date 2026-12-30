# Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
"""Makes web/dist/installer.zip from desktop/dist/installer.zip without parts of Python that the installer cannot reach, so the download is smaller.
Every name below is checked: when any packed code outside the list imports it, even inside a function, this stops.
Usage: .venv\\Scripts\\python web\\helper\\trim.py   (from the main folder)"""
import dis, io, marshal, os, subprocess, tempfile, zipfile
DROP = '''unittest sqlite3 curses msilib distutils wsgiref turtle doctest pdb pickletools nntplib mailbox telnetlib tomllib zoneinfo
cProfile profile pstats trace cgi cgitb antigravity this'''.split()
FINE = {('doctest', 'heapq'), ('doctest', 'pickle'), ('pdb', 'doctest')}  # self tests, never used here
TESTS = 'ecdsa/test_'
here = os.path.dirname(os.path.abspath(__file__)); src = os.path.join(here, '../../desktop/dist/installer.zip'); out = os.path.join(here, '../dist/installer.zip')
z = zipfile.ZipFile(src); lib = zipfile.ZipFile(io.BytesIO(z.read('python312.zip')))
top = lambda n: n.split('/')[0].split('.')[0]
def imports(code):
 for i in dis.get_instructions(code):
  if i.opname == 'IMPORT_NAME': yield i.argval
 for c in code.co_consts:
  if hasattr(c, 'co_code'): yield from imports(c)
code = {n[:-4].replace('/', '.').removesuffix('.__init__'): marshal.loads(lib.read(n)[16:]) for n in lib.namelist() if n.endswith('.pyc')}
app = {n: compile(z.read(n), n, 'exec') for n in z.namelist() if n.endswith('.py') and not n.startswith(TESTS)}
# From the installer's own files, follow every import that is possible.
seen, todo = set(), [i for c in app.values() for i in imports(c)] + ['encodings', 'site', 'runpy', 'codecs', 'io', 'os', 'zipimport', 'importlib']
while todo:
 t = top(todo.pop())
 if t in seen or t in DROP: 
  seen.add(t); continue
 seen.add(t); todo += [i for n, c in code.items() if n.split('.')[0] == t for i in imports(c)]
bad = {(d, n) for d in DROP for n, c in {**code, **app}.items() if n in app or top(n) in seen and top(n) not in DROP if d in {top(i) for i in imports(c)}} - FINE
if bad: raise SystemExit('Still used: %s' % sorted(bad))
new = io.BytesIO()
with zipfile.ZipFile(new, 'w', zipfile.ZIP_STORED) as k:
 for n in lib.namelist():
  if top(n) not in DROP: k.writestr(zipfile.ZipInfo(n), lib.read(n))
with zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED, compresslevel=9) as k:
 for n in z.namelist():
  if n.startswith(TESTS): continue
  i = zipfile.ZipInfo(n); i.compress_type = zipfile.ZIP_DEFLATED; k.writestr(i, new.getvalue() if n == 'python312.zip' else z.read(n))
print(os.path.getsize(src), '->', os.path.getsize(out))


# The installer must still start with the packed Python. This never looks for a camera. The same check as in desktop/installer/pack.py.
with tempfile.TemporaryDirectory() as t:
 with zipfile.ZipFile(out) as k: k.extractall(t)
 check = "import sys; sys.path.insert(0, sys.argv[1]); import install; install.contexts(); s = install.Server('x', sys.argv[1] + '/certs/localtest.me.pem', port=0); print('starts')"
 r = subprocess.run([os.path.join(t, 'python.exe'), '-B', '-c', check, t], capture_output=True, text=True, cwd=t, env={k: v for k, v in os.environ.items() if not k.startswith('PYTHON')})
if r.stdout.strip() != 'starts': os.remove(out); raise SystemExit('The smaller installer does not start: ' + r.stdout + r.stderr)
print('It starts')
