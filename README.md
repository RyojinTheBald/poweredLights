# Powered Lights

Aimable industrial lamps for **Minecraft 1.21.1 / NeoForge 21.1** that light large areas with real
light, wear Create casings, and can run on electricity from **Create: Power Grid** and/or
**Create: Electro Energetics**.

Requires GeckoLib 4.9+. Create, Power Grid, Electro Energetics, FramedBlocks and Veil are optional.

## What is in it

Four lamps, each also as a *normally on* variant (on without a redstone signal, off with one):

| Lamp | Id | Beam | Notes |
|---|---|---|---|
| Floodlight | `floodlight` | 45° half-angle, 48 blocks | pans and tilts |
| Spotlight | `spotlight` | 15° half-angle, 48 blocks | pans and tilts |
| Tube Light | `tube_light` | 75°, straight down, 48 blocks | two blocks long, ceiling only |
| LED Panel | `led_panel` | 75°, 20 blocks | any face |

Normally-on variants are `<id>_normally_on`: craft a lamp with a redstone torch; craft the result
alone to turn it back. The invisible light a beam leaves is `beam_light`.

## Aiming

Floodlights and spotlights point anywhere in front of their mounting surface: pan −179…180°, tilt
−90…90°. Tilt swings the head away from straight out; with no pan it leans up on a wall and north
on a floor or ceiling, and pan carries that lean round. A lamp placed on a floor or ceiling starts
turned so that tilting leans it the way you were looking.

- **With Create:** hold right-click on the value box on the face the lamp looks out of for the board
  (Pan left / Pan right / Tilt up / Tilt down / Aim at block…). Tap the box, or choose the last row,
  then right-click a block to aim at it; sneak-click cancels.
- **Without Create:** sneak-click a face of the lamp with an empty hand and the head swings 15°
  towards that face.

The beam is rebuilt half a second after the aim stops changing.

## Casings

A lamp's base, arms and drum are drawn with the texture of a casing block. Right-click a lamp with
a casing to change it; the casing is not used up, and it changes nothing but the look.

- With Create installed a new lamp wears the andesite casing. Without Create it wears a built-in
  timber-and-iron texture, and there are no casings to apply unless a datapack adds some.
