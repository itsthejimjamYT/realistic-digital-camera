# Changelog

## 1.2.1 (Fabric, NeoForge and Forge: Minecraft 1.18.2 to 26.4)

- The system's own window for picking a folder, a recipe or a LUT is now opened with Minecraft's own Java. On Windows it was opened
  with PowerShell before. It looks the same and comes up faster.
- On macOS and Linux the same windows now come from the library the game itself uses.

## 1.2.0 (Fabric, NeoForge and Forge: Minecraft 1.18.2 to 26.4)

- **Standing prints**: right-click the top of a block with a print and it stands there, leaning back on a little leg.
  Right-click it to turn it (with Shift the other way).
- A new print size at the Editing Station, **XS**: half a block, for tables and shelves.
- **Photo Album** (a book, two paper, two leather): holds 64 prints. Write a line under each photo, look at one large, move
  them around and take them out again.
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
- Fixed: the game could crash when resource packs were reloaded (F3 + T, or changing packs) and a camera was used after it
  (Minecraft 1.21.5 and newer).
- Fixed: with a shader pack in windowed mode, the game's window grew to the photo's size while a photo was taken, and up to
  Minecraft 1.21.4 the held picture was shown magnified.
- Fixed: a small stutter several times a second while the light meter or histogram was on (Minecraft 1.21.4 and older).
- Fixed: a typing mistake in the settings file reset every setting. The file is now kept as `realcamera.json.bad`.
- Fixed: LUTs and recipes with an unusual character in them could not be loaded, and LUTs made for their own input range
  (`DOMAIN_MIN` / `DOMAIN_MAX`) gave wrong colors.
- Fixed: Shift + wheel (and for some, the wheel) did nothing on many sliders in the Editor and Time / Weather.
- Fixed: a long exposure too big for the game's memory crashed it or came out as a single sharp frame. You now get a message.
- Fixed: the camera's timing could get in the way of the F3 screen's and Iris's on Minecraft 26.1 and older.
- Fixed: autofocus could stop for good if one of its readings got lost.
- Fixed: the focus point could be put on the black bars beside the framed picture, and the photo then focused somewhere else than
  the viewfinder showed.
- Fixed: tilting the lens, or turning Double Exposure on, moved the settings along under the mouse, so the next click could hit
  another one. Settings that have no use at the moment are now grey instead of hidden.
- Fixed: a short message ("Saved ...") could be hidden behind an open list or side window of the camera's menu. It has a dark plate
  behind it now, so it can be read on a bright picture.
- Fixed: with Sodium 0.8 on Minecraft 1.21.1 the window showed a corner of the photo, magnified, while it was taken.
- Fixed: gear in the camera's loadout could be doubled or lost when the camera left your hand, you died or the game closed
  while the loadout was open. Every change is now kept at once, and only in that camera.
- Fixed: a photo could go missing from its card, or land on another camera's, when you left the world, opened the loadout or
  switched cameras while it was being saved.
- Fixed: crafting a drone from a camera with gear in it destroyed the gear. The memory card moves into the drone, and lens and
  filter come back.
- Fixed: a menu opened while a photo was being taken could end up in the picture, and the pause menu during a long exposure
  looked like a frozen game. The photo is now cancelled with a message. Right-click cancels a long exposure too.
- Fixed: right-click to put the camera down also opened the chest, door or trade behind it, or the lens menu while sneaking.
- Fixed: the drone could start stuck inside a wall. Number keys and Q while it flies no longer mix up or drop your items, and
  teleports work while it flies.
- Fixed: a drone or camera used from the offhand could not take photos. You are now told to hold it in your main hand.
- Fixed: switching to another camera with its number key kept the first one's lens and filter.
- Fixed: a photo undid your own `/tick freeze`; leaving a world with time frozen froze the next world too (1.20.1 and older).
- Fixed: the rain could be wrong after using the creative camera's Game Weather.
- Fixed: in Edit Photo, Escape could throw away edits without asking, and edits were lost when the station closed by itself.
- Fixed: slider knobs in the Editor were not quite where you clicked; Reset Page did nothing for Editor and Time / Weather.
- Fixed: a saved recipe that uses a Custom film recipe now holds that recipe itself, not only its name.
- Importing and saving recipes also uses your system's own file window, outside the game.
- An axe works on the Camera Workbench and Editing Station, a pickaxe on the tripod, and the recipe book shows the recipes.
- Fixed: folder names and keys with letters like ö or Я showed as question marks in the camera's menu.
- Fixed: the "walk to compose" line stayed on the screen for a few seconds after hiding the menus (H) or putting the camera down.
- Fixed: Show Depth turned white with a bright exposure; exposure, recipes and edits no longer touch it.
- Fixed: on 1.18.2 and 1.19.2 letter keys were shown in small letters.
- Fixed: a film recipe turned down to 0% kept its grain and clarity.
- Fixed: the level number stayed in the viewfinder (Minecraft 1.20.6 to 1.21.4).
- Fixed: a filled shulker box could be used up as a print's frame.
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
