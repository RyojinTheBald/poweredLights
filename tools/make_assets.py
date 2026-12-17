"""Writes every resource of the mod from code: textures, models, animations, block states,
language, recipes, loot tables and tags. Nothing is read from another mod.

    python3 -I tools/make_assets.py src/main/resources --studs tools/studs.json

Model coordinates in this file are the block's own: x east, y up, z south, in pixels, with the
block spanning x and z -8..8 and y 0..16. Lamps are drawn hanging from a ceiling (mount surface at
y = 16) with the beam pointing down; the mount animations turn them onto floors and walls.
"""
import argparse
import json
import os
import shutil
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import png  # noqa: E402

NS = "poweredlights"

# --------------------------------------------------------------------------------------------
# Painting
# --------------------------------------------------------------------------------------------

CLEAR = (0, 0, 0, 0)


def rgb(text):
    text = text.lstrip("#")
    return (int(text[0:2], 16), int(text[2:4], 16), int(text[4:6], 16), 255)


def shade(colour, factor):
    return tuple(max(0, min(255, int(round(c * factor)))) for c in colour[:3]) + (colour[3],)


def grain(x, y, seed=0):
    """A fixed pseudo-random value in -1..1 for a pixel, so textures come out the same every run."""
    n = (x * 374761393 + y * 668265263 + seed * 2147483647) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    n ^= n >> 16
    return (n % 2001) / 1000.0 - 1.0


class Image:
    def __init__(self, width, height, fill=CLEAR):
        self.width = width
        self.height = height
        self.rows = [[fill] * width for _ in range(height)]

    def set(self, x, y, colour):
        if 0 <= x < self.width and 0 <= y < self.height:
            self.rows[y][x] = colour

    def get(self, x, y):
        return self.rows[y][x]

    def fill(self, x, y, width, height, colour):
        for yy in range(y, y + height):
            for xx in range(x, x + width):
                self.set(xx, yy, colour)

    def frame(self, x, y, width, height, colour):
        for xx in range(x, x + width):
            self.set(xx, y, colour)
            self.set(xx, y + height - 1, colour)
        for yy in range(y, y + height):
            self.set(x, yy, colour)
            self.set(x + width - 1, yy, colour)

    def speckle(self, x, y, width, height, colour, amount, seed):
        for yy in range(y, y + height):
            for xx in range(x, x + width):
                self.set(xx, yy, shade(colour, 1.0 + amount * grain(xx, yy, seed)))

    def paste(self, other, x, y):
        for yy in range(other.height):
            for xx in range(other.width):
                self.set(x + xx, y + yy, other.rows[yy][xx])

    def save(self, path):
        os.makedirs(os.path.dirname(path), exist_ok=True)
        png.write(path, self.rows)


# Shared colours.
STEEL_DARK = rgb("#23262c")
STEEL = rgb("#33373f")
STEEL_LIGHT = rgb("#4a505a")
STEEL_EDGE = rgb("#5f6672")
PLATE = rgb("#6a727d")
PLATE_LIGHT = rgb("#868e99")
BRASS_DARK = rgb("#7a5c24")
BRASS = rgb("#b68d3c")
BRASS_LIGHT = rgb("#e0bd62")
GLASS_DARK = rgb("#161d27")
GLASS = rgb("#22303f")
GLASS_GLINT = rgb("#3a5068")
LIT_CORE = rgb("#ffffff")
LIT = rgb("#fff6cf")
LIT_EDGE = rgb("#ffe07a")


