# Changelog

## Unreleased

- **NeoForge** (Minecraft 1.20.4 to 26.4) and **Forge** (1.18.2 to 26.4) versions, and Fabric for 1.18.2.
- **Open Folder** at the Editing Station and in **View Photos**: opens the folder on your PC where this world's memory card
  photos are kept, with how much space they take.
- The Editing Station takes a camera or drone with a memory card in it, so you no longer have to take the card out first.
- Choosing where photos are saved now opens your system's own folder window instead of a list inside the game.
- Fixed: a tripod broken by anything but a player (a creeper, for example) lost its camera, lens and memory card. They drop now.
- Fixed: a tripod gave two tripods when broken, and one even in creative (Minecraft 26.3 and 26.4).
- Fixed: memory cards could not be crafted (Minecraft 1.20.4).
- Fixed: the view stayed stuck when the tripod you were shooting from was broken, or when you died with the drone out.
- Fixed: leaving a world with the camera up or the drone out could now and then close the whole game (Fabric).
- Fixed: the game didn't start with both this mod and Photomode installed (Minecraft 1.20.1 and older).
- Fixed: Photomode's P key did nothing with both mods installed (Fabric, Minecraft 1.21.8 and older).
- Fixed: pointing at an item in the camera's loadout, the Camera Workbench or the Editing Station showed no name (before
  Minecraft 26.1), and the world behind those screens wasn't darkened (1.20.1 and older).
- Fixed: a print's size was hidden behind its icon in the inventory (Minecraft 1.20.1 to 1.21.4).
- Fixed: the Tone Curve in the photo editor stayed empty until scrolled fully into view (Minecraft 1.21.4).

## 1.1.1 (Fabric: Minecraft 1.19.2 to 26.4)

- More Minecraft versions: 1.19.2, 1.20.1, 1.20.4, 1.20.6, 1.21.1, 1.21.4, 1.21.8, 1.21.10, 1.21.11, 26.1.2, 26.2, 26.3
  and 26.4, each with everything from 1.1.0 (memory cards, the Editing Station, prints and frames).
- HDR bracketing and RAW files are taken out for now. They were still experimental and didn't work properly yet;
  they'll come back once they do.

## 1.1.0 (Minecraft 26.2, Fabric)

The camera now has a full survival loop: **shoot on a memory card, edit at the Editing Station, print, and hang
your photos on the wall.**

### Memory cards
- Four cards: **Basic** (12 photos), **Standard** (36), **Large** (100) and **Pro** (250), made at the ordinary
  crafting table. Each bigger card is crafted from the one before it and keeps its photos and name.
- The camera body and the drone need a card to take photos. With no card, or a full one, the shutter doesn't fire
  and a message tells you why. The creative camera doesn't use a card and saves straight to your PC.
- Photos stay on the card (kept with the world) until you save them to your PC at the Editing Station.
- **View Photos** (Shot tab) shows the card's photos inside the camera: look through them, delete one, or format the card.
- The drone has its own card slot: press the inventory key while it flies, or sneak + right-click it.

### Editing Station (new block)
- Put a card in to list its photos. Pick one to see it large, then **Edit**, **Print** or **Save to PC**.
- **Edit** opens the full editor on that photo (grade, curves, masks, LUTs) with undo / redo (Ctrl+Z, Ctrl+Y).
  The original on the card is never changed; the edit is kept beside it and can be reset.
- **Save to PC** writes the photo to the game's `screenshots` folder, or to a folder you pick in the game.
- Delete photos or format the card here too.

### Prints
- Print a photo at the station in four sizes, 1 to 4 blocks along the long edge, for paper plus a frame item.
- The frame item sets the look: a **dye** gives a paper border in that colour, any **block** gives a thin frame
  made from that block's texture.
- Right-click a wall to hang a print. Holding one shows a see-through preview where it will go (red if it doesn't fit).
- In your inventory a print shows the photo itself, with its size in the corner.

### Camera
- The menu, editor, focus, weather and photo engine now match the Photomode mod: the same tabs and side windows,
  the tone curve, masks, `.cube` LUT import, recipe import / export, 16-bit PNG photos, and fog, rain, snow and
  storm overlays.
- The Editor, Time / Weather and Freeze Time belong to the creative camera. Settings made there are kept, but have
  no effect on the camera body or the drone.
- The camera, drone and workbench screens now look like the game's own menus.
- Photos are capped at 8192 pixels on the long side, with or without a shader pack.
- The default save folder is now the game's `screenshots` folder (it was `photos`). Pick another one in the game
  on the Shot tab or at the station.

### Fixes
- The ND filter made pictures nearly black at any shutter speed.
- A right-click shorter than one game tick was missed.

## 1.0.2

- Long exposures save at the resolution you picked (they were capped at 4096 px).
- Long exposures without a shader pack no longer get the colour grade twice.
- "Enhanced" is now called RAW (`..._RAW.png`).
- A bracket with HDR Merge on but no shader pack says it saves each frame separately.
