# umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
"""python -B jpegcheck.py PHOTO.JPG or FOLDER ...

Reads every JPEG to its last row: all parts, then every single value of the picture. Needs nothing but Python 3 and only reads. When Pillow is
installed, it opens the photo as well. Ends with 1 after a damaged file. A photo of 14 MB took 7 seconds on a PC. It finds missing and foreign bytes, but
one wrong bit can stay unnoticed when it only changes a colour.
"""
import io, os, re, struct, sys, time
from array import array
from functools import lru_cache

STRAY = 16  # So many bytes too many at the end of the picture are only mentioned.
END = 1 << 16


class Damaged(Exception):
    pass


@lru_cache(16)
def codes(part, dc):
    """One code table. For each 16 bits: what they mean, as many values at once as fit."""
    one = array('i', bytes(4 * 65536))
    at = 16
    code = 0
    for length in range(1, 17):
        for _ in range(part[length - 1]):
            if at >= len(part) or code >= 1 << length:
                raise Damaged('a code table is wrong')
            v = part[at]
            at += 1
            run, size = v >> 4, v & 15
            if dc:
                if v > 11:
                    raise Damaged('a code table is wrong')
                e = length | v << 8
            elif size:
                e = length + size | run + 1 << 8
            elif run == 15:
                e = length | 16 << 8
            elif run == 0:
                e = length | END
            else:
                e = 0  # Not allowed in this kind of JPEG. Only wrong when the picture uses it.
            if e:
                n = 1 << 16 - length
                one[code << 16 - length:(code << 16 - length) + n] = array('i', [e]) * n
            code += 1
        code <<= 1
    if dc:
        return one, None
    # Above 0: bits, and how far it goes in the block. Below 0: the same, and the block ends.
    many = array('i', bytes(4 * 65536))
    for w in range(65536):
        bits = far = 0
        while True:
            e = one[w << bits & 65535]
            if not e or bits + (e & 255) > 16 or far + (e >> 8 & 255) > 63:
                e = bits | far << 8
                break
            bits += e & 255
            if e & END:
                e = -(bits | far << 8)
                break
            far += e >> 8 & 255
        many[w] = e
    return one, many


def words(b):
    """The 32 bits that begin at each byte."""
    n = len(b)
    b += bytes(8)
    w = array('I', bytes(4 * n + 4))
    for i in range(4):
        x = array('I')
        have = len(range(i, n + 1, 4))
        x.frombytes(b[i:i + 4 * have])
        if sys.byteorder == 'little':
            x.byteswap()
        w[i::4] = x
    return w