def casing_texture():
    """Our own casing: a timber panel in a riveted iron frame. Used when Create is not installed."""
    image = Image(16, 16)
    edge = rgb("#353a43")
    face = rgb("#6b7380")
    for i in range(16):
        for x, y in ((i, 0), (i, 15), (0, i), (15, i)):
            image.set(x, y, shade(edge, 1.0 + 0.08 * grain(x, y, 1)))
    for i in range(1, 15):
        image.set(i, 1, shade(face, 1.16 + 0.05 * grain(i, 1, 2)))
        image.set(1, i, shade(face, 1.08 + 0.05 * grain(1, i, 2)))
        image.set(i, 14, shade(face, 0.84 + 0.05 * grain(i, 14, 2)))
        image.set(14, i, shade(face, 0.92 + 0.05 * grain(14, i, 2)))
    for x, y in ((1, 1), (14, 1), (1, 14), (14, 14)):
        image.set(x, y, rgb("#b4bcc8"))
    planks = [rgb("#8c5a33"), rgb("#7c4e2b"), rgb("#93613a"), rgb("#83532f")]
    for x in range(2, 14):
        plank = (x - 2) // 3
        for y in range(2, 14):
            factor = 1.0 + 0.07 * grain(x, y // 2, 3 + plank)
            if (x - 2) % 3 == 0:
                factor *= 0.74
            if y == 2:
                factor *= 0.8
            if y == 13:
                factor *= 0.9
            image.set(x, y, shade(planks[plank], factor))
    # A knot and two nail heads, so it does not read as a flat pattern.
    image.set(9, 6, shade(planks[2], 0.62))
    image.set(3, 3, rgb("#4a3320"))
    image.set(12, 12, rgb("#4a3320"))
    return image


# Where things are on the 64x64 fittings sheet: (u, v, width, height).
F_BEZEL_FLOOD = (0, 0, 10, 10)
F_LENS_FLOOD_LIT = (10, 0, 6, 6)
F_BEZEL_SPOT = (0, 10, 8, 8)
F_LENS_SPOT_LIT = (8, 10, 4, 4)
F_REAR_FLOOD = (16, 0, 6, 6)
F_REAR_SPOT = (16, 6, 5, 5)
F_STEEL = (24, 0, 16, 4)
F_HUB = (22, 6, 3, 3)
F_BRASS = (26, 6, 2, 2)
F_BRACKET = (32, 6, 8, 4)
F_PIVOT = (40, 0, 6, 6)
F_TUBE = (0, 20, 28, 2)
F_TUBE_LIT = (0, 23, 28, 2)
F_DIFFUSER = (0, 28, 12, 12)
F_DIFFUSER_LIT = (12, 28, 12, 12)
FITTINGS_SIZE = 64


def bezel(image, region, lit):
    u, v, size, _ = region
    for y in range(size):
        for x in range(size):
            ring = min(x, y, size - 1 - x, size - 1 - y)
            if ring == 0:
                colour = shade(STEEL, 1.0 + 0.08 * grain(x, y, 11))
                if y == 0 or x == 0:
                    colour = shade(STEEL_LIGHT, 1.0 + 0.06 * grain(x, y, 12))
            elif ring == 1:
                colour = shade(STEEL_DARK, 1.0 + 0.08 * grain(x, y, 13))
            else:
                colour = lens_pixel(x - 2, y - 2, size - 4, lit)
            image.set(u + x, v + y, colour)
    # Four screw heads on the ring.
    for x, y in ((1, 1), (size - 2, 1), (1, size - 2), (size - 2, size - 2)):
        image.set(u + x, v + y, STEEL_EDGE)


def lens_pixel(x, y, size, lit):
    centre = (size - 1) / 2.0
    distance = max(abs(x - centre), abs(y - centre)) / max(centre, 0.5)
    if lit:
        if distance < 0.4:
            return LIT_CORE
        return LIT if distance < 0.85 else LIT_EDGE
    colour = GLASS if distance < 0.85 else GLASS_DARK
    if x + y == size - 2 or (x + y == size - 3 and x < size // 2):
        colour = GLASS_GLINT
    return colour


def lit_lens(image, region):
    u, v, size, _ = region
    for y in range(size):
        for x in range(size):
            image.set(u + x, v + y, lens_pixel(x, y, size, True))


def rear_plate(image, region):
    u, v, size, _ = region
    image.speckle(u, v, size, size, PLATE, 0.05, 21)
    image.frame(u, v, size, size, shade(PLATE, 0.72))
    for i in range(1, size - 1):
        image.set(u + i, v + 1, shade(PLATE_LIGHT, 1.0 + 0.04 * grain(i, 1, 22)))
    # Cable gland in the middle.
    low = (size - 2) // 2
    image.fill(u + low, v + low, 2, 2, BRASS)
    image.set(u + low, v + low, BRASS_LIGHT)
    image.set(u + low + 1, v + low + 1, BRASS_DARK)
    if size % 2:
        image.fill(u + low, v + low, 3, 3, BRASS)
        image.set(u + low, v + low, BRASS_LIGHT)
        image.set(u + low + 1, v + low + 1, STEEL_DARK)
        image.set(u + low + 2, v + low + 2, BRASS_DARK)


def fittings_texture():
    image = Image(FITTINGS_SIZE, FITTINGS_SIZE)
    bezel(image, F_BEZEL_FLOOD, False)
    bezel(image, F_BEZEL_SPOT, False)
    lit_lens(image, F_LENS_FLOOD_LIT)
    lit_lens(image, F_LENS_SPOT_LIT)
    rear_plate(image, F_REAR_FLOOD)
    rear_plate(image, F_REAR_SPOT)

    u, v, w, h = F_STEEL
    image.speckle(u, v, w, h, STEEL, 0.09, 31)
    for x in range(w):
        image.set(u + x, v, shade(STEEL_LIGHT, 1.0 + 0.06 * grain(x, 0, 32)))
        image.set(u + x, v + h - 1, shade(STEEL_DARK, 1.0 + 0.06 * grain(x, 3, 33)))

    u, v, w, h = F_HUB
    image.fill(u, v, w, h, STEEL)
    image.frame(u, v, w, h, STEEL_LIGHT)
    image.set(u + 1, v + 1, BRASS_LIGHT)
    image.set(u + 2, v + 2, STEEL_DARK)

    u, v, w, h = F_BRASS
    image.fill(u, v, w, h, BRASS)
    image.set(u, v, BRASS_LIGHT)
    image.set(u + 1, v + 1, BRASS_DARK)

    u, v, w, h = F_BRACKET
    image.speckle(u, v, w, h, STEEL_LIGHT, 0.07, 41)
    image.frame(u, v, w, h, STEEL)
    image.set(u + 1, v + 1, STEEL_EDGE)
    image.set(u + w - 2, v + 1, STEEL_EDGE)

    u, v, w, h = F_PIVOT
    image.speckle(u, v, w, h, STEEL, 0.08, 51)
    image.frame(u, v, w, h, STEEL_DARK)
    image.frame(u + 1, v + 1, w - 2, h - 2, STEEL_LIGHT)

    for region, lit in ((F_TUBE, False), (F_TUBE_LIT, True)):
        u, v, w, h = region
        top = LIT_CORE if lit else rgb("#c3ccd4")
        bottom = LIT if lit else rgb("#96a1ab")
        for x in range(w):
            image.set(u + x, v, top)
            image.set(u + x, v + 1, bottom)
        for x in (0, 1, w - 2, w - 1):
            image.set(u + x, v, LIT_EDGE if lit else rgb("#6d7680"))
            image.set(u + x, v + 1, LIT_EDGE if lit else rgb("#59616a"))

    for region, lit in ((F_DIFFUSER, False), (F_DIFFUSER_LIT, True)):
        u, v, w, h = region
        base = LIT if lit else rgb("#bcc2c8")
        line = LIT_EDGE if lit else rgb("#a3aab1")
        border = rgb("#fff1b8") if lit else rgb("#868d95")
        for y in range(h):
            for x in range(w):
                colour = line if (x % 4 == 3 or y % 4 == 3) else base
                if lit and 3 < x < 8 and 3 < y < 8:
                    colour = LIT_CORE
                if min(x, y, w - 1 - x, h - 1 - y) == 0:
                    colour = border
                image.set(u + x, v + y, colour)
    return image


# --------------------------------------------------------------------------------------------
# Models
# --------------------------------------------------------------------------------------------

# For each face, which way the texture's right and down run when it is not rotated.
VIEW = {
    "north": (("x", -1), ("y", -1)),
    "south": (("x", 1), ("y", -1)),
    "west": (("z", 1), ("y", -1)),
    "east": (("z", -1), ("y", -1)),
    "up": (("x", -1), ("z", -1)),
    "down": (("x", -1), ("z", 1)),
}
AXES = {"x": 0, "y": 1, "z": 2}


def number(value):
    value = round(value, 4)
    return int(value) if value == int(value) else value


def face_uv(box, face, scale, u, v, v_runs=None):
    """The UV entry for one face. {@code v_runs} is the model direction the texture's down should follow."""
    right, down = VIEW[face]
    rotation = 0
    if v_runs is not None:
        options = [down, (right[0], -right[1]), (down[0], -down[1]), right]
        if v_runs not in options:
            raise ValueError(f"texture cannot run along {v_runs} on the {face} face")
        rotation = options.index(v_runs) * 90

    def extent(axis):
        return box[AXES[axis] + 3] - box[AXES[axis]]

    if rotation in (0, 180):
        width, height = extent(right[0]), extent(down[0])
    else:
        width, height = extent(down[0]), extent(right[0])
    entry = {"uv": [number(u * scale), number(v * scale)], "uv_size": [number(width * scale), number(height * scale)]}
    if rotation:
        entry["uv_rotation"] = rotation
    return entry


class Geo:
    """One GeckoLib model. Cubes are given in block coordinates and converted to the file's on output."""

    def __init__(self, identifier, texture_size, sheet_scales):
        self.identifier = identifier
        self.texture_size = texture_size
        self.scales = sheet_scales
        self.bones = {}
        self.order = []

    def bone(self, name, parent=None, pivot=(0, 0, 0)):
        bone = {"name": name, "pivot": [number(-pivot[0]), number(pivot[1]), number(pivot[2])]}
        if parent:
            bone["parent"] = parent
        self.bones[name] = bone
        self.order.append(name)
        return name

    def cube(self, bone, box, faces, inflate=None):
        x0, y0, z0, x1, y1, z1 = box
        uv = {}
        for face, spec in faces.items():
            sheet, u, v = spec[0], spec[1], spec[2]
            v_runs = spec[3] if len(spec) > 3 else None
            uv[face] = face_uv(box, face, self.scales[sheet], u, v, v_runs)
        cube = {
            "origin": [number(-x1), number(y0), number(z0)],
            "size": [number(x1 - x0), number(y1 - y0), number(z1 - z0)],
            "uv": uv,
        }
        if inflate is not None:
            cube["inflate"] = inflate
        self.bones[bone].setdefault("cubes", []).append(cube)

    def json(self):
        return {
            "format_version": "1.12.0",
            "minecraft:geometry": [{
                "description": {
                    "identifier": "geometry." + self.identifier,
                    "texture_width": self.texture_size,
                    "texture_height": self.texture_size,
                    "visible_bounds_width": 4,
                    "visible_bounds_height": 3,
                    "visible_bounds_offset": [0, 0.5, 0],
                },
                "bones": [self.bones[name] for name in self.order],
            }],
        }


def lamp_geo(name):
    # Lamp models declare a 16x16 texture. Casing bones (c_*) use the casing's texels directly;
    # everything else is on the fittings sheet, scaled into the same range.
    return Geo(name, 16, {"C": 1.0, "F": 16.0 / FITTINGS_SIZE})


def all_faces(spec):
    return {face: spec for face in VIEW}


def sides(spec, **others):
    faces = {face: spec for face in ("north", "south", "east", "west")}
    faces.update(others)
    return faces


def mirrored(box):
    x0, y0, z0, x1, y1, z1 = box
    return (-x1, y0, z0, -x0, y1, z1)


def steel(v_runs=None):
    spec = ("F", F_STEEL[0], F_STEEL[1])
    return spec + (v_runs,) if v_runs else spec


def studs(geo, parent, offset, height):
    geo.bone("terminals", parent, (0, height, 0))
    box = (offset - 0.5, height - 0.5, -0.5, offset + 0.5, height + 0.5, 0.5)
    brass = all_faces(("F", F_BRASS[0], F_BRASS[1]))
    geo.cube("terminals", box, brass)
    geo.cube("terminals", mirrored(box), brass)


def plus_segment(geo, bone, a, b, y0, y1, v0, cap_up=False, cap_down=False):
    """A length of drum: two crossed boxes, so the section is a square with notched corners."""
    down_y = ("y", -1)
    wide = (-a, y0, -b, a, y1, b)
    deep = (-b, y0, -a, b, y1, a)
    wide_faces = {"east": ("C", 8 - b, v0, down_y), "west": ("C", 8 - b, v0, down_y),
                  "north": ("C", 8 - a, v0, down_y), "south": ("C", 8 - a, v0, down_y)}
    deep_faces = {"north": ("C", 8 - b, v0, down_y), "south": ("C", 8 - b, v0, down_y),
                  "east": ("C", 8 - a, v0, down_y), "west": ("C", 8 - a, v0, down_y)}
    for flag, face in ((cap_up, "up"), (cap_down, "down")):
        if flag:
            wide_faces[face] = ("C", 8 - a, 8 - b)
            deep_faces[face] = ("C", 8 - b, 8 - a)
    geo.cube(bone, wide, wide_faces)
    geo.cube(bone, deep, deep_faces)


# Stud positions, in pixels from the mount axis and from the bottom of the ceiling-mounted model.
# power/TerminalLayout.java holds the same numbers; a test compares them through studs.json.
STUDS = {
    "FLOODLIGHT": (7.0, 13.5),
    "SPOTLIGHT": (7.0, 13.5),
    "TUBE_LIGHT": (4.5, 14.5),
    "LED_PANEL": (7.5, 14.5),
}
TILT_PIVOT_Y = 6.0


def aimed_lamp(name, spotlight):
    geo = lamp_geo(name)
    geo.bone("root", None, (0, 8, 0))

    # The base and its terminals can sit a quarter turn round; the renderer turns this bone.
    geo.bone("base", "root", (0, 15, 0))
    geo.bone("c_base", "base", (0, 15, 0))
    geo.cube("c_base", (-8, 14, -8, 8, 16, 8), all_faces(("C", 0, 0)))
    geo.bone("mount_fittings", "base", (0, 14, 0))
    geo.cube("mount_fittings", (-3, 13.5, -3, 3, 14, 3),
             sides(steel(), down=("F", F_PIVOT[0], F_PIVOT[1])))
    studs(geo, "base", *STUDS["SPOTLIGHT" if spotlight else "FLOODLIGHT"])

    # Everything from here turns with the pan; the head also swings on the yoke's axle.
    geo.bone("pan", "root", (0, 14, 0))
    reach = 5 if spotlight else 6
    geo.bone("c_yoke", "pan", (0, 13, 0))
    geo.cube("c_yoke", (-reach, 12.5, -1, reach, 13.5, 1), {
        "up": ("C", 8 - reach, 0), "down": ("C", 8 - reach, 0),
        "north": ("C", 8 - reach, 1), "south": ("C", 8 - reach, 1),
        "east": ("C", 0, 1), "west": ("C", 0, 1)})
    arm = (reach - 1, 4.5, -1, reach, 12.5, 1)
    arm_faces = {"east": ("C", 4, 0, ("z", 1)), "west": ("C", 4, 0, ("z", 1)),
                 "north": ("C", 4, 1, ("x", 1)), "south": ("C", 4, 1, ("x", 1)),
                 "down": ("C", 0, 0)}
    geo.cube("c_yoke", arm, arm_faces)
    geo.cube("c_yoke", mirrored(arm), arm_faces)
    geo.bone("yoke_fittings", "pan", (0, TILT_PIVOT_Y, 0))
    hub = (reach, TILT_PIVOT_Y - 1.5, -1.5, reach + 0.5, TILT_PIVOT_Y + 1.5, 1.5)
    hub_faces = sides(steel(), up=steel(), down=steel())
    hub_faces["east"] = ("F", F_HUB[0], F_HUB[1])
    geo.cube("yoke_fittings", hub, hub_faces)
    hub_faces = dict(hub_faces, east=steel(), west=("F", F_HUB[0], F_HUB[1]))
    geo.cube("yoke_fittings", mirrored(hub), hub_faces)

    geo.bone("tilt", "pan", (0, TILT_PIVOT_Y, 0))
    geo.bone("c_drum", "tilt", (0, TILT_PIVOT_Y, 0))
    geo.bone("head_fittings", "tilt", (0, TILT_PIVOT_Y, 0))
    geo.bone("g_lens", "tilt", (0, TILT_PIVOT_Y, 0))
    if spotlight:
        # A body of 8x8 section with a hoop at each end, then a narrower snoot to the lens ring.
        plus_segment(geo, "c_drum", 4, 3, 6, 11, 0, cap_up=True)
        plus_segment(geo, "c_drum", 4, 3, 4, 6, 14, cap_down=True)
        geo.cube("c_drum", (-3, 1, -3, 3, 4, 3), sides(("C", 5, 6, ("y", -1))))
        ring = ("F", F_BEZEL_SPOT[0], F_BEZEL_SPOT[1])
        geo.cube("head_fittings", (-4, 0, -4, 4, 1, 4), sides(steel(), up=ring, down=ring))
        geo.cube("head_fittings", (-2.5, 11, -2.5, 2.5, 11.5, 2.5),
                 sides(steel(), up=("F", F_REAR_SPOT[0], F_REAR_SPOT[1])))
        geo.cube("g_lens", (-2, -0.05, -2, 2, 0, 2), {"down": ("F", F_LENS_SPOT_LIT[0], F_LENS_SPOT_LIT[1])})
    else:
        # A squat drum of 10x10 section, pivoted at its middle.
        plus_segment(geo, "c_drum", 5, 4, 6, 10, 0, cap_up=True)
        plus_segment(geo, "c_drum", 5, 4, 2, 6, 12, cap_down=True)
        u, v = F_BEZEL_FLOOD[0], F_BEZEL_FLOOD[1]
        geo.cube("head_fittings", (-5, 1.5, -4, 5, 2, 4), sides(steel(), down=("F", u, v + 1)))
        geo.cube("head_fittings", (-4, 1.5, -5, 4, 2, 5), sides(steel(), down=("F", u + 1, v)))
        geo.cube("head_fittings", (-3, 10, -3, 3, 10.5, 3),
                 sides(steel(), up=("F", F_REAR_FLOOD[0], F_REAR_FLOOD[1])))
        geo.cube("g_lens", (-3, 1.45, -3, 3, 1.5, 3), {"down": ("F", F_LENS_FLOOD_LIT[0], F_LENS_FLOOD_LIT[1])})
    return geo


def tube_light():
    geo = lamp_geo("tube_light")
    geo.bone("root", None, (0, 0, 0))
    geo.bone("c_spine", "root", (0, 15, 0))
    for z0 in (-8, 8):
        geo.cube("c_spine", (-4, 14, z0, 4, 16, z0 + 16), {
            "up": ("C", 4, 0), "down": ("C", 4, 0),
            "east": ("C", 0, 0), "west": ("C", 0, 0),
            "north": ("C", 4, 0), "south": ("C", 4, 0)})
    geo.bone("brackets", "root", (0, 13, 0))
    bracket = ("F", F_BRACKET[0], F_BRACKET[1])
    for z0, z1 in ((-8, -6), (7.5, 8.5), (22, 24)):
        geo.cube("brackets", (-3.5, 11.5, z0, 3.5, 14, z1),
                 {"north": bracket, "south": bracket, "east": steel(), "west": steel(), "down": steel()})
    geo.bone("tubes", "root", (0, 13, 0))
    geo.bone("g_tubes", "root", (0, 13, 0))
    for bone, region, inflate in (("tubes", F_TUBE, None), ("g_tubes", F_TUBE_LIT, 0.05)):
        spec = ("F", region[0], region[1])
        for x0 in (-3, 1):
            geo.cube(bone, (x0, 12, -6, x0 + 2, 14, 22),
                     {"east": spec, "west": spec, "down": spec + (("x", 1),)}, inflate)
    studs(geo, "root", *STUDS["TUBE_LIGHT"])
    return geo


def led_panel():
    geo = lamp_geo("led_panel")
    geo.bone("root", None, (0, 8, 0))
    geo.bone("c_frame", "root", (0, 15.5, 0))
    geo.cube("c_frame", (-8, 15, -8, 8, 16, 8), sides(("C", 0, 1), up=("C", 0, 0), down=("C", 0, 0)))
    geo.bone("panel", "root", (0, 15, 0))
    geo.cube("panel", (-6, 14.5, -6, 6, 15, 6), sides(steel(), down=("F", F_DIFFUSER[0], F_DIFFUSER[1])))
    geo.bone("g_panel", "root", (0, 15, 0))
    geo.cube("g_panel", (-6, 14.5, -6, 6, 15, 6), {"down": ("F", F_DIFFUSER_LIT[0], F_DIFFUSER_LIT[1])}, 0.03)
    studs(geo, "root", *STUDS["LED_PANEL"])
    return geo


# --------------------------------------------------------------------------------------------
# Data
# --------------------------------------------------------------------------------------------

LAMPS = ["floodlight", "spotlight", "tube_light", "led_panel"]
NORMALLY_ON = "_normally_on"
LAMP_BLOCKS = [name + suffix for name in LAMPS for suffix in ("", NORMALLY_ON)]

NAMES = {
    "floodlight": "Floodlight",
    "spotlight": "Spotlight",
    "tube_light": "Tube Light",
    "led_panel": "LED Panel",
}

OTHER_TEXT = {
    f"itemGroup.{NS}": "Powered Lights",
    f"{NS}.aim.title": "Aim",
    f"{NS}.aim.pan": "Pan",
    f"{NS}.aim.tilt": "Tilt",
    f"{NS}.aim.pan_left": "Pan left",
    f"{NS}.aim.pan_right": "Pan right",
    f"{NS}.aim.tilt_up": "Tilt up",
    f"{NS}.aim.tilt_down": "Tilt down",
    f"{NS}.aim.target": "Aim at block\u2026",
    f"{NS}.aim.screen_tip": "Left-click to set, right-click to close",
    f"{NS}.aim.pick": "Look at a block and press %1$s to aim the lamp at it. %2$s to cancel.",
    f"{NS}.aim.aimed": "Lamp aimed.",
    f"{NS}.aim.refused": "The lamp can't point there.",
    f"{NS}.aim.cancelled": "Aiming cancelled.",
}

# Shaped recipes: pattern, then what each letter stands for ("#tag" for a tag).
IRON, PLANKS, PANE = "minecraft:iron_ingot", "#minecraft:planks", "minecraft:glass_pane"
SHAPED = {
    "floodlight": (["PLP", "IGI", "PRP"], {"P": PLANKS, "L": PANE, "I": IRON, "G": "minecraft:glowstone",
                                           "R": "minecraft:redstone"}),
    "spotlight": (["ILI", "IGI", "PRP"], {"P": PLANKS, "L": PANE, "I": IRON, "G": "minecraft:glowstone",
                                          "R": "minecraft:redstone"}),
    "tube_light": (["PIP", "DRD", "LLL"], {"P": PLANKS, "I": IRON, "D": "minecraft:glowstone_dust",
                                           "R": "minecraft:redstone", "L": PANE}),
    "led_panel": (["IPI", "DRD", "LLL"], {"P": PLANKS, "I": IRON, "D": "minecraft:glowstone_dust",
                                          "R": "minecraft:redstone", "L": PANE}),
}


def ingredient(item):
    return {"tag": item[1:]} if item.startswith("#") else {"item": item}


def block_display(scale=0.625, shift=(0, 0, 0), ground=0.25):
    """Display transforms of an ordinary block, for items drawn by the block's own renderer."""
    return {
        "gui": {"rotation": [30, 225, 0], "translation": list(shift), "scale": [scale] * 3},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [ground] * 3},
        "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [scale * 0.8] * 3},
        "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375] * 3},
        "thirdperson_lefthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375] * 3},
        "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 0, 0], "scale": [0.4] * 3},
        "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 0, 0], "scale": [0.4] * 3},
    }


def write_json(path, value):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as fh:
        json.dump(value, fh, indent=2, ensure_ascii=False)
        fh.write("\n")


def generate(out, studs_path):
    assets = os.path.join(out, "assets", NS)
    data = os.path.join(out, "data", NS)
    # Everything under these folders is ours to rewrite. The test structure in data/ is left alone.
    for folder in (assets, os.path.join(data, "recipe"), os.path.join(data, "loot_table"),
                   os.path.join(data, "tags"), os.path.join(out, "data", "minecraft", "tags")):
        shutil.rmtree(folder, ignore_errors=True)

    # Textures.
    textures = os.path.join(assets, "textures")
    casing = casing_texture()
    casing.save(os.path.join(textures, "block", "lamp_casing.png"))
    fittings_texture().save(os.path.join(textures, "block", "lamp_fittings.png"))

    # Models and animations.
    geos = {
        "floodlight": aimed_lamp("floodlight", False),
        "spotlight": aimed_lamp("spotlight", True),
        "tube_light": tube_light(),
        "led_panel": led_panel(),
    }
    for name, geo in geos.items():
        write_json(os.path.join(assets, "geo", name + ".geo.json"), geo.json())
    # Lamps are posed by their renderer; GeckoLib still wants an animation file to exist.
    write_json(os.path.join(assets, "animations", "lamp.animation.json"),
               {"format_version": "1.8.0", "animations": {}})

    # Block states and the models behind them. The blocks are drawn by block entity renderers, so
    # the model only supplies the particle texture.
    particles = {name: f"{NS}:block/lamp_casing" for name in LAMP_BLOCKS}
    particles["beam_light"] = "minecraft:block/glowstone"
    for name, particle in particles.items():
        write_json(os.path.join(assets, "blockstates", name + ".json"),
                   {"variants": {"": {"model": f"{NS}:block/{name}"}}})
        write_json(os.path.join(assets, "models", "block", name + ".json"), {"textures": {"particle": particle}})
    for name in LAMP_BLOCKS:
        display = block_display(scale=0.5, ground=0.2) if name.startswith("tube_light") else block_display()
        write_json(os.path.join(assets, "models", "item", name + ".json"),
                   {"parent": "builtin/entity", "display": display})

    # Language.
    lang = {}
    for name in LAMPS:
        lang[f"block.{NS}.{name}"] = NAMES[name]
        lang[f"block.{NS}.{name}{NORMALLY_ON}"] = NAMES[name] + " (Normally On)"
    lang.update(OTHER_TEXT)
    write_json(os.path.join(assets, "lang", "en_us.json"), lang)

    # Recipes: each lamp is crafted; a redstone torch makes it normally on, and crafting the
    # normally-on lamp by itself turns it back.
    for name, (pattern, keys) in SHAPED.items():
        write_json(os.path.join(data, "recipe", name + ".json"), {
            "type": "minecraft:crafting_shaped",
            "category": "redstone",
            "pattern": pattern,
            "key": {symbol: ingredient(item) for symbol, item in keys.items()},
            "result": {"id": f"{NS}:{name}", "count": 1},
        })
        write_json(os.path.join(data, "recipe", name + NORMALLY_ON + ".json"), {
            "type": "minecraft:crafting_shapeless",
            "category": "redstone",
            "ingredients": [{"item": f"{NS}:{name}"}, {"item": "minecraft:redstone_torch"}],
            "result": {"id": f"{NS}:{name}{NORMALLY_ON}", "count": 1},
        })
        write_json(os.path.join(data, "recipe", name + "_from" + NORMALLY_ON + ".json"), {
            "type": "minecraft:crafting_shapeless",
            "category": "redstone",
            "ingredients": [{"item": f"{NS}:{name}{NORMALLY_ON}"}],
            "result": {"id": f"{NS}:{name}", "count": 1},
        })
    for name in LAMP_BLOCKS:
        write_json(os.path.join(data, "loot_table", "blocks", name + ".json"), {
            "type": "minecraft:block",
            "pools": [{
                "rolls": 1,
                "entries": [{"type": "minecraft:item", "name": f"{NS}:{name}"}],
                "conditions": [{"condition": "minecraft:survives_explosion"}],
            }],
        })
    write_json(os.path.join(out, "data", "minecraft", "tags", "block", "mineable", "pickaxe.json"),
               {"replace": False, "values": [f"{NS}:{name}" for name in LAMP_BLOCKS]})
    write_json(os.path.join(data, "tags", "item", "lamp_casings.json"), {"replace": False, "values": [
        {"id": "#create:casing", "required": False},
        {"id": "powergrid:conductive_casing", "required": False},
    ]})

    write_json(studs_path, {family: {"offset_px": offset, "height_px": height, "size_px": [1, 1, 1]}
                            for family, (offset, height) in STUDS.items()})


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("out", help="the resources folder to write into")
    parser.add_argument("--studs", required=True, help="where to write the stud positions")
    args = parser.parse_args()
    generate(args.out, args.studs)


if __name__ == "__main__":
    main()
