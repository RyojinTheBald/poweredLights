"""A tiny PNG reader and writer, enough for pixel-art textures. No dependencies.

Images are lists of rows, each row a list of (r, g, b, a) tuples.
"""
import struct
import zlib


def _chunk(kind, data):
    body = kind + data
    return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)


def write(path, pixels):
    height = len(pixels)
    width = len(pixels[0])
    raw = bytearray()
    for row in pixels:
        if len(row) != width:
            raise ValueError("ragged image")
        raw.append(0)
        for r, g, b, a in row:
            raw += bytes((r, g, b, a))
    data = b"\x89PNG\r\n\x1a\n"
    data += _chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
    data += _chunk(b"IDAT", zlib.compress(bytes(raw), 9))
    data += _chunk(b"IEND", b"")
    with open(path, "wb") as fh:
        fh.write(data)


def _paeth(a, b, c):
    p = a + b - c
    pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
    if pa <= pb and pa <= pc:
        return a
    return b if pb <= pc else c


def read(path):
    with open(path, "rb") as fh:
        data = fh.read()
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError(f"{path} is not a PNG")
    pos = 8
    idat = b""
    palette = None
    alpha = None
    while pos < len(data):
        length, kind = struct.unpack(">I4s", data[pos:pos + 8])
        body = data[pos + 8:pos + 8 + length]
        pos += 12 + length
        if kind == b"IHDR":
            width, height, depth, colour, _c, _f, interlace = struct.unpack(">IIBBBBB", body)
            if interlace:
                raise ValueError("interlaced PNG not supported")
        elif kind == b"PLTE":
            palette = [tuple(body[i:i + 3]) for i in range(0, len(body), 3)]
        elif kind == b"tRNS":
            alpha = body
        elif kind == b"IDAT":
            idat += body
    channels = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}[colour]
    if depth == 16:
        raise ValueError("16-bit PNG not supported")
    bits = channels * depth
    stride = (width * bits + 7) // 8
    bpp = max(1, bits // 8)
    raw = zlib.decompress(idat)
    rows = []
    previous = bytearray(stride)
    offset = 0
    for _y in range(height):
        kind = raw[offset]
        line = bytearray(raw[offset + 1:offset + 1 + stride])
        offset += 1 + stride
        for i in range(stride):
            left = line[i - bpp] if i >= bpp else 0
            up = previous[i]
            corner = previous[i - bpp] if i >= bpp else 0
            if kind == 1:
                line[i] = (line[i] + left) & 255
            elif kind == 2:
                line[i] = (line[i] + up) & 255
            elif kind == 3:
                line[i] = (line[i] + (left + up) // 2) & 255
            elif kind == 4:
                line[i] = (line[i] + _paeth(left, up, corner)) & 255
        previous = line
        samples = []
        if depth == 8:
            samples = list(line)
        else:
            mask = (1 << depth) - 1
            for i in range(width * channels):
                byte = line[(i * depth) // 8]
                shift = 8 - depth - (i * depth) % 8
                samples.append((byte >> shift) & mask)
        row = []
        for x in range(width):
            s = samples[x * channels:(x + 1) * channels]
            if colour == 3:
                r, g, b = palette[s[0]]
                a = alpha[s[0]] if alpha is not None and s[0] < len(alpha) else 255
            elif colour == 0:
                v = s[0] * 255 // ((1 << depth) - 1)
                r, g, b, a = v, v, v, 255
            elif colour == 4:
                r, g, b, a = s[0], s[0], s[0], s[1]
            elif colour == 2:
                r, g, b, a = s[0], s[1], s[2], 255
            else:
                r, g, b, a = s
            row.append((r, g, b, a))
        rows.append(row)
    return rows


def scale(pixels, factor):
    out = []
    for row in pixels:
        wide = [p for p in row for _ in range(factor)]
        out.extend([list(wide) for _ in range(factor)])
    return out


def sheet(images, gap=4, background=(40, 40, 40, 255)):
    """Lay images out left to right on one row."""
    height = max(len(i) for i in images)
    out = [[] for _ in range(height)]
    for image in images:
        for y in range(height):
            out[y].extend(image[y] if y < len(image) else [background] * len(image[0]))
            out[y].extend([background] * gap)
    return out
