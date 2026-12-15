"""Checks the resource tree written by make_assets.py.

Run from the repository root:  python3 -I tools/test_make_assets.py
"""
import hashlib
import json
import os
import subprocess
import sys
import tempfile
import unittest

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(ROOT, "tools"))
import png  # noqa: E402

RES = os.path.join(ROOT, "src", "main", "resources")
ASSETS = os.path.join(RES, "assets", "poweredlights")
DATA = os.path.join(RES, "data", "poweredlights")
NS = "poweredlights"

LAMP_GEOS = ["floodlight", "spotlight", "tube_light", "led_panel"]
AIMED = ["floodlight", "spotlight"]
NORMALLY_ON = "_normally_on"
LAMP_BLOCKS = [name + suffix for name in LAMP_GEOS for suffix in ("", NORMALLY_ON)]
FACES = ("north", "south", "east", "west", "up", "down")


def load(path):
    with open(path, "rb") as fh:
        return json.loads(fh.read().decode("utf-8"))


def files(base, suffixes):
    for folder, _dirs, names in os.walk(base):
        for name in names:
            if name.endswith(suffixes):
                yield os.path.join(folder, name)


def bones(geo_name):
    geo = load(os.path.join(ASSETS, "geo", geo_name + ".geo.json"))
    return {b["name"]: b for b in geo["minecraft:geometry"][0]["bones"]}


def descends_from(bone_map, name, ancestor):
    seen = set()
    while name is not None and name not in seen:
        if name == ancestor:
            return True
        seen.add(name)
        name = bone_map[name].get("parent")
    return False


def sha(path):
    with open(path, "rb") as fh:
        return hashlib.sha256(fh.read()).hexdigest()


