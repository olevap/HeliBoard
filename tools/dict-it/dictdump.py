#!/usr/bin/env python3
"""Decode an AOSP/HeliBoard v202 static .dict into words, frequencies and bigrams.
Output TSV lines:  W<TAB>word<TAB>freq[<TAB>flags]   and   B<TAB>word<TAB>next<TAB>freq4
"""
import struct, sys

def decode(path):
    d = open(path, 'rb').read()
    assert d[:4] == bytes.fromhex('9bc13afe'), 'not a dict'
    version, _opts, hsize = struct.unpack('>HHI', d[4:12])
    parts = d[12:hsize].split(b'\x1f')
    header = dict(zip([p.decode() for p in parts[0::2]], [p.decode() for p in parts[1::2]]))
    if 'codePointTable' in header:
        raise SystemExit('code point table not supported')
    words = {}      # node pos -> (word, freq, flags)
    bigrams = []    # (src pos, target pos, freq4)
    shortcuts = []

    def rd_char(p):
        b = d[p]
        if b >= 0x20:
            return b, p + 1
        return (b << 16) | (d[p + 1] << 8) | d[p + 2], p + 3

    def rd_uint(p, n):
        v = 0
        for i in range(n):
            v = (v << 8) | d[p + i]
        return v, p + n

    stack = [(hsize, '')]
    while stack:
        pos, prefix = stack.pop()
        cnt = d[pos]
        if cnt & 0x80:
            cnt = ((cnt & 0x7f) << 8) | d[pos + 1]; pos += 2
        else:
            pos += 1
        for _ in range(cnt):
            node = pos
            flags = d[pos]; pos += 1
            chars = []
            if flags & 0x20:
                while d[pos] != 0x1f:
                    c, pos = rd_char(pos); chars.append(c)
                pos += 1
            else:
                c, pos = rd_char(pos); chars.append(c)
            word = prefix + ''.join(map(chr, chars))
            freq = None
            if flags & 0x10:
                freq = d[pos]; pos += 1
                words[node] = (word, freq, flags & 0x03)
            at = (flags & 0xC0) >> 6
            if at:
                field = pos
                off, pos = rd_uint(pos, at)
                stack.append((field + off, word))
            if flags & 0x04:
                while True:
                    bf = d[pos]; pos += 1
                    n = (bf & 0x30) >> 4
                    field = pos
                    off, pos = rd_uint(pos, n)
                    tgt = field - off if bf & 0x40 else field + off
                    bigrams.append((node, tgt, bf & 0x0f))
                    if not bf & 0x80:
                        break
            if flags & 0x08:
                size, _ = rd_uint(pos, 2)
                end = pos + size; p = pos + 2
                while p < end:
                    sf = d[p]; p += 1
                    s = []
                    while d[p] != 0x1f:
                        c, p = rd_char(p); s.append(c)
                    p += 1
                    shortcuts.append((word, ''.join(map(chr, s)), sf & 0x0f))
                pos = end
    return header, words, bigrams, shortcuts

if __name__ == '__main__':
    header, words, bigrams, shortcuts = decode(sys.argv[1])
    out = open(sys.argv[2], 'w', encoding='utf-8')
    out.write('H\t' + repr(header) + '\n')
    for w, f, fl in words.values():
        out.write(f'W\t{w}\t{f}\t{fl}\n')
    missing = 0
    for s, t, f in bigrams:
        if s in words and t in words:
            out.write(f'B\t{words[s][0]}\t{words[t][0]}\t{f}\n')
        else:
            missing += 1
    for w, s, f in shortcuts:
        out.write(f'S\t{w}\t{s}\t{f}\n')
    print(header, len(words), 'words', len(bigrams), 'bigrams', missing, 'unresolved', len(shortcuts), 'shortcuts', file=sys.stderr)
