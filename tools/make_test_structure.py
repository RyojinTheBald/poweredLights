"""Writes the game-test template `poweredlights:room`: a sealed 9x9x9 smooth-stone box.

    python3 -I tools/make_test_structure.py src/main/resources/data/poweredlights/structure/room.nbt

Lamps throw light up to 48 blocks. Tests run side by side, so each one works inside a closed
room: light cannot pass the walls (no line of sight), which keeps tests from lighting each other.
"""
import gzip
import struct
import sys

SIZE = 9
DATA_VERSION = 3955  # Minecraft 1.21.1

TAG_END, TAG_INT, TAG_STRING, TAG_LIST, TAG_COMPOUND = 0, 3, 8, 9, 10


def string(value):
    raw = value.encode("utf-8")
    return struct.pack(">H", len(raw)) + raw


def named(tag, name, payload):
    return bytes([tag]) + string(name) + payload


def compound(entries):
    return b"".join(entries) + bytes([TAG_END])


def tag_list(tag, payloads):
    return bytes([tag]) + struct.pack(">i", len(payloads)) + b"".join(payloads)


def int_list(values):
    return tag_list(TAG_INT, [struct.pack(">i", v) for v in values])


def main(path):
    blocks = []
    for x in range(SIZE):
        for y in range(SIZE):
            for z in range(SIZE):
                shell = 0 in (x, y, z) or SIZE - 1 in (x, y, z)
                blocks.append(compound([
                    named(TAG_LIST, "pos", int_list([x, y, z])),
                    named(TAG_INT, "state", struct.pack(">i", 0 if shell else 1)),
                ]))
    palette = [
        compound([named(TAG_STRING, "Name", string("minecraft:smooth_stone"))]),
        compound([named(TAG_STRING, "Name", string("minecraft:air"))]),
    ]
    root = compound([
        named(TAG_INT, "DataVersion", struct.pack(">i", DATA_VERSION)),
        named(TAG_LIST, "size", int_list([SIZE, SIZE, SIZE])),
        named(TAG_LIST, "palette", tag_list(TAG_COMPOUND, palette)),
        named(TAG_LIST, "blocks", tag_list(TAG_COMPOUND, blocks)),
        named(TAG_LIST, "entities", tag_list(TAG_END, [])),
    ])
    with open(path, "wb") as raw:
        with gzip.GzipFile(fileobj=raw, mode="wb", mtime=0) as out:
            out.write(named(TAG_COMPOUND, "", root))


if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit(__doc__)
    main(sys.argv[1])
