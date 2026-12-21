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

- **With Create:** hold right-click on the value box on the face the lamp looks out of for the
  aiming screen: a pan slider, a tilt slider and an *Aim at block…* button. The lamp turns to the
  angle under the mouse as it moves along a slider, so you see where the beam would go; left-click
  sets that slider and leaves the screen open for the other. The mouse wheel moves a degree at a
  time and Shift snaps to 15°. Right-click or Escape closes the screen, and the lamp goes back to
  whatever was last set.
- **Aim at block:** tap the value box, or use the button on the aiming screen. The block you look
  at, at any distance, is outlined; the attack button aims the lamp at it and the use button
  cancels. It stays on until you do one or the other, wherever you walk.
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

## How bright

A floodlight's or spotlight's beam is brightest along its centre line, level 15, and falls away
smoothly to about a third of that at its edge. A surface the beam meets on the slant gets a little
less than one it meets head on, and nothing where the beam comes in at more than 80 degrees from
head on, only runs along a surface, or reaches the far side of a block. A spotlight aimed down a
corridor lights the wall at the end, not the floor on the way there. Tube lights and LED panels
light every surface they see at level 15.

What lands on a surface is ordinary block light, so it spreads from there, one level less per
block. That also means a lit patch can never fall away faster than one level per block: a narrow
spot on a nearby wall looks much the same from centre to edge, and the bright centre shows on wide
beams and distant surfaces. Where beams overlap the brighter one counts. A floodlight or spotlight
gives off no light of its own; a tube light or LED panel glows while it is on.

Light only goes into empty air. A block another mod treats as air but uses for something, like
the one Create keeps between two crushing wheels, is left alone, and the beam passes it.

Config, section `light`:

| Setting | Default | What it does |
|---|---|---|
| `maxLevel` | 15 | Level in the centre of a beam, on a surface met head on. Lower shrinks the glow around lit surfaces and dims them with it. |
| `edgeBrightness` | 0.35 | How bright the edge of a floodlight's or spotlight's beam is, as a share of its centre. 1 lights the whole beam evenly. |
| `angleFalloff` | true | Whether a slanting surface gets less light. False lights a surface the same whichever way it faces. |
| `slantDimming` | 0.5 | How much a slant takes off, 0 to 1. At 1 a surface met 60 degrees from head on gets half the light, at 0.5 about 70%, at 0 all of it. |
| `grazingAngle` | 80 | Surfaces met at more than this many degrees from head on are left dark. |
| `minLevel` | 4 | Places a floodlight or spotlight would light below this level are left dark. |

## The visible beam

Lit floodlights and spotlights draw a faint cone along their beam, cut short at the first block
that stops light. It is only a drawing, made once a frame for the lamps within 112 blocks: what is
lit is decided by the server. It is drawn after all of the world's blocks, which is late enough
that Distant Horizons' blend between near and far terrain does not wipe it out.

Client settings (`config/poweredlights-client.toml`, section `beam`): `enabled`, `opacity`,
`spotlightLength` (16), `floodlightLength` (6) and `blend`, which says how the cone is laid over
what is behind it:

- `HAZE` (the default) moves what is behind towards the beam's colour: the cone shows against the
  dark and leaves what is already bright almost as it was;
- `LIGHTEN` shows the beam's colour, at the strength of `opacity`, wherever what is behind is
  darker, and leaves anything brighter exactly as it was (it wants a higher `opacity`, 0.3 or so);
- `GLOW` adds the beam's light on top, which brightens everything behind it.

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
- a block placed, broken or changed anywhere a beam reaches makes its lamp rebuild (one hidden from
  the lamp behind a wall does not), but after one rebuild the lamp waits a second before starting
  another, so pistons, farms and redstone working inside a beam cost at most one rebuild a second;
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

How bright it is then follows the voltage. A lamp starts to light, faintly, at its minimum voltage
(100 V) and is at full brightness by its full voltage (250 V); in between, the brightness rises in
fifteen equal steps, one for every 10 V. The step sets all of it together: how brightly the beam
lights what it falls on, how much a tube light or LED panel glows, how strong the drawn beam is and
how brightly the lamp's face shines. The face of a lit lamp is drawn as an emissive layer, the same
in the dark as in daylight.

A lamp without power is completely dark. The terminals are the two
brass studs on the lamp's base (on the sides of a tube light's spine, under an LED panel's frame).
Attach wires with the power mod's own wire item, one terminal to each side of your supply. With
both mods installed a lamp can be wired with either.

To the grid a lamp is a plain resistor. On Power Grid the lamp judges its supply by RMS voltage,
smoothed over about half a second, so alternating current works, including slow AC. Defaults
(`config/poweredlights-common.toml`):

| Lamp | Power Grid | Electro Energetics |
|---|---|---|
| Floodlight | 120 Ω, 100 V to 250 V | 250 Ω, 100 V to 250 V |
| Spotlight | 180 Ω, 100 V to 250 V | 400 Ω, 100 V to 250 V |
| Tube light | 240 Ω, 100 V to 250 V | 500 Ω, 100 V to 250 V |
| LED panel | 720 Ω, 100 V to 250 V | 1000 Ω, 100 V to 250 V |

The two voltages are `<lamp>MinVolts` and `<lamp>FullVolts`; setting them equal gives a lamp that
is simply on or off. Other options: `requirePower` (set to `false` to make lamps free again) and
`debounceTicks` (how long the supply must stay above or below a brightness step before the lamp
follows it; default 10). A lamp's current step is its `supply` block state, shown on the F3 screen
when you look at it.

A lamp is a load like any other: the voltage that counts is the one across its own terminals,
which sags below what the generator is set to when the supply is weak or the wires are long. Lamps
in series share the voltage between them. There is no overheating or burn-out.

Each change of step makes a floodlight or spotlight work out its light again, the same as turning
its head does. On a supply that never stops wandering, raise `debounceTicks` to make lamps follow
it less eagerly.

### Versions

Neither power mod has an addon API, so the integration uses their internal classes and is written
against exactly **Power Grid 0.6.2** and **Electro Energetics 1.21.1-1.1.3** (with Create 6.0.10).
A different version may still work. If one has changed something the integration relies on, the mod
logs a single error at startup naming the mod, and lamps then work without power from it.

## Building and testing

```
./gradlew build                    # jar in build/libs, unit tests
./gradlew runGameTestServer        # 71 in-game tests, no optional mods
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

## Known limits

Structures and contraptions turn a lamp's mounting with its block but not where its
head is aimed; a lamp's outline is half a pixel narrower than its hub caps, so a click on a cap goes
past it; a player in adventure mode can change a lamp's casing and nudge its aim; a beam cut off at
an unloaded chunk is not refreshed when that chunk loads; a block changed inside a beam by
something that sends no block update (some commands and mods) goes unnoticed until the lamp next
rebuilds; a claim or protection mod is not consulted when a player re-aims a lamp; without Create
there is no aiming screen and no aim-at-block, only the sneak-click; if Electro Energetics is added to a world that already has lamps, a lamp only becomes a
CEE device once its block state next changes; the startup check for each power mod covers most, not
all, of the internals the integration uses; the drawn beam may blend oddly against water or
stained glass, and under a shader pack it can trail a little behind the world as the camera moves.

## Licence

MIT; see `LICENSE`.
