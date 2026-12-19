#!/usr/bin/env python3
"""Decode an AOSP/HeliBoard v202 static .dict into words, frequencies and bigrams.
Output: the TSV read by BuildDict.java (H key value | W word freq offensive | B word next prob | S word shortcut freq);
bigram probabilities are reconstructed from the 4-bit stored value.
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

def bigram_probability(unigram, diff4):
    """Undo the 4-bit encoding of a bigram: centre of the step chosen by
    BinaryDictEncoderUtils.getBigramFrequencyDiff, so re-encoding gives the same value."""
    step = (255 - unigram) / 16.5
    return min(255, round(unigram + 1 + (diff4 + 1) * step))


def to_tsv(path):
    """Yield BuildDict TSV lines (H/W/B/S) that rebuild the same dictionary."""
    header, words, bigrams, shortcuts = decode(path)
    for k, v in header.items():
        yield f'H\t{k}\t{v}\n'
    for w, f, fl in words.values():
        yield f'W\t{w}\t{f}\t{fl & 1}\n'
    for s, t, f in bigrams:
        if s in words and t in words:
            yield f'B\t{words[s][0]}\t{words[t][0]}\t{bigram_probability(words[t][1], f)}\n'
    for w, s, f in shortcuts:
        yield f'S\t{w}\t{s}\t{f}\n'


if __name__ == '__main__':
    # uso: dictdump.py main_it.dict uscita.tsv
    with open(sys.argv[2], 'w', encoding='utf-8') as out:
        out.writelines(to_tsv(sys.argv[1]))