- Accepted: anything in the item tag `poweredlights:lamp_casings` (which lists Create's
  `#create:casing` and Power Grid's `powergrid:conductive_casing`), and any block that is one of
  Create's casing blocks, which covers casings other mods add. To allow any other block, add it to
  the tag.
- The lamp shows whatever texture that block has on its north face, taken from the mod or resource
  pack that provides it. Animated textures are not supported.

## What stops a beam

Light lands in the air beside any block a beam can see. A beam goes through what vanilla light goes
through freely, and is stopped by the rest:

- **Pass:** glass, stained glass, panes, iron bars, fences, walls, trapdoors, doors, and in general
  anything that is not a full block and does not shade by its shape: chests, hoppers, lanterns,
  anvils, carpets, plants, Create shafts, cogs and belts, and other lamps.
- **Stop:** full blocks; slabs, stairs, snow layers, farmland and other blocks that shade by their
  shape; and blocks that dim light, such as leaves, ice, slime and tinted glass.

A waterlogged block behaves like the same block dry; water alone neither stops a beam nor holds
light. Whether a position can be seen is decided along the exact straight line from the lamp's
block to it, so a one-block wall shades what is behind it, and light does not squeeze between two
blocks that touch only at an edge.

- A Create copycat is judged by the block applied to it: glass lets the beam through, stone does
  not, and a bare copycat does not. Changing its material relights the lamps shining on it.
- A FramedBlocks block is judged by its camo in the same way (the mod reports this itself). A
  double block lets the beam through only if both halves do.

## The visible beam

Lit floodlights and spotlights draw a faint cone along their beam, cut short at the first block
that stops light. It is only a drawing, made once a frame for the lamps within 112 blocks: what is
lit is decided by the server. It is drawn after all of the world's blocks, which is late enough
that Distant Horizons' blend between near and far terrain does not wipe it out. Client settings (`config/poweredlights-client.toml`, section `beam`):
`enabled`, `opacity`, `spotlightLength` (16), `floodlightLength` (6).

With the **Veil** mod installed, the 16 lit floodlights and spotlights nearest the camera also get
a Veil light each, which brightens the surfaces the beam falls on (`beam.veil`, on by default).
This is skipped when Iris is installed, because Veil's lights do not work alongside it. Veil is
never required. A Veil light is not real light: it reaches about twice as far as the beam's centre
line gets, and Veil shades it (`beam.veilShadows`) only near the player and only behind full
blocks, so some of it can show through walls.

## Performance

Working out where a beam lands is the expensive part, so it is rationed:

- only the box around the beam's cone is walked, stretches through the inside of empty chunk
  sections are skipped unread, and each block is read once per rebuild;
- a rebuild adds and removes only the light blocks that differ from before;
- rebuilds are spread over ticks under a budget shared between every lamp that has work to do, so
  one constantly-rebuilding lamp slows the others in proportion instead of shutting them out;
- after blocks change inside a beam (pistons, farms, doors) the lamp waits a second from the end of
  its last rebuild before starting another;
- a lamp never loads or generates a chunk to work out its beam.

Measured in the tests, one full rebuild over open ground (single cold runs, so rough):

| Beam | Brute force | Scan | Blocks read |
|---|---|---|---|
| Spotlight (15°) | about 120 ms | about 3 ms | 8,700 |
| Floodlight (45°) | about 80 ms | about 10 ms | 65,000 |
| Tube light (75°) | about 100 ms | about 23 ms | 152,000 |

With the defaults that cost is spread over a few ticks. Config, section `performance`:
`maxLightReadsPerTick` (20000), `maxLightChangesPerTick` (1500), `rebuildCooldownTicks` (20),
`aimSettleTicks` (10).

## Power

With neither power mod installed, lamps need only redstone.

With Power Grid or Electro Energetics installed, a lamp lights only when **both** hold:

1. its redstone condition (a lamp needs a signal, a normally-on lamp needs none), and
2. there is at least the minimum voltage across its two terminals.

A lamp without power is completely dark: no beam and no glow of its own. The terminals are the two
brass studs on the lamp's base (on the sides of a tube light's spine, under an LED panel's frame).
Attach wires with the power mod's own wire item, one terminal to each side of your supply. With
both mods installed a lamp can be wired with either.

To the grid a lamp is a plain resistor. On Power Grid the lamp judges its supply by RMS voltage,
smoothed over about half a second, so alternating current works, including slow AC. Defaults
(`config/poweredlights-common.toml`):

| Lamp | Power Grid | Electro Energetics |
|---|---|---|
| Floodlight | 120 Ω, lights from 100 V | 250 Ω, lights from 100 V |
| Spotlight | 180 Ω, lights from 100 V | 400 Ω, lights from 100 V |
| Tube light | 240 Ω, lights from 100 V | 500 Ω, lights from 100 V |
| LED panel | 720 Ω, lights from 100 V | 1000 Ω, lights from 100 V |

Other options: `requirePower` (set to `false` to make lamps free again) and `debounceTicks` (how
long the supply must stay above or below the minimum before the lamp switches; default 10).

There is no dimming, overheating or burn-out.

### Versions

Neither power mod has an addon API, so the integration uses their internal classes and is written
against exactly **Power Grid 0.6.2** and **Electro Energetics 1.21.1-1.1.3** (with Create 6.0.10).
A different version may still work. If one has changed something the integration relies on, the mod
logs a single error at startup naming the mod, and lamps then work without power from it.

## Building and testing

```
./gradlew build                    # jar in build/libs, unit tests
./gradlew runGameTestServer        # 52 in-game tests, no optional mods
./gradlew runGameTestServerPower   # the same with Create, Electro Energetics and FramedBlocks installed
python3 -I tools/test_make_assets.py
tools/boot_test.sh none|pg|cee|both   # real server, built jar, chosen optional mods
```

`tools/boot_test.sh` installs a NeoForge server under `build/boot-test`, adds the built jar and the
chosen mods, and runs the same in-game tests there (started with `-Dpoweredlights.selftest=true`).
It is the only way to test with Power Grid, which cannot start in a development environment.

`python3 -I tools/make_assets.py src/main/resources --studs tools/studs.json` rewrites every
resource. To change how something looks, change the drawing code there and run it again; the test
fails if the committed files differ from what it writes.

`./gradlew runClientPower` starts the client with Create installed, for looking at casings;
add `-PwithVeil` to load Veil as well.

How a lamp is mounted is described once, in `block/MountFrame.java`; its outline, terminals, beam
direction and the pose of its model all come from there, and what tells the four lamps apart is the
table in `block/LampFamily.java`.

## Verified, and not

Verified by the tests above, in development and on real servers in all four combinations (no
optional mods; Power Grid; Electro Energetics; both): the mod loads; lamps respond to redstone and
glow only while lit; beams are placed and fully removed, including when the block entity goes
first; see-through blocks pass a beam and opaque ones stop it; copycats and framed blocks follow
the block they show (development run with Create and FramedBlocks); a lamp wired to each power
mod's creative source lights, and goes dark when the supply drops or is removed; a lamp on Power
Grid stays lit on slow alternating current; every terminal can be clicked from the lamp's front;
casings are applied through the game's own right-click path.

Checked by launching the client with software rendering and Create installed
(`docs/verification/`): every lamp on floors, walls and ceilings, lit and unlit, with a turned
base, and item icons (`lamps-overview.png`); five aimed lamps pointing their heads and drawn beams
at the marker blocks their real beams were aimed at (`aimed-lamps.png`,
`aimed-lamps-from-behind.png`). The casing close-ups, the tube light and the beams at night with
Veil loaded were taken with earlier builds of the same models.

Veil: on this machine's software renderer the client started with Veil 4.5.2, the integration
loaded without errors with shadows on, and a smooth pool of light appeared where a spotlight's beam
meets the ground (`beams-veil.png`). It has not been seen on a real GPU, with Sable's older Veil, or
next to Sodium; whether Veil's shadows actually hold its light back behind a wall was not checked;
and its brightness has not been tuned by eye.

Not verified: Create's value box and slider board as drawn and used by hand (their logic is tested
through the same server-side calls Create makes); applying a casing or attaching a wire by hand;
Power Grid's conductive casing on screen (Power Grid cannot run in a development client); lamps on
a real moving contraption; the item icon's head pose after its last adjustment; the drawn beam
with Distant Horizons installed (when it is drawn was chosen from reading that mod's 3.4 source and
the game's render order, not from seeing the two run together).

Known limits: structures and contraptions turn a lamp's mounting with its block but not where its
head is aimed; a lamp's outline is half a pixel narrower than its hub caps, so a click on a cap goes
past it; a player in adventure mode can change a lamp's casing and nudge its aim; a beam cut off at
an unloaded chunk is not refreshed when that chunk loads; a change inside a beam is noticed when
one of the lamp's light blocks is beside it, which is the usual case but not every case; while a
player is choosing a target, a claim or protection mod is not consulted about the lamp being
re-aimed; if Electro Energetics is added to a world that already has lamps, a lamp only becomes a
CEE device once its block state next changes; the startup check for each power mod covers most, not
all, of the internals the integration uses; the drawn beam is strong in daylight and may blend
oddly against water or stained glass (`beam.opacity` tones it down).

## Licence

MIT; see `LICENSE`.