def blocks(b, count, parts, state):
    """count times all parts. state: the blocks before this stretch, a row's blocks, and the rows' height, to say where the damage is."""
    before, wide, high = state
    w = words(b)
    end = 8 * len(b)
    p = 0
    last = [0] * len(parts)
    todo = [(i, one, many, dc, limit) for i, (n, dc, one, many, limit) in enumerate(parts) for _ in range(n)]
    n = 0
    try:
        for n in range(count):
            for i, one, many, dc, limit in todo:
                e = dc[w[p >> 3] >> 16 - (p & 7) & 65535]
                if not e:
                    raise Damaged('damaged')
                p += e & 255
                size = e >> 8
                if size:
                    v = w[p >> 3] >> 32 - (p & 7) - size & (1 << size) - 1
                    p += size
                    last[i] += v if v >> size - 1 else v - (1 << size) + 1
                    if not -limit <= last[i] <= limit:
                        raise Damaged('damaged')
                k = 1
                while True:
                    e = many[w[p >> 3] >> 16 - (p & 7) & 65535]
                    if e > 0:
                        to = k + (e >> 8)
                        if to < 64:
                            p += e & 255
                            k = to
                            continue
                        if to == 64:
                            p += e & 255
                            break
                    elif e < 0 and k + (-e >> 8) < 64:
                        p += -e & 255
                        break
                    # One at a time: the block ends among these bits, or a long code.
                    e = one[w[p >> 3] >> 16 - (p & 7) & 65535]
                    if not e:
                        raise Damaged('damaged')
                    p += e & 255
                    if e & END:
                        break
                    k += e >> 8
                    if k == 64:
                        break
                    if k > 64:
                        raise Damaged('damaged')
            if p > end:
                raise Damaged('cut off')
    except (IndexError, Damaged) as e:
        what = str(e) if isinstance(e, Damaged) and p <= end else 'cut off'
        raise Damaged('%s near row %d' % (what, (before + n) // wide * high)) from None
    left = len(b) - (p + 7 >> 3)
    if left > STRAY:
        raise Damaged('more data than picture near row %d, %d bytes' % ((before + count) // wide * high, left))
    return left


def picture(b):
    """Reads one JPEG. Returns width, height, where it ends, and the bytes too many inside. Damaged when it is not whole."""
    if b[:2] != b'\xff\xd8':
        raise Damaged('is no JPEG')
    at = 2
    tables, quant, comps, seen, every, stray = {}, {}, {}, set(), 0, 0
    w = h = 0
    while True:
        if at + 4 > len(b) and b[at:at + 2] != b'\xff\xd9':
            raise Damaged('has no end')
        if b[at] != 0xff:
            raise Damaged('no part begins at byte %d' % at)
        while at + 1 < len(b) and b[at + 1] == 0xff:
            at += 1
        kind = b[at + 1] if at + 1 < len(b) else 0
        if kind == 0xd9:
            if not comps or seen != set(comps):
                raise Damaged('ends before the picture')
            return w, h, at + 2, stray
        size = struct.unpack_from('>H', b, at + 2)[0] if at + 4 <= len(b) else 0
        part = b[at + 4:at + 2 + size]
        if size < 2 or at + 2 + size > len(b):
            raise Damaged('is cut off at byte %d' % at)
        at += 2 + size
        try:
            if kind in (0xc0, 0xc1):
                h, w = struct.unpack_from('>HH', part, 1)
                if part[0] != 8 or not w or not h or comps:
                    raise Damaged('has a form that is not known here')
                for i in range(part[5]):
                    c, f, q = part[6 + 3 * i:9 + 3 * i]
                    if not 1 <= f >> 4 <= 4 or not 1 <= f & 15 <= 4:
                        raise Damaged('has a form that is not known here')
                    comps[c] = (f >> 4, f & 15, q)
            elif 0xc2 <= kind <= 0xcf and kind not in (0xc4, 0xc8, 0xcc):
                raise Damaged('has a form that is not known here')
            elif kind == 0xc4:
                while part:
                    used = 17 + sum(part[1:17])
                    tables[part[0]] = codes(part[1:used], part[0] >> 4 == 0)
                    part = part[used:]
            elif kind == 0xdb:
                while part:
                    wide = 1 + (part[0] >> 4)
                    quant[part[0] & 15] = int.from_bytes(part[1:1 + wide], 'big')
                    part = part[1 + 64 * wide:]
            elif kind == 0xdd:
                every = struct.unpack('>H', part)[0]
            elif kind == 0xda:
                at, more = scan(b, at, part, comps, tables, quant, every, w, h, seen)
                stray += more
        except (IndexError, struct.error, ValueError):
            raise Damaged('the part before byte %d is wrong' % at) from None
        except KeyError:
            raise Damaged('a table is missing before byte %d' % at) from None


NEXT = re.compile(rb'\xff+[\x01-\xcf\xd8-\xfe]')
AGAIN = re.compile(rb'\xff+([\xd0-\xd7])')


def scan(b, at, part, comps, tables, quant, every, w, h, seen):
    used = [(part[1 + 2 * i], part[2 + 2 * i]) for i in range(part[0])]
    wide, high = max(c[0] for c in comps.values()), max(c[1] for c in comps.values())
    parts = []
    for c, t in used:
        dc, ac = tables[t >> 4][0], tables[16 | t & 15]
        q = max(1, quant[comps[c][2]])
        parts.append((comps[c][0] * comps[c][1], dc, ac[0], ac[1], (8192 + 2 * q) // q))
        seen.add(c)
    if len(used) == 1:
        # A part alone is stored without the blocks that would only fill up the edge.
        f = comps[used[0][0]]
        parts[0] = (1,) + parts[0][1:]
        across, down, rows = -(-w * f[0] // (8 * wide)), -(-h * f[1] // (8 * high)), 8 * high // f[1]
    else:
        across, down, rows = -(-w // (8 * wide)), -(-h // (8 * high)), 8 * high
    count, done, turn, stray = across * down, 0, 0, 0
    m = NEXT.search(b, at)
    end = m.start() if m else len(b)
    while done < count:
        r = AGAIN.search(b, at, end) if every else None
        stop = r.start() if r else end
        n = min(every or count, count - done)
        if every and done + n < count and not r:
            n = count - done  # Read on to say where it is cut off.
        stray += blocks(b[at:stop].rstrip(b'\xff').replace(b'\xff\x00', b'\xff'), n, parts, (done, across, rows))
        done += n
        if done < count:
            if b[r.end() - 1] != 0xd0 + turn % 8:
                raise Damaged('a stretch is missing near row %d' % (done // across * rows))
            turn += 1
            at = r.end()
        elif r:
            raise Damaged('more data than picture')
    if not m:
        raise Damaged('has no end, but all rows are there')
    return end, stray


def rest(b, at):
    """What lies behind the picture."""
    more = b[at:].lstrip(b'\0')
    if not more:
        return '' if at == len(b) else '%d empty bytes behind it' % (len(b) - at)
    # Sony puts 32 bytes before its preview and leaves out the preview's first one, see Header.java.
    m = re.search(rb'\xd8\xff[\xc0-\xfe]', more[:64])
    if not m:
        return '%d unknown bytes behind it' % len(more)
    try:
        w, h, _, _ = picture(b'\xff' + more[m.start():])
        return 'a small picture %dx%d behind it, whole' % (w, h)
    except Damaged as e:
        return 'a small picture behind it that ' + str(e)


def check(b):
    """Returns width, height and a remark. Damaged when a row is missing or wrong."""
    w, h, end, stray = picture(b)
    notes = [rest(b, end)]
    if stray:
        notes.append('%d bytes too many inside' % stray)
    try:
        from PIL import Image
    except ImportError:
        pass
    else:
        try:
            i = Image.open(io.BytesIO(b))
            i.draft('RGB', (w // 8 or 1, h // 8 or 1))  # Goes through all rows as well, but keeps a small picture in memory.
            i.load()
        except Exception as e:
            raise Damaged('is refused by Pillow: %s' % type(e).__name__) from None
    return w, h, ', '.join(n for n in notes if n)


def file(path):
    """True when it is whole, and one line about it."""
    with open(path, 'rb') as f:
        b = f.read()
    try:
        w, h, note = check(b)
        return True, 'whole, %dx%d, %.1f MB%s' % (w, h, len(b) / 1e6, ', ' + note if note else '')
    except Damaged as e:
        return False, 'DAMAGED, %.1f MB: %s' % (len(b) / 1e6, e)


def main(args):
    if not args:
        print(__doc__)
        return 2
    names = []
    for a in args:
        if os.path.isdir(a):
            for d, _, n in os.walk(a):
                names += [os.path.join(d, x) for x in n if x.upper().endswith(('.JPG', '.JPEG'))]
        else:
            names.append(a)
    bad = 0
    for n in sorted(names):
        t = time.time()
        ok, what = file(n)
        bad += not ok
        print('%s  %s  (%.0f s)' % (os.path.basename(n), what, time.time() - t), flush=True)
    print('%d photos, %d damaged' % (len(names), bad))
    return 1 if bad or not names else 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