class GeneratedResources(unittest.TestCase):
    def test_the_committed_tree_is_what_the_generator_writes(self):
        with tempfile.TemporaryDirectory() as out:
            subprocess.run([sys.executable, "-I", os.path.join(ROOT, "tools", "make_assets.py"), out,
                            "--studs", os.path.join(out, "studs.json")], check=True)
            fresh = {os.path.relpath(p, out): sha(p) for p in files(out, (".json", ".png", ".mcmeta"))}
            self.assertEqual(sha(os.path.join(out, "studs.json")), sha(os.path.join(ROOT, "tools", "studs.json")))
            del fresh["studs.json"]
            committed = {os.path.relpath(p, RES): sha(p) for p in files(RES, (".json", ".png", ".mcmeta"))}
            self.assertEqual(sorted(fresh), sorted(committed))
            for name in fresh:
                self.assertEqual(fresh[name], committed[name], name)

    def test_every_json_parses(self):
        count = 0
        for path in files(RES, (".json", ".mcmeta")):
            with open(path, "rb") as fh:
                self.assertFalse(fh.read(3) == b"\xef\xbb\xbf", path)
            load(path)
            count += 1
        # 9 blockstates, 9 block models, 8 item models, 4 geo, 1 animation file, 1 language file,
        # 12 recipes, 8 loot tables, 2 tags.
        self.assertEqual(count, 54)

    def test_geo_animation_and_texture_files(self):
        self.assertEqual(sorted(os.listdir(os.path.join(ASSETS, "geo"))), sorted(n + ".geo.json" for n in LAMP_GEOS))
        # Lamps are posed by their renderer: one animation file, with nothing in it.
        self.assertEqual(os.listdir(os.path.join(ASSETS, "animations")), ["lamp.animation.json"])
        self.assertEqual(load(os.path.join(ASSETS, "animations", "lamp.animation.json"))["animations"], {})
        sizes = {"block/lamp_casing": (16, 16), "block/lamp_fittings": (64, 64)}
        for name, (width, height) in sizes.items():
            image = png.read(os.path.join(ASSETS, "textures", name + ".png"))
            self.assertEqual((len(image[0]), len(image)), (width, height), name)
        found = sorted(os.path.relpath(p, os.path.join(ASSETS, "textures"))[:-4]
                       for p in files(os.path.join(ASSETS, "textures"), (".png",)))
        self.assertEqual(found, sorted(sizes))

    def test_textures_are_not_blank(self):
        for path in files(os.path.join(ASSETS, "textures"), (".png",)):
            colours = {p for row in png.read(path) for p in row if p[3] > 0}
            self.assertGreaterEqual(len(colours), 4, path)

    def test_lamp_uvs_stay_inside_their_texture(self):
        # Lamp models declare a 16x16 texture: casing bones use casing texels directly and the
        # other bones use the fittings sheet scaled into the same 0..16 range.
        for name in LAMP_GEOS:
            geo = load(os.path.join(ASSETS, "geo", name + ".geo.json"))["minecraft:geometry"][0]
            self.assertEqual(geo["description"]["texture_width"], 16, name)
            self.assertEqual(geo["description"]["texture_height"], 16, name)
            for bone in geo["bones"]:
                for cube in bone.get("cubes", []):
                    self.assertIsInstance(cube["uv"], dict, f"{name} {bone['name']}")
                    for face, uv in cube["uv"].items():
                        self.assertIn(face, FACES)
                        (u, v), (w, h) = uv["uv"], uv["uv_size"]
                        for value in (u, v, u + w, v + h):
                            self.assertGreaterEqual(value, 0, f"{name} {bone['name']} {face}")
                            self.assertLessEqual(value, 16, f"{name} {bone['name']} {face}")
                        self.assertIn(uv.get("uv_rotation", 0), (0, 90, 180, 270))
                        if bone["name"].startswith("c_"):
                            # Whole casing texels, so any 16x16 casing lines up.
                            for value in (u, v, w, h):
                                self.assertEqual(value, int(value), f"{name} {bone['name']} {face}")

    def test_each_lamp_has_casing_fittings_and_glow_bones(self):
        for name in LAMP_GEOS:
            names = set(bones(name))
            self.assertTrue(any(n.startswith("c_") for n in names), name)
            self.assertTrue(any(n.startswith("g_") for n in names), name)
            self.assertTrue(any(not n.startswith(("c_", "g_")) and bones(name)[n].get("cubes") for n in names), name)

    def test_aimed_lamps_have_a_pan_and_tilt_chain(self):
        for name in AIMED:
            bone_map = bones(name)
            for part in ("root", "pan", "tilt"):
                self.assertIn(part, bone_map, name)
            self.assertTrue(descends_from(bone_map, "tilt", "pan"), name)
            self.assertTrue(descends_from(bone_map, "pan", "root"), name)
            # The pan axis runs through the tilt pivot, or the head would swing off its axle.
            self.assertEqual(bone_map["pan"]["pivot"][0], 0)
            self.assertEqual(bone_map["pan"]["pivot"][2], 0)
            self.assertEqual(bone_map["tilt"]["pivot"][0], 0)
            self.assertEqual(bone_map["tilt"]["pivot"][2], 0)
            # The base and the terminals do not turn with the head; they turn together on their own bone.
            self.assertIn("base", bone_map, name)
            self.assertFalse(descends_from(bone_map, "base", "pan"), name)
            self.assertEqual(bone_map["base"]["pivot"][0], 0)
            self.assertEqual(bone_map["base"]["pivot"][2], 0)
            for bone in ("c_base", "terminals"):
                self.assertTrue(descends_from(bone_map, bone, "base"), f"{name} {bone}")
                self.assertFalse(descends_from(bone_map, bone, "pan"), f"{name} {bone}")

    def test_the_head_clears_the_yoke_at_every_tilt(self):
        for name in AIMED:
            bone_map = bones(name)
            pivot_y = bone_map["tilt"]["pivot"][1]
            crossbar = min(c["origin"][1] for b in bone_map.values()
                           if descends_from(bone_map, b["name"], "pan") and not descends_from(bone_map, b["name"], "tilt")
                           for c in b.get("cubes", []) if c["origin"][1] > pivot_y + 2 and c["size"][0] > 4)
            reach = 0.0
            for bone in bone_map.values():
                if not descends_from(bone_map, bone["name"], "tilt"):
                    continue
                for cube in bone.get("cubes", []):
                    top = cube["origin"][1] + cube["size"][1]
                    if top <= pivot_y:
                        continue
                    depth = max(abs(cube["origin"][2]), abs(cube["origin"][2] + cube["size"][2]))
                    reach = max(reach, ((top - pivot_y) ** 2 + depth ** 2) ** 0.5)
            self.assertLess(reach, crossbar - pivot_y, name)

    def test_each_lamp_has_two_terminal_studs(self):
        studs = load(os.path.join(ROOT, "tools", "studs.json"))
        self.assertEqual(sorted(studs), ["FLOODLIGHT", "LED_PANEL", "SPOTLIGHT", "TUBE_LIGHT"])
        families = {name: name.upper() for name in LAMP_GEOS}
        for name in LAMP_GEOS:
            bone_map = bones(name)
            cubes = bone_map["terminals"].get("cubes", [])
            self.assertEqual(len(cubes), 2, name)
            a, b = cubes
            for cube in cubes:
                self.assertEqual(cube["size"], [1, 1, 1], name)
                for axis in range(3):
                    low = cube["origin"][axis]
                    self.assertGreaterEqual(low, 0 if axis == 1 else -8, name)
                    self.assertLessEqual(low + 1, 16 if axis == 1 else 8, name)
            self.assertAlmostEqual(a["origin"][0] + 0.5, -(b["origin"][0] + 0.5), msg=name)
            self.assertEqual(a["origin"][1:], b["origin"][1:], name)
            spec = studs[families[name]]
            self.assertAlmostEqual(spec["offset_px"], abs(a["origin"][0] + 0.5), msg=name)
            self.assertAlmostEqual(spec["height_px"], a["origin"][1] + 0.5, msg=name)
            self.assertEqual(spec["size_px"], [1, 1, 1], name)

    def test_blockstates_and_models(self):
        for name in LAMP_BLOCKS + ["beam_light"]:
            state = load(os.path.join(ASSETS, "blockstates", name + ".json"))
            self.assertEqual(list(state["variants"]), [""], name)
            model = state["variants"][""]["model"]
            self.assertTrue(os.path.isfile(os.path.join(ASSETS, "models", model.split(":")[1] + ".json")), name)
        self.assertEqual(sorted(os.listdir(os.path.join(ASSETS, "blockstates"))),
                         sorted(n + ".json" for n in LAMP_BLOCKS + ["beam_light"]))
        for sub in ("block", "item"):
            folder = os.path.join(ASSETS, "models", sub)
            for name in os.listdir(folder):
                for ref in load(os.path.join(folder, name)).get("textures", {}).values():
                    ns, _, path = ref.partition(":")
                    if ns == NS:
                        self.assertTrue(os.path.isfile(os.path.join(ASSETS, "textures", path + ".png")),
                                        f"{sub}/{name} -> {ref}")
        self.assertEqual(sorted(os.listdir(os.path.join(ASSETS, "models", "item"))),
                         sorted(n + ".json" for n in LAMP_BLOCKS))
        for name in LAMP_BLOCKS:
            model = load(os.path.join(ASSETS, "models", "item", name + ".json"))
            self.assertEqual(model.get("parent"), "builtin/entity", name)
            self.assertIn("gui", model["display"], name)

    def test_recipes(self):
        folder = os.path.join(DATA, "recipe")
        expected = []
        for lamp in LAMP_GEOS:
            expected += [lamp, lamp + NORMALLY_ON, lamp + "_from" + NORMALLY_ON]
        self.assertEqual(sorted(os.listdir(folder)), sorted(n + ".json" for n in expected))
        for lamp in LAMP_GEOS:
            shaped = load(os.path.join(folder, lamp + ".json"))
            self.assertEqual(shaped["type"], "minecraft:crafting_shaped", lamp)
            self.assertEqual(shaped["result"]["id"], f"{NS}:{lamp}", lamp)
            for symbol, ingredient in shaped["key"].items():
                self.assertEqual(len(ingredient), 1, f"{lamp} {symbol}")
                self.assertIn(next(iter(ingredient)), ("item", "tag"), f"{lamp} {symbol}")
                self.assertFalse(next(iter(ingredient.values())).startswith(NS + ":"), f"{lamp} {symbol}")
            self.assertEqual(set("".join(shaped["pattern"])) - {" "}, set(shaped["key"]), lamp)
            # A redstone torch makes the lamp normally on; crafting that alone turns it back.
            on = load(os.path.join(folder, lamp + NORMALLY_ON + ".json"))
            self.assertEqual(on["type"], "minecraft:crafting_shapeless", lamp)
            self.assertEqual(sorted(i["item"] for i in on["ingredients"]),
                             sorted([f"{NS}:{lamp}", "minecraft:redstone_torch"]), lamp)
            self.assertEqual(on["result"]["id"], f"{NS}:{lamp}{NORMALLY_ON}", lamp)
            back = load(os.path.join(folder, lamp + "_from" + NORMALLY_ON + ".json"))
            self.assertEqual([i["item"] for i in back["ingredients"]], [f"{NS}:{lamp}{NORMALLY_ON}"], lamp)
            self.assertEqual(back["result"]["id"], f"{NS}:{lamp}", lamp)

    def test_loot_tables_and_tags(self):
        for name in LAMP_BLOCKS:
            table = load(os.path.join(DATA, "loot_table", "blocks", name + ".json"))
            self.assertEqual(table["pools"][0]["entries"][0]["name"], f"{NS}:{name}")
        self.assertEqual(len(os.listdir(os.path.join(DATA, "loot_table", "blocks"))), len(LAMP_BLOCKS))
        tag = load(os.path.join(RES, "data", "minecraft", "tags", "block", "mineable", "pickaxe.json"))
        self.assertEqual(sorted(tag["values"]), sorted(f"{NS}:{n}" for n in LAMP_BLOCKS))
        casings = load(os.path.join(DATA, "tags", "item", "lamp_casings.json"))
        ids = [entry["id"] for entry in casings["values"]]
        self.assertIn("#create:casing", ids)
        self.assertIn("powergrid:conductive_casing", ids)
        # Neither mod has to be installed.
        self.assertTrue(all(entry["required"] is False for entry in casings["values"]))

    def test_language_file(self):
        lang = load(os.path.join(ASSETS, "lang", "en_us.json"))
        for name in LAMP_BLOCKS:
            self.assertIn(f"block.{NS}.{name}", lang)
        self.assertEqual(lang[f"itemGroup.{NS}"], "Powered Lights")
        for key in (f"{NS}.aim.title", f"{NS}.aim.pan_left", f"{NS}.aim.pan_right", f"{NS}.aim.tilt_up",
                    f"{NS}.aim.tilt_down", f"{NS}.aim.target", f"{NS}.aim.pick", f"{NS}.aim.aimed",
                    f"{NS}.aim.refused", f"{NS}.aim.cancelled"):
            self.assertIn(key, lang)

if __name__ == "__main__":
    unittest.main(argv=[sys.argv[0]])
