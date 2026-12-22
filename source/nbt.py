"""Tiny reader for Minecraft's servers.dat (uncompressed NBT)."""
import struct


def read(b):
    p = 0

    def take(n):
        nonlocal p
        p += n
        return b[p - n:p]

    def text():
        return take(struct.unpack(">H", take(2))[0]).decode("utf-8", "replace")

    def value(t):
        if t in (1, 2, 3, 4, 5, 6):
            f, n = {1: ("b", 1), 2: ("h", 2), 3: ("i", 4), 4: ("q", 8), 5: ("f", 4), 6: ("d", 8)}[t]
            return struct.unpack(">" + f, take(n))[0]
        if t in (7, 11, 12):
            return take(struct.unpack(">i", take(4))[0] * {7: 1, 11: 4, 12: 8}[t])
        if t == 8:
            return text()
        if t == 9:
            et, n = take(1)[0], struct.unpack(">i", take(4))[0]
            return [value(et) for _ in range(n)]
        if t == 10:
            d = {}
            while True:
                k = take(1)[0]
                if k == 0:
                    return d
                name = text()
                d[name] = value(k)
        raise ValueError(f"tag {t} at {p}")

    assert take(1)[0] == 10
    text()
    root = value(10)
    assert p == len(b), "trailing data"
    return root
