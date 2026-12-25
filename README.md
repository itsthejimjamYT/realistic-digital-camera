# Realistic Digital Camera

A mod for Fabric, NeoForge and Forge that adds a **fully functional digital camera** to Minecraft.

> **Minecraft versions:**
> - **Fabric:** 1.18.2, 1.19.2, 1.20.1, 1.20.4, 1.20.6, 1.21.1, 1.21.4, 1.21.8, 1.21.10, 1.21.11, 26.1.2, 26.2, 26.3, 26.4
> - **NeoForge:** 1.20.4, 1.20.6, 1.21.1, 1.21.4, 1.21.8, 1.21.10, 1.21.11, 26.1.2, 26.2, 26.3, 26.4
> - **Forge:** 1.18.2, 1.19.2, 1.20.1, 1.21.4, 1.21.8, 1.21.10, 1.21.11, 26.1.2, 26.2, 26.3, 26.4
>
> One build per loader and version: pick the jar whose name has your loader and ends in your Minecraft version.

Pick an exposure mode, dial in aperture / shutter / ISO (or let the
camera do it), fit a lens and a filter, choose your focus point, and take a shot that
renders real optical depth of field. Every photo is written out as a PNG on your PC.

## The camera

- **Exposure modes** — **P** (program / auto), **A** (aperture priority), **S** (shutter
  priority) and **M** (full manual), plus an Auto ISO option. A live light meter and RGB
  histogram show what you're metering.
- **Exposure controls** — aperture, shutter speed (1/8000 s to 30 s), ISO, and exposure
  compensation, all in real third-stop steps.
- **Lenses** — 6 primes and 5 zooms, 14 mm to 200–600 mm. Each lens sets the usable zoom
  range; primes lock it. Zooms with a variable maximum aperture lose light as you zoom
  in, like the real thing. Long teles carry a tripod foot.
- **Filters** — ND (long exposures in daylight), circular polarizer, and mist / diffusion.
- **Memory cards** — the camera body and the drone save to a card: 12, 36, 100 or 250 photos. Made at the ordinary crafting table;
  each bigger card is made from the one before it and keeps its photos. The photos stay on the card (kept with
  the world) until you save them to your PC at the Editing Station. Delete photos or format the card there, or from
  **View Photos** in the camera's menu. Both have an **Open Folder** button that opens this world's card photos on your PC and
  shows how much space they take. The drone takes a card too: press the inventory key while it flies, or sneak + right-click it.
