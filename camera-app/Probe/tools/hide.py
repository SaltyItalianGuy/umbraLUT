# umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
"""python -B hide.py FOLDER NEW_FOLDER [--word NAME] ...

Before a log is shared: copies the text files of UPROBE or A7PROBE into a new folder and puts x in the place of serial numbers, places, network
names and e-mail addresses. Says in which line it found what, but never the thing itself. --word hides a word of your own, such as your name or
your town. The originals stay as they are. It knows common forms only, so look through the copies before you share them.
"""
import os, re, sys, zlib
from pathlib import Path

LIMIT = 1 << 20
# A name that ends in one of these, then = or : and the value.
KEYS = (
    ('serial number', r'serial(?:[ ._-]?(?:number|no|nr))?|imei|imsi|iccid|meid|android[._-]?id|device[._-]?id|unique[._-]?id|cid'),
    ('place', r'gps[\w.-]*|latitude|longitude|altitude|location|city|country|timezone|time zone'),
    ('network', r'ssid|bssid|mac|mac[._-]?addr(?:ess)?|hostname|psk|password|passphrase'),
    ('name', r'user|username|user[._-]?name|owner|artist|author|copyright'),
)
# Nothing personal, whatever the name says.
EMPTY = re.compile(r'(?i)(?:null|none|unknown|true|false|yes|no|on|off|0+|-1|x+)$')
WORD = r'[^\s;=]+(?![^\s;=]*=)'
VALUE = {'name': WORD + '(?: +' + WORD + ')*'}  # A name has spaces in it.
FORMS = [(kind, re.compile(r'(?i)(?<![a-z0-9])(?:[\w-]+[._-])*(?:%s)["\']?\s*[=:]\s*["\']?(%s)' % (keys, VALUE.get(kind, r'[^\s;,"\'|]+')))) for kind, keys in KEYS]
FORMS += [(kind, re.compile(form)) for kind, form in (
    ('serial number', r'(?i)\bserial(?: (?:number|no\.?|nr\.?))? #?(\w*\d\w{4,})'),
    ('serial number', r'(?i)(?<!md5)(?<!md5[ =:])(?<![0-9a-z])([0-9a-f]{32})(?![0-9a-z])'),  # The number of a card.
    ('serial number', r'(?i)(?<![0-9a-z-])([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})(?![0-9a-z-])'),
    ('serial number', r'(?<![\w.])(\d{15})(?![\w.])'),  # A telephone's.
    ('card name', r'^(?:\d+ ms  )?Media (?!external |null )(.+?) / '),
    ('network', r'(?i)(?<![0-9a-f:-])((?:[0-9a-f]{2}([:-]))(?:[0-9a-f]{2}\2){4}[0-9a-f]{2})(?![0-9a-f:-])'),
    ('network', r'(?<![\w.])((?!127\.|0\.0\.0\.0)(?:(?:25[0-5]|2[0-4]\d|1?\d?\d)\.){3}(?:25[0-5]|2[0-4]\d|1?\d?\d))(?![\w.])'),
    ('e-mail', r'([\w.+-]+@[\w-]+\.[\w.-]*\w)'),
    ('place', r'(?<![\w.])([-+]?\d{1,3}\.\d{5,}\s*[,;/ ]\s*[-+]?\d{1,3}\.\d{5,})(?![\w.])'),
    ('place', r'(?<![\w.])(\d{1,3}(?:\.\d+)?\s*(?:\u00b0|deg)\s*(?:\d{1,2}(?:\.\d+)?\s*[\'\u2032]\s*)?(?:\d{1,2}(?:\.\d+)?\s*["\u2033]\s*)?[NSEW]?)(?!\w)'),
    ('place', r'(?<![\w.])(\d{1,3}\.\d{3,}\s*[NSEW])(?!\w)'),
    ('place', r'(\$G[PN][A-Z]{3},\S+)'),
    ('place', r'\b((?:Africa|America|Antarctica|Arctic|Asia|Atlantic|Australia|Europe|Indian|Pacific)/[A-Z]\w+(?:/\w+)?)'),
    ('name', r'(?i)(?:[a-z]:[\\/]+users|/home|/users)[\\/]+([^\\/\s:;,]+)'),
)]


def own(words):
    return [('your word', re.compile(r'(?i)(%s)' % re.escape(w))) for w in words if w.strip()]


def line(s, more=()):
    """One line with x in the place of what was found, as long as before, and what kinds that were."""
    kinds = []
    for kind, form in FORMS + list(more):
        for m in form.finditer(s):
            if EMPTY.match(m.group(1)):
                continue
            a, b = m.span(1)
            s = s[:a] + 'x' * (b - a) + s[b:]
            kinds.append(kind)
    return s, kinds


def journal(name):
    return re.fullmatch(r'JOUR\d{4}\.TXT', name.upper()) is not None


def check(head):
    """The check number of a record."""
    return '%08x' % zlib.crc32(head.encode('latin-1', 'replace'))


def text(name, s, more=()):
    """The clean text of a file, and a list of line number and kind."""
    out, found = [], []
    body = s.rstrip(' ')  # The space that a log reserves.
    for n, l in enumerate(body.split('\n'), 1):
        c, kinds = line(l, more)
        if kinds and journal(name) and l.rstrip().count(';') >= 6:
            # A record keeps its place and gets a new check number, so that report.py can still read it.
            head, old = l.rstrip().rsplit(';', 1)
            fresh = c.rstrip()[:len(head)]
            if check(head) == old:
                c = fresh + ';' + check(fresh) + l[len(l.rstrip()):]
        out.append(c)
        found += [(n, k) for k in kinds]
    return '\n'.join(out) + s[len(body):], found


def code(name):
    """How its bytes become text and bytes again. In a journal each byte counts, because a record has a fixed place."""
    return ('latin-1', 'strict') if journal(name) else ('utf-8', 'surrogateescape')


def read(path):
    with open(path, 'rb') as f:
        return f.read(LIMIT + 1).decode(*code(os.path.basename(path)))


def told(found):
    """What was found, for one line on the screen: kind, how often, the first lines."""
    r = []
    for kind in dict.fromkeys(k for _, k in found):
        l = list(dict.fromkeys(n for n, k in found if k == kind))
        r.append('%s in line %s%s' % (kind, ', '.join(map(str, l[:5])), ' and %d more' % (len(l) - 5) if len(l) > 5 else ''))
    return '; '.join(r)


def main(args):
    words, folders = [], []
    while args:
        a, args = args[0], args[1:]
        if a == '--word' and args:
            words.append(args[0])
            args = args[1:]
        else:
            folders.append(a)
    if len(folders) != 2 or not os.path.isdir(folders[0]):
        print(__doc__)
        return 2
    a, b = (Path(x).resolve() for x in folders)
    if b.exists() or b.is_relative_to(a):
        print('The new folder must not exist yet, and must not lie in the old one.')
        return 2
    os.makedirs(b)
    all_ = 0
    for n in sorted(os.listdir(a)):
        path = os.path.join(a, n)
        if not os.path.isfile(path):
            continue
        if not n.upper().endswith('.TXT') or os.path.getsize(path) > LIMIT:
            print('%s: not copied, not one of the logs' % line(n, own(words))[0])
            continue
        clean, found = text(n, read(path), own(words))
        with open(os.path.join(b, line(n, own(words))[0]), 'wb') as f:
            f.write(clean.encode(*code(n)))
        all_ += len(found)
        print('%s: %s' % (line(n, own(words))[0], told(found) or 'nothing found'))
    print('%d places hidden. The names of your looks and the numbers of your photos are still in there. Look through the copies before you share them.' % all_)
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
