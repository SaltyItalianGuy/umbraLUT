# Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
"""Makes dist/installer.zip: the install code with the Python it needs, so nobody has to install Python.
The program files are the signed ones from python.org. Usage: .venv\\Scripts\\python desktop\\installer\\pack.py, with the packages in requirements.txt"""
import glob, io, os, py_compile, subprocess, sys, tempfile, zipfile
import comtypes.client
here = os.path.dirname(os.path.abspath(__file__)); out = os.path.join(here, '..', 'dist', 'installer.zip')
base, site = sys.base_prefix, os.path.join(sys.prefix, 'Lib', 'site-packages')
for dll in ('PortableDeviceApi.dll', 'PortableDeviceTypes.dll'): comtypes.client.GetModule(dll)  # the generated wrappers go along
files = {}
def add(path, name): files[name.replace('\\', '/')] = path
def tree(top, name, skip=(), into=files):
 for d, dirs, fs in os.walk(top):
  dirs[:] = sorted(x for x in dirs if x != '__pycache__' and x not in skip)
  for f in sorted(fs):
   if f.endswith(('.py', '.pyd')): into[os.path.join(name, os.path.relpath(os.path.join(d, f), top)).replace('\\', '/')] = os.path.join(d, f)
v = '%d%d' % sys.version_info[:2]
for f in ('python.exe', 'python%s.dll' % v, 'python3.dll', 'vcruntime140.dll', 'vcruntime140_1.dll'): add(os.path.join(base, f), f)
for f in ('_ctypes.pyd', '_socket.pyd', 'select.pyd', 'unicodedata.pyd', '_queue.pyd', '_uuid.pyd', '_decimal.pyd', 'pyexpat.pyd', 'libffi-8.dll'): add(os.path.join(base, 'DLLs', f), f)
std = {}
tree(os.path.join(base, 'Lib'), '', ('site-packages', 'test', 'idlelib', 'tkinter', 'turtledemo', 'ensurepip', 'lib2to3', 'pydoc_data', 'venv'), std)
for p, skip in (('Cryptodome', ('SelfTest',)), ('tlslite', ()), ('ecdsa', ()), ('comtypes', ('test',))): tree(os.path.join(site, p), p, skip)
add(os.path.join(site, 'six.py'), 'six.py'); add(os.path.join(site, 'win32', 'win32file.pyd'), 'win32file.pyd'); add(os.path.join(site, 'pywin32_system32', 'pywintypes%s.dll' % v), 'pywintypes%s.dll' % v)
tree(os.path.join(here, 'pmca'), 'pmca'); add(os.path.join(here, 'install.py'), 'install.py'); add(os.path.join(here, 'certs', 'localtest.me.pem'), 'certs/localtest.me.pem')

lib = io.BytesIO()
with zipfile.ZipFile(lib, 'w', zipfile.ZIP_STORED) as z:
 for n, p in sorted(std.items()):
  if n.endswith('.py'):
   py_compile.compile(p, here + '/tmp.pyc', dfile=n, doraise=True, invalidation_mode=py_compile.PycInvalidationMode.UNCHECKED_HASH)
   with open(here + '/tmp.pyc', 'rb') as f: z.writestr(zipfile.ZipInfo(n + 'c'), f.read())
os.remove(here + '/tmp.pyc')

root = os.path.join(here, '..', '..')
licences = [('umbraLUT', os.path.join(root, 'NOTICE.md')), ('Credits', os.path.join(root, 'CREDITS.md')), ('Sony-PMCA-RE by ma1co, which does the installing. Changed for Umbra Studio: only the parts for installing an app are left.', os.path.join(here, 'pmca', 'LICENSE.txt'))]
def lic(title, pattern):
 found = sorted(p for p in glob.glob(os.path.join(site, pattern), recursive=True) if os.path.isfile(p))
 assert found, pattern
 for p in found: licences.append((title, p))
licences.append(('Python', os.path.join(base, 'LICENSE.txt')))
lic('PyCryptodome', 'pycryptodomex-*.dist-info/LICENSE*'); lic('tlslite-ng', 'tlslite_ng-*.dist-info/LICENSE*'); lic('ecdsa', 'ecdsa-*.dist-info/LICENSE*'); lic('six', 'six-*.dist-info/LICENSE*')
lic('comtypes', 'comtypes-*.dist-info/licenses/**/*'); lic('pywin32', 'pywin32-3*.dist-info/licenses/**/win32/*icen*')
licences.append(('GNU General Public License, version 3, for umbraLUT and Umbra Studio', os.path.join(root, 'LICENSE')))
text = '\n\n'.join('%s\n%s\n\n%s' % (t, '=' * min(len(t), 40), open(p, encoding='utf-8', errors='replace').read().strip()) for t, p in licences)
os.makedirs(os.path.dirname(out), exist_ok=True)
with zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED, compresslevel=9) as z:
 def put(n, data): i = zipfile.ZipInfo(n); i.compress_type = zipfile.ZIP_DEFLATED; z.writestr(i, data)
 for n, p in sorted(files.items()):
  with open(p, 'rb') as f: put(n, f.read())
 put('python%s.zip' % v, lib.getvalue())
 put('python%s._pth' % v, 'python%s.zip\n.\n' % v)  # only its own files, never the PC's Python
with open(os.path.join(os.path.dirname(out), 'licences.txt'), 'w', encoding='utf-8', newline='\n') as f: f.write(text)
print(len(files), 'files,', os.path.getsize(out) // 1024, 'KB, licences for', [t.split(',')[0] for t, _ in licences])

# Everything install.py needs must be inside. This loads all of it with the packed Python, and never looks for a camera.
with tempfile.TemporaryDirectory() as t:
 with zipfile.ZipFile(out) as z: z.extractall(t)
 check = "import sys; sys.path.insert(0, sys.argv[1]); import install; install.contexts(); s = install.Server('x', sys.argv[1] + '/certs/localtest.me.pem', port=0); print('starts')"
 r = subprocess.run([os.path.join(t, 'python.exe'), '-B', '-c', check, t], capture_output=True, text=True, cwd=t, env={k: v for k, v in os.environ.items() if not k.startswith('PYTHON')})
if r.stdout.strip() != 'starts':
 os.remove(out)
 raise SystemExit('The packed installer does not start:\n' + r.stdout + r.stderr)
print('The packed installer starts')