- **Editing Station** (glass panes, iron, redstone, planks) — put in a card (or the camera or drone it is in), pick a photo and grade it with the full
  editor (Ctrl+Z undoes, Ctrl+Y redoes), then save it to your PC (the game's `screenshots` folder, or one you pick there). The original on the card is always kept.
- **Prints** — the station also turns photos into prints, half a block to 4 blocks long, for paper and a frame: a dye for a border in that colour, or any block for a frame that looks like it. Right-click a wall to hang one, or the top of a block to stand it there.
- **Photo Album** — a book for your prints, with a line of writing under each photo.
- **Depth of field** — physically based, driven by focal length and aperture, focused on
  a point you pick from the scene. Works with vanilla rendering and with shader packs.
- **Focus** — pick a point, or let the focus follow you or a creature. Tilt and shift work
  like a tilt-shift lens.
- **Film looks** — a set of built-in color grades plus three editable custom recipes:
  film-sim base, dynamic range, highlight / shadow tone, color, split-toning, grain and
  a matte fade. Quick tweaks, grain, vignette, bloom and chromatic aberration on top.
- **Editor** (creative camera) — grade the picture with masks, curves and color controls, load a LUT, and
  save or import a look as a file.
- **Time & weather** (creative camera) — freeze time, change the time of day you see, and add fog, rain,
  snow, wind and storms to the picture. The world itself isn't changed.
- **Tripod** — a placeable stand for locked-off shots. The mounted camera shows whatever
  lens is fitted and points the way you were facing when you set it down.
- **Composition aids** — aspect-ratio framing guides, rule-of-thirds / golden / centre
  grids, a focus-peaking and clipping-warning overlay.
- **Output** — photos at 1× to 4× your screen size as 16-bit or 8-bit PNG, long exposure,
  and double exposure.

## Crafting

The **camera body**, the **Camera Workbench**, the **Editing Station** and the **memory cards** are crafted
at a normal crafting table. **Lenses, filters, the tripod and the camera drone** are crafted at the **Camera
Workbench**. Install [JEI](https://modrinth.com/mod/jei) to browse the recipes in-game —
its **+** button lays one straight into the bench from your inventory.

### Camera body &amp; workbench &nbsp;·&nbsp; *crafting table*

| Camera Body | Camera Workbench |
| :---: | :---: |
| ![Camera Body recipe](Docs/CameraBodyCraftingRecipe.png) | ![Camera Workbench recipe](Docs/CameraWorkbenchCraftingRecipe.png) |

### Editing Station & Photo Album &nbsp;·&nbsp; *crafting table*

Any planks work for the Editing Station.

| Editing Station | Photo Album |
| :---: | :---: |
| ![Editing Station recipe](Docs/EditingStationCraftingRecipe.png) | ![Photo Album recipe](Docs/PhotoAlbumCraftingRecipe.png) |

### Memory cards &nbsp;·&nbsp; *crafting table*

Each bigger card is made from the one before it and keeps its photos.

| Basic (12 photos) | Standard (36) |
| :---: | :---: |
| ![Basic memory card recipe](Docs/MemoryCardBasicCraftingRecipe.png) | ![Standard memory card recipe](Docs/MemoryCardStandardCraftingRecipe.png) |

| Large (100) | Pro (250) |
| :---: | :---: |
| ![Large memory card recipe](Docs/MemoryCardLargeCraftingRecipe.png) | ![Pro memory card recipe](Docs/MemoryCardProCraftingRecipe.png) |

### Prints &nbsp;·&nbsp; *Editing Station*

Pick a photo on the card and a size. A print costs 1 paper per block of print, plus a frame item: 1 dye or block per
4 blocks of print (at least 1). A dye gives a coloured paper border, a block gives a frame made from that block.

Right-click a wall to hang a print. Right-click the top of a block (a table, a shelf, a slab) and it stands there, leaning
back on a little leg; right-click it to turn it, with Shift the other way.

| Size | Long edge |
| :---: | :---: |
| XS | half a block |
| S | 1 block |
| M | 2 blocks |
| L | 3 blocks |
| XL | 4 blocks |

### Tripod &amp; drone &nbsp;·&nbsp; *Camera Workbench*

| Tripod | Camera Drone |
| :---: | :---: |
| ![Tripod recipe](Docs/TripodCraftingRecipe.png) | ![Drone recipe](Docs/DroneCraftingRecipe.png) |

### Filters &nbsp;·&nbsp; *Camera Workbench*

| ND | Polarizer | Mist |
| :---: | :---: | :---: |
| ![ND filter recipe](Docs/NDFilterCraftingRecipe.png) | ![Polarizer recipe](Docs/PolarizerFilterCraftingRecipe.png) | ![Mist filter recipe](Docs/MistFilterCraftingRecipe.png) |

### Lenses &nbsp;·&nbsp; *Camera Workbench*

<details>
<summary><b>Primes</b> — 14, 24, 35, 50, 85, 135&nbsp;mm</summary>

| 14&nbsp;mm | 24&nbsp;mm | 35&nbsp;mm |
| :---: | :---: | :---: |
| ![14mm recipe](Docs/14mmLensCraftingRecipe.png) | ![24mm recipe](Docs/24mmLensCraftingRecipe.png) | ![35mm recipe](Docs/35mmLensCraftingRecipe.png) |

| 50&nbsp;mm | 85&nbsp;mm | 135&nbsp;mm |
| :---: | :---: | :---: |
| ![50mm recipe](Docs/50mmLensCraftingRecipe.png) | ![85mm recipe](Docs/85mmLensCraftingRecipe.png) | ![135mm recipe](Docs/135mmLensCraftingRecipe.png) |

</details>

<details>
<summary><b>Zooms</b> — 16–35, 24–70, 70–200, 100–400, 200–600&nbsp;mm</summary>

| 16–35&nbsp;mm | 24–70&nbsp;mm | 70–200&nbsp;mm |
| :---: | :---: | :---: |
| ![16-35mm recipe](Docs/16-35mmLensCraftingRecipe.png) | ![24-70mm recipe](Docs/24-70mmLensCraftingRecipe.png) | ![70-200mm recipe](Docs/70-200mmLensCraftingRecipe.png) |

| 100–400&nbsp;mm | 200–600&nbsp;mm | &nbsp; |
| :---: | :---: | :---: |
| ![100-400mm recipe](Docs/100-400mmLensCraftingRecipe.png) | ![200-600mm recipe](Docs/200-600mmLensCraftingRecipe.png) | &nbsp; |

</details>

## Where your photos go

The camera body and the drone save to their **memory card**. The card's photos are kept with the world until you
save them to your PC at the **Editing Station** (**Save to PC**). The creative camera saves straight to your PC.

Photos saved to the PC go to the game's **`screenshots`** folder:

```
C:\Users\<you>\AppData\Roaming\.minecraft\screenshots\
```

If you run a custom launcher (CurseForge, Modrinth App, Prism, MultiMC, …), it's the `screenshots` folder
inside that instance / profile's game folder instead. Pick another folder at the station or on the **Shot** tab.

## Install

1. Install [Fabric Loader](https://fabricmc.net/use/installer/), [NeoForge](https://neoforged.net/) or
   [Forge](https://files.minecraftforge.net/) for your Minecraft version.
2. Download the mod `.jar` from CurseForge or the [Releases](../../releases) page: pick the build
   for your loader and version (`realcamera-<loader>-<mod version>+<Minecraft version>.jar`).
3. Drop it into your `mods/` folder. On Fabric, add [Fabric API](https://modrinth.com/mod/fabric-api) for the
   same version.
4. Optional, on Fabric only: **Mod Menu** + **Cloth Config** for the in-game settings screen, and **JEI**
   for the Camera Workbench recipes.

## Controls

Right-click a camera to pick it up. Then:

| Key | Action |
|---|---|
| `Tab` | open / close the settings panel |
| Scroll | zoom |
| `F` | pick the focus point |
| Left click or `F8` | take the photo |
| Right click | put the camera down |
| Inventory key | change the lens and filter (camera body) |
| `X` | freeze time (creative camera) |
| `H` | hide everything but the picture |
| `B` | keep the blur on while the menu is open |
| `F6` | show the game's own HUD |
| `Ctrl` + `H` | all keys, and change them |

## Changes

See [CHANGELOG.md](CHANGELOG.md).

## Building

Needs JDK 25.

```
./gradlew build
```

One jar per loader and version is written to `versions/<version>-<loader>/build/libs/`.

## License

[MIT](LICENSE).
