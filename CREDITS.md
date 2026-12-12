# Origin of the features

This file answers a single question: **What in ShokiMod comes from where?**

It is not a courtesy but an obligation. ShokiMod is licensed under LGPL-3.0, and whoever
builds in other people's work names them — even when only the idea was taken
and not a single line.

Measured as of 13 September 2026 (version 1.6.3).

---

## Summary

ShokiMod is a **fork of [GanKura](https://github.com/GanKuraDee/GanKura)**. It
remains one, too: the history is in the repo, the licence is inherited from there, and
a few files are still there almost unchanged.

It is no longer a *copycat* of GanKura. The comparison against the branch point
(`39d3901`, GanKura 6.4.0 of 22 August 2026) across 143 own commits:

| | Lines | Share |
|---|---:|---:|
| practically unchanged from GanKura | 532 | 2.6% |
| from GanKura, reworked | 475 | 2.3% |
| by ShokiTeufel | 19,337 | **95.1%** |

Of GanKura's 111 Java files, 83 have been deleted, and 89 new ones have been added. Six
files are still more than 95% original.

The more accurate description is therefore: **a fork of GanKura in which there is hardly
anything of GanKura left — and a compilation of features rebuilt from other
mods, plus a larger part of its own.**

---

## What is left of GanKura

Almost unchanged (more than 95% identical):

| File | What it does |
|---|---|
| `ColorPickerScreen`, `ColorPalette`, `ColorSwatchButton` | The colour picker that all markers use |
| `ScoreboardUtils` | Reading the sidebar |
| `FloorDropHandler` | Marking items found on the floor (GanKura in turn had it from Skyblocker) |
| `HudRenderMixin`, `GizmoTextFogMixin` | Drawing hook points |

Reworked, but recognisably GanKura:

`BossNameplateRenderer`, `EntityTracerRenderer`, `PlayerGlowingMixin`,
`ArmorStandHeadOnlyGlowMixin`, `FloorDropParticleMixin`, `LocationScanner`,
`TabListScanner`, `ModMenuIntegration`, `WorldTextRenderMixin`.

Rewritten beyond recognition, idea from GanKura:

`EntityHighlightManager` (2007 → 388 lines), `MobVisual` (432 → 46),
`WorldTextRenderer` (259 → 73), `GameState` (307 → 29), `ModConstants` (233 → 22),
`HudRenderer`, `NetworkHandler`, `EntityGlowingMixin`, `DayHud`.

**What no longer exists from GanKura:** all the area minibosses (Broodmother,
Ashfang, Golem, Dragon, Magma Boss …) with Stage Announce, HP HUD, DPS calculator and
loot quality; the Custom Waypoints; the armor, equipment, quiver, ferocity, yaw/pitch
and armor stack HUDs; the warp cooldown queue; the server reboot alarm; the menu keyboard shortcuts.
Verified: none of these words still appears in today's source code.

---

## Rebuilt from other mods

### Critter Safari Tracker (MIT, Rok)

The entire Safari side goes back to crittermod.

| Feature | What was taken |
|---|---|
| Critter species list | Species and counts per biome (`Critters`) |
| “Still missing” display | Structure and lines (`MissingHud`) |
| Progress display | Rebuild of the CritterHud (`ProgressHud`) |
| Nest counter | Rebuild of the NestTracker |
| Walls and Rockmite Mounds | Coordinates and detection rule (`SafariExtras`) |
| Full-screen overlay | Structure of the FullScreenAlert (template “Alert band” in `BannerDesign`, formerly `AlertBanner`) |
| Box layout | The panel structure of both displays (`HudPanel`) |
| Biome colours | Order and colours (`SafariBiome`) |
| Shiny detection | The check behind the prefix (`SparklingTarget`) |
| World text outline | Only a frame, no fill |

### Skysoft (LGPL-3.0-only / LGPL-2.1-only, Akinsoft)

| Feature | What was taken |
|---|---|
| Rare Drop Titles | The basic structure of the find alarm (`RareLootHandler`) |
| Rare Loot Sharing | Sharing to party and guild, including the wording of the templates |
| Find detection | Ported from RareLootChatParser, RareLootItemIds, RareLootDisplayNames |
| Price resolution | Order and sources from RareLootValueResolver (`ItemValue`) |
| Profit/h | The idea of not counting pauses (`HuntingTracker`) |
| Find detection from the inventory | The method itself: recounting every tick instead of reading the chat, with a settling time after a change and blindness while a container is open — from SkyBlockInventoryChanges / ProfitTrackerItemTracking (`ItemChanges`) |
| Profit tracker | Structure and operating idea: selection per item, own sale type per item, price sources Instant Sell / Sell Order / NPC (`ProfitTracker`, `ProfitItemScreen`) |
| Adding an item from the inventory to the tracker | The “Add Item” way, “Inventory” mode: clicking an item in your own inventory (`ProfitTrackerHudControls.wasInventoryItemAdded`, `TrackedItemSelectionPanel`). Booking is done differently: Skysoft adds the item to a fixed list, here the stack goes into the box as a find (`InventoryPick`, `ProfitTracker.takeIn`) |

### Skyblocker (LGPL-3.0-or-later, SkyblockerMod)

| Feature | What was taken |
|---|---|
| Chat rules | Scope of functions: hide, replace, action bar, overlay, toast, sound |
| Area list | Location enum as the base stock (`KnownAreas`) |
| Toast | Structure of the BasicToast (`ShokiModToast`) |
| Special Effects | The finding of which two game features can do this (`SpecialEffects`) |
| Dye drop line | The pattern by which Hypixel's message can be read |
| Price fallback | hysky.de as a lowest-price source |
| Floor Drops | Indirectly — GanKura had it from there |
| Own slayer boss | How it is recognised: the name on the boss's name tag; who it belongs to is said by the line “Spawned by: <Name>” next to it, otherwise by the sidebar (`SlayerBossTarget`, `EntityHighlightManager`) |
| Slayer boss spawned | How it is seen: the line “Slay the boss!” in the “Slayer Quest” box of the sidebar (`SlayerBossSpawn`) |
| Slayer minibosses | The names of the minibosses per slayer (`SlayerMinibossTarget`) - the same in Skyblocker's `SlayerType` and SkyHanni |
| Garden Plots Widget | The map of the plots (`PlotGrid`, `PlotsState`, `GardenPlotsHud`; settings `GardenPlotsCategory`): Skyblocker's `GardenPlotsWidget`. Rules: a grid of five by five plots, the barn in the middle, the numbers 1 to 24 at fixed places (the table matches SkyHanni's `GardenPlotApi`); the infested plots are listed in the line “Plots: 4, 12, 13” of the “Pests” widget of the tab list; a click on a plot sends `/plottp <Nummer>`, on the barn `/plottp barn`; “Close Inventory on Teleport”. Own additions: not a widget next to the inventory, but a box of the HUD editor with five lines of text (two-digit numbers, infested ones red, your own plot green), the click is accepted by the existing way for clicks on boxes while the inventory is open. **Not taken:** the own symbols per plot (right click), the buttons “Open Desk”, “TP to Garden spawn” and “Set Garden spawn”, reading in the plot names from “Configure Plots”, hiding the status effects |
| Input Calculator | Calculating on SkyBlock's number signs (`InputCalculator`, `SignInputRules`, `SignCalculator`, `SignCalculatorMixin`; setting `InputCalculatorCategory`): Skyblocker's `SignCalculator` and `AbstractSignEditScreenMixin`. Rules: On a number sign (second line fifteen arrows, or six; not a search sign, whose third line ends in “your” or “query”, and not “Enter name”) “input = result” with thousands commas is shown in green below the title, an error in red; on finishing, the result replaces a calculation (quantity rounded to whole numbers, price to two decimal places; a price sign is recognised by the word “price” in the third line); k, m, b for thousand, million, billion. Own additions: an own small parser (power before multiplication/division before addition/subtraction, parentheses, sign) without functions; a number on its own or with k/m/b stays as it was typed (Hypixel understands that itself); a negative or too long result replaces nothing; the injection point is in the non-required mixin configuration. **Not taken:** the functions (sqrt, log, sin ...), the options “Requires Equals” and “Close Signs With Enter”, the auction's bid input and the Bazaar quick quantities |
| Order icons (since 2.6.10) | The small symbols at the top left of an order's slot in “Your/Co-op Bazaar Orders” (`BazaarHelpers.iconFor`, `WindowHighlights.markIcon`/`onSlotDrawn`; setting “Order icons” in `BazaarHelpersCategory`): Skyblocker's `BazaarHelper`. Rules: If something is ready to be claimed (the last line of the description is “Click to claim!”) and “Filled: … n%” is there, it is a yellow percent sign below one hundred percent and a green check mark at one hundred; otherwise a red alarm clock for “Expired!” and a yellow one for “Expires in …”; colours 0xE6BA0B, 0x1EE60B, 0xE60B1E, bold. Own additions: the symbols come from reading the window (every five ticks) instead of from Skyblocker's slot text mechanism and are drawn after the item with the injection in `extractSlot` (75 percent of the font size); they only apply to slots named “BUY …” or “SELL …”. The fill of the “Order helper” has been even and opaque since 2.6.10 as in SkyHanni (`Slot.highlight`), before that translucent with a hard edge |
| Calendar real time (since 2.8.19) | The grey line with the date under “Starts in:” in the “Calendar and Events” window (`CalendarRealTime`, `CalendarDates`; setting `CalendarRealTimeCategory`): Skyblocker's `DateCalculatorTooltip` (section `Events`, setting “Enable Date Calculator”). The user knew it as a SkyHanni feature; SkyHanni does not have it (searched in the source code on 1 December 2026), it comes from Skyblocker. Rules: The time from “Starts in: 1d 14h 58m 9s” is added to the current time, 30 seconds are added and it is cut off at the minute (that is, rounded to the nearest minute); the line is directly under “Starts in:”, grey and italic, in the notation “Wed Dec 2 2026 07:55” in the computer's time zone. Own additions: The reference point is remembered per event (the date does not drift if the mouse stays on the event longer; if Hypixel changes the text, the new moment applies), the calculation is in `CalendarDates` without Minecraft and is tested, a “24-hour clock” switch (on by default), and the feature is off by default. **Not taken:** the second part of Skyblocker's `DateCalculatorTooltip` (the month view “Autumn, Year 498”, where the date is shown for every day) |
| Pet level number (since 2.9.0) | The small number with the level on pets that are not yet finished (`PetLevelNumbers`; setting `PetLevelCategory`): Skyblocker's `PetLevelAdder` and `ChoosePetLevelAdder` and SkyHanni's “Item Number” “Pet level” (`ItemDisplayOverlayFeatures`, `PET_LEVEL`) - both have it, the user did not know in which mod they had seen it. Rules: The level is in the pet's name (“[Lvl 87] Enderman”); at the maximum level there is no number; Skyblocker writes it in the colour CREAM (0xFFDDC1), SkyHanni calculates the level from the pet's experience and compares it with the maximum level of the species. Own additions: the number is at the bottom right of the slot as with “Book level” (in Skyblocker at the top left, in the “Choose Pet” window at the bottom right; since 2.9.3 the mod reads the level there like `ChoosePetLevelAdder` from the “Equip:” line of the description and requires no SkyBlock ID on the head); the maximum level does not come from a name rule in the code (Skyblocker: “Dragon” in the name but not “Ender Dragon”, otherwise 100 or 200 as finished) but from the same pet tables that the pet profit is also calculated from (`PetLevels`, NotEnoughUpdates directory: Golden, Jade and Rose Dragon 200); if the tables are still missing, a pet from 100 on gets no number for the time being; the calculation is in `PetLevelNumbers` without Minecraft and is tested; the feature is off by default. **Not taken:** SkyHanni's condition “more than 10 experience or in the pet menu” (here a pet with level 1 gets its “1” everywhere), the level from the experience and the number at the top left |
| Command Aliases | The second tab of the `/shoki shortcut` window (`CommandAlias`, `CommandAliasHandler`, `ShortcutScreen`; the list `aliases` of the config): Skyblocker's “Shortcuts”, group “Command Shortcuts” (`Shortcuts.modifyCommand`, `ShortcutsConfigScreen`). Rule: A short command is replaced by another one when sent (`/g` sends `/warp garden`), via `ClientSendMessageEvents.MODIFY_COMMAND`. Own additions: Whatever follows the alias is appended (in Skyblocker an entry only applies to the whole command; appending corresponds there to the group “Command Arg Shortcuts”), upper and lower case and a leading slash do not count, an alias may consist of several words (the longest wins), replacement happens only once (no chain, no loop), and the same check mark as with the keys: of two identical aliases only the one with the check mark applies (in Skyblocker a duplicate locks the “Done” button); the tab is part of the existing window instead of a list with groups. **Not taken:** Skyblocker's default list (`/s`, `/i`, `/h`, `/ga` ...: here the list starts empty), word replacement in every word of a command, the confirmation prompt when deleting and when closing with changes, and the command suggestions for the aliases (Skyblocker registers them as client commands) |
| Search overlay (since 2.11.7) | The window in place of the search sign in the Bazaar and the Auction House, with suggestions and the last searches (`SearchOverlay`, `SearchOverlayRules`, `SearchOverlayScreen`, `SearchOverlayMixin`; setting `SearchOverlayCategory`): Skyblocker's “AH/BZ Search Overlay” (`SearchOverManager`, `OverlayScreen`, `LocalPlayerMixin`, read on the clone, as of 23 November 2026; the user's wish with the picture of the setting). Rules: Hypixel's search sign carries “Enter query” in the fourth line; the first two lines take the input (up to fifteen characters each, split at the last space, never in the middle of a word); whether it is the Bazaar or the Auction House is told by the title of the window behind it (“Bazaar”, “Auction”, “Cosmetics”); the injection point is the start of `LocalPlayer.openTextEdit`; a search that begins with “null” goes in quotation marks. No code taken: own Java. **Differences:** no museum (the mod lacks the list of donations), no commands `/ahs` and `/bzs`, no button for pet level 100, no stars; the suggestions come from Hypixel's item list instead of from the NEU repo and those whose names begin with the input come first; the searches are remembered in the config. Off by default. |

### SkyOcean (SkyOcean License v1 — source code MIT, meowdding)

The hotspot circle when fishing: detection via the invisible armor stand, circle in
the colour of the bonus, warning when it disappears (`HotspotTracker`, `HotspotRenderer`).

The corpse spots in the Glacite Mineshaft: the feature idea from `CorpseWaypoint` —
reading the layout from the sidebar and showing the possible spots of this
shaft. Own implementation in Java (`MineshaftState`, `MineshaftCorpses`); from
SkyOcean comes the thought, not the code.

### SkyblockCollectionTracker (LGPL-2.1-only, ChindeaOne)

The thought of tying the shaft markers to a condition: there the routes only
appear in shafts with enough lapis corpses. What was taken is the idea, not the
code — and here the condition is not fixed, but per layout with its own number
per corpse type (`MineshaftRule`, `MineshaftRuleScreen`).

In addition, the thought of showing, besides gain and pace, the next tier of the collection
and saying from the pace when it will be reached. How the tier is found is
different here: SCT fetches the standing via its own server
(`api.skyblockcollections.com`, login via Mojang session) and stops counting
when that server cannot be reached; here the tiers are in Hypixel's own list, retrievable
without a key, which the mod already fetches for the names anyway (`CollectionData`).

### Meowdding-Repo (MIT, meowdding)

The coordinates of the corpse spots themselves: `repo/mining/mineshaft_corpses` — sixteen
layouts with one to three variants, collected by players. The file is
fetched at runtime and stored in the config folder instead of being shipped: that way
newly found spots are added by themselves.

### SkyBlock API (MIT, thatgravyboat)

Where Hypixel writes the shaft: in the bottom line of the sidebar, after
date and server, as `TUNG_1` (layout and variant). That is a fact about
Hypixel's display — what was taken is the pattern, no code.

### RiccioFishingUtils (GPL-3.0-or-later, Riccio)

The cake reminder (`CakeReminder`): read along “Yum! You gain … for 48 hours!", remember the
point in time per cake, report after 48 hours, and clear the list as soon as the
tab list shows the full number of Century Cakes again.

**Compared on 13 September 2026** against RFU's
[`CakeExpiredAlert.kt`](https://github.com/Ricciow/RiccioFishingUtils-Modern/blob/main/src/main/kotlin/cloud/glitchdev/rfu/feature/other/CakeExpiredAlert.kt),
line by line:

| | RFU | ShokiMod |
|---|---|---|
| Expiry logic | 48 h, `lastOutdated` difference, tab comparison at `current == total` | **the same** |
| Patterns (chat, tab) | two regexes | **character-identical** (only `^`/`$` added) |
| Language and structure | Kotlin, three separate tick loops (20/300/3000) | Java, one loop every 20 ticks with branching |
| Data storage | own data classes `CakesEntry`/`Cake` with `Instant` | `Map<String, Long>` in the mod setting |
| Repetition | fixed every 3000 ticks | adjustable in minutes |
| Resetting | own command `/rfuclearcakes` | button in the settings |
| Additionally | — | `[Get Cakes!]` with click command, sound, test button |

**Assessment: inspired, not taken over.** The flow is RFU's, the implementation is
own work — different language, different structure, different data storage, different
operation. Only the two patterns are literally identical, and they describe
Hypixel's chat and tab lines, not an invention of RFU.

During the comparison it turned out that the **message texts** were literally RFU's (“… of your
cakes just expired!", “You have … expired cakes!", “Expired Cakes:"). These are
Riccio's sentences, not facts about Hypixel. They have been replaced with our own — so
there is nothing written from a GPL mod in this LGPL mod, and the question
is settled instead of remaining open.

**Aura timer** (Fishing > Frozen Blaze > Aura timer, `FrozenBlaze.observe`,
`FrozenBlazeHud`) — version 2.3.13. Since 1.20.2 (“Added frozen blaze aura
timer") RFU has shown a box with the seconds for which the Frozen Blazing Aura is still active. What was
read is `FrozenBlazeAura.kt` and `FrozenBlazeDisplay.kt` (as of 1.20.3, 18 November 2026);
**what was taken is the rule**: thirty seconds, movement of the view AND the body
required, the remaining time is the shorter of the two clocks, when the set is put on
both start over, off at zero. **Own work** is everything written: Java instead of
Kotlin, one observation per tick with verifiable functions and tests, a box
of the HUD editor (position, size, opacity), own wording (“Blazing Aura", “OFF -
move!") and own description. Whether Hypixel checks the aura exactly this way has not been
looked into here; the rule applies because RFU has it that way.

**Reading a catch's party line** (Fishing > Rare catch > From your party,
`RareCatchAlert.lesen`) — version 2.14.19. RFU writes a rare catch into the
party chat (“WOAH! A Water Hydra just surfaced! Catch #261 after 1d 9h!"). What was read
is `RareScPartyMessage.kt` and `SeaCreatureConfig.kt` (as of 11 December 2026), in order to
know the template and its placeholders. **What was taken is only the recognition** of this one
line from other players, so that their catch appears as an alarm; the mod
never writes it itself (own catches still go to the party in the wording of Feesh). The pattern
looks for identifying features (name between “WOAH!" and “just surfaced!", “Catch #n after …"),
no code from RFU is included. The wording is Riccio's sentence and not a fact about
Hypixel; it appears here only as a detection pattern, not as message text.

---

### NoammAddons (CC0-1.0, Noamm9, `Noamm9/NoammAddons`)

From NoammAddons come the **Funny Map** (tab *Funny Map*), the search for the body in the **star mobs** (ikohS > Star mobs) and **Lava to Water**
(ikohS > Lava to Water). Everything is rebuilt in Java; the rules come from Noamm's source code (branch `multiversion`, folders `features/impl/dungeon/map/` and `utils/dungeons/map/`; the
star mobs from `StarMobESP` in the branch `26.1.2-legacy`):

- The grid (11 x 11, origin -185/-185, room spacing 32) and the **world scan** with the core hash of the block column (y 140 to 12; chests, pistons,
  water, lava, fire and planks count as air): `KernHash`, `WeltScanner`.
- The **room table** `rooms-modern.json` (branch `data`, unchanged as resource `dungeonkarte/rooms-modern.json`): `RaumTabelle`.
- Reading the Hypixel map (entrance row, colour numbers, states, calibration per floor): `KartenLeser`.
- **Position and size** of the map from Noamm's config (list `hud`, entry "Dungeon Map"): `NoammLage`.
- Star mobs: the body is one entity ID before the name tag (three for the Withermancer): `StarMobTarget.bodyIdOffset`. Confirmed on Schiggy's recording
  (9 November) for all 46 name tags.
- **Lava to Water** (`features/impl/visual/LavaToWater.kt`, `MixinFluidStateModelSet`, `MixinLavaFogEnvironment`, read at version 1.2.4): lava gets the
  fluid model of water (injection at the return value of `FluidStateModelSet.get`), the lava fog is removed ("Hide fog") and, if desired,
  a tint gives the model and the view inside lava its own colour ("Color tint", default 63/118/228). Rebuilt as `LavaFishing`,
  `FluidStateModelSetMixin` and `LavaFogEnvironmentMixin`. Differences: on 26.3 `getBaseColor` returns a `Vector3fc` instead of an `int`, and the fog also sets
  `skyEnd` and `cloudEnd`; the mixins are in their own, non-mandatory configuration (`shokimod-lava.mixins.json`); the model with the tint
  is cached instead of being rebuilt on every call; after a change of the setting the sections within view distance are rebuilt.

The images of the Funny Map are those of NoammAddons (CC0): the four check marks (green, white, cross, question mark) and the arrow of your own player
under `assets/shokimod/textures/gui/dungeonmap/` (from `assets/noammaddons/textures/gui/dungeonmap/`, unchanged). The scan ends, as with him, when
all chunks were loaded (`hasScanned`), and Hypixel's map is only read on a map packet (`MapUpdater`).

Our own are the presentation (areas and text in the HUD), the settings, the recognition of the dungeon (as with "Hide Players") and the
tests on real data.

**Licence:** CC0 1.0 Universal (Public Domain; file `LICENSE` in the repository). There are no conditions; the origin is stated here nevertheless.
**One peculiarity:** Noamm builds his map in two versions (`LEGIT` and `CHEAT`). Only the `CHEAT` version shows undiscovered rooms; here that is the
purpose of the feature, which is why it sits behind its own switch (off by default) with a note on the server's rules.

### Odin (BSD-3-Clause, Odtheking, `OdinFabric`)

From Odin come the features in the **Odin** tab. Each one is rebuilt in Java; the rule comes from Odin's Kotlin source code, and what
is different is stated with it. The licence text follows below, as the licence requires for the distributed mod (condition 2).

- **Hide Players** (`features/impl/render/HidePlayers.kt`, `EntityRendererMixin`) — version 1.18.2. A player is not drawn if they
  are a real player (version 4 ID; NPCs have a different one), are not yourself, and either all are hidden or they
  stand closer than the configured distance; optionally only in the dungeon. Rebuilt as `HidePlayers` and `HidePlayersMixin`. Differences: the
  dungeon is read from the line of the tab list ("Area: ..." or "Dungeon: ..." with "Catacombs") **and** from the box of the sidebar,
  cached twice per second; the injection tries both forms of `shouldRender` (with and without partial ticks) and is in
  its own, non-mandatory mixin configuration, so that a changed method does not abort the game at startup.
- **Camera** (`features/impl/render/Camera.kt`) — version 1.18.3. If at the end of a tick the camera is in third person from the front, it is reset to
  first person. Rebuilt as `FrontCamera`; the rule is the same, the setting is a switch in the "Camera" fold-out
  in the Odin tab.
- **No Cursor Reset** (`features/impl/skyblock/NoCursorReset.kt`, `MouseHandlerMixin`) — version 1.18.4. If a chest window opens less than the
  configured time (default 150 ms, 0 to 1000 in steps of ten) after the last window was closed, the mouse pointer is put at the place where
  it was when closing, instead of in the middle. Rebuilt as `NoCursorReset` and `MouseHandlerMixin`. Differences: the mixin takes the time itself when
  closing (Odin updates it every tick); the injections sit at the edges of `grabMouse` and `releaseMouse` instead of in the middle of the methods; the
  pointer is set via GLFW (`InputConstants.releaseMouse` does not exist in every version); and which window opens comes from the Fabric event
  `ScreenEvents.AFTER_INIT`, because access to the current window is named differently depending on the version.
- **Player Size** and the ping display: see further below under "Only looked up". Since 1.18.1 Player Size has been a sub-tab in the Odin tab.

The licence text of Odin (source: `LICENSE` in the Odin repository):

    BSD 3-Clause License

    Copyright (c) 2025, odtheking

    Redistribution and use in source and binary forms, with or without
    modification, are permitted provided that the following conditions are met:

    1. Redistributions of source code must retain the above copyright notice, this
       list of conditions and the following disclaimer.

    2. Redistributions in binary form must reproduce the above copyright notice,
       this list of conditions and the following disclaimer in the documentation
       and/or other materials provided with the distribution.

    3. Neither the name of the copyright holder nor the names of its
       contributors may be used to endorse or promote products derived from
       this software without specific prior written permission.

    THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
    AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
    IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
    DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
    FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
    DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
    SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
    CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
    OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
    OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.

### Feesh (Apache-2.0, MoonTheSadFisher, `Sleepy-Panda/Feesh`)

Feesh is the fishing mod from which the features under **Fishing** (Rare catch, Sea creature HP, Trash books, Mute, Out of air, Frozen Blaze) and
parts of the profit tracker come. The licence is the **Apache License 2.0**: `LICENSE` in the repository and `"license": "Apache 2.0"` in `fabric.mod.json`
say the same. The text is the same as in the IQ section further below and appears there once in full. There is no copyright notice of its own either in
Feesh's `LICENSE` (the template at the end is not filled in) or in the source files, and there is no NOTICE file; `fabric.mod.json` names
MoonTheSadFisher as the author. The features are rebuilt in Java; only data and patterns were taken over, and where that is so, it is stated with the feature
(for example the table of sea creatures under "Rare catch").

The older Feesh entries (pet levels, Rare catch, HP display, banners, books, Mute, Out of air, hotspot sharing) are further below under
"Only looked up"; the same licence applies to them in the same way.

- **Detecting Frozen Blaze** (`utils/PlayerUtils.kt`, `isInFrozenBlaze`, `FROZEN_BLAZE_ARMOR_IDS`) — version 1.18.7. The set counts as worn when all four
  armor slots carry a piece of the Frozen Blaze: recognised by the ID `FROZEN_BLAZE_HELMET`, `_CHESTPLATE`, `_LEGGINGS` or `_BOOTS`, alternatively by the name,
  and that every five ticks instead of on every query. Rebuilt as `FrozenBlaze`. Differences: the detection only runs while one of the features under
  Fishing > Frozen Blaze is on. The first own feature of this sub-tab builds on it, "Hide players": whoever wears the set sees no other
  players (at this point Feesh only hides chat lines; hiding the players is our own and uses the injection of "Hide Players" from the Odin tab).
- **Hide lootshare messages when in Frozen Blaze armor** (`features/chat/HideLootshareMessages.kt`, `settings/categories/Chat.kt`) — version 1.18.8. As long as the whole
  set is worn, the chat lines "LOOT SHARE You received ... for assisting <Player>!", which every kill by the party brings, are hidden. Feesh has a
  pattern for this (`LOOTSHARE_ASSIST_PATTERN`) and hides only these lines - the README does say "all LOOT SHARE messages", but the source code does not do that; here the
  source code applies. Rebuilt as `FrozenBlaze.hidesLootshare`. Differences: the pattern also knows the spelling Hypixel uses today (an exclamation mark after "LOOT SHARE",
  a counter in parentheses at the end), and the line is only hidden after the hunting counter and the rare loot alarm have read it - for shards it is the only
  message. The lines "from ... catching ..." remain.
- **Nearby rare** (`features/overlays/SeaCreatureHpTracker.kt`, `utils/EntityUtils.kt`: name tag "[Lv600] Name 69M/100M", mob ID = ID of the tag minus one) — version 1.18.12.
  The recognition of the creatures from the name tags is that of the HP display (see below, "the HP display of the sea creatures"), rebuilt as `SeaCreatureHp.parse`.
  What is new is what builds on it: one announcement per mob when a rare one comes into range, and a box around its hitbox (`SeaCreatureNear`,
  `SeaCreatureBoxRenderer`). Feesh has neither - its alarm only reads the chat. The table of rare creatures is the same as in "Rare catch".

### SkyHanni (LGPL-2.1, `hannibal002/SkyHanni`)

Since version 2.4.10 (26 November 2026), features of SkyHanni that the user sees there and wants to have here have been rebuilt. What was read is the
source code (as of 25 November 2026, version 7.48). **What was taken in each case is the rule** - what Hypixel writes, where something is, when something applies -; **everything
written is own work**: Java instead of Kotlin, own structure on top of the boxes, banners and settings of this mod, own wording, own
descriptions, own tests. There is nothing written from SkyHanni in this mod.

- **Fishing > Lava to Water** (`LavaFishing`, `FluidStateModelSetMixin`): SkyHanni “Lava Replacement" (`LavaReplacement`, `LavaReplacementConfig`, `MixinFluidStateModelSet`). Rule: lava, still and
  flowing, gets the model of water in the opaque layer (you cannot see through it); only in SkyBlock, everywhere or only on the chosen islands (Kuudra, Dungeons, Crimson Isle);
  the sections are rebuilt when toggling and when changing island. Own additions: the model of water is fetched on the call and remembered once (instead of when baking the models), the island
  is determined in the tick and only read by the mixins, the rebuild waits half a second for a calm state, and if both versions apply (the see-through one of NoammAddons under ikohS),
  the see-through one wins.
- **Fishing > Hook display** (`FishingHookDisplay`, `FishingHookHud`): SkyHanni “Fishing Hook Display". Rule: Hypixel's armor stand at your own hook
  carries the time; yellow and bold a number or a “!!!". Own additions: search per tick instead of name events, configurable alarm text with “&" colour codes,
  lead time, hiding the original via the existing injection into `shouldRender`.
- **Fishing > Bait display** (`FishingBaitDisplay`, `FishingBaitHud`): SkyHanni “Fishing Bait Display". Rule: the bait is in the last slot of the hotbar, its
  description says “Bait Remaining: N"; without bait “No Bait". Own additions: reading every five ticks, a box of the HUD editor.
- **Fishing > Cocoon settings** (`SeaCreatureCocoon`, `CocoonScreen`): SkyHanni “Cocoon Settings". Rule: the chat line “CAUGHT! You cocooned a X!"; per creature title
  (“X Has Been Cocooned") and party chat (“My X has been cocooned!"), without an own choice the rare ones. Own additions: titles via the banners of this mod with
  selectable design and sound, an own window for the list (`/shoki cocoons`).
- **Slayer > Cocoon** (`SlayerCocoon`): SkyHanni “Slayer Cocoon Title" and “Slayer Cocoon Notification Sound". Rule: the chat line “YOU COCOONED YOUR SLAYER BOSS"; title
  “Slayer Boss Cocooned!", ten sounds at intervals of one hundred milliseconds. Own additions: titles via the banners of this mod (design in the sandbox), selectable sound file, both switchable individually, test button.
- **Slayer > Spawn particles** (`SlayerSpawnParticles`, injection in `ParticleHider.decide`): SkyHanni “Spawn Particles" (`HideSlayerSpawnParticles`). Rule: three kinds (enchant = white,
  witch = purple, entity_effect = “Slayer specific"), only during a running slayer quest and only near a mob that died in the last three seconds (squared distance under five).
  Own additions: three positions per kind (as it is / hide / always show), where “always show" also prevails against
  Sodium Extra via the existing way of “Show always" (`ParticleForce`); the dead mobs are found by a tick every two ticks (`Mob.isDeadOrDying`) instead of a health event; the quest is recognised by the sidebar line “Slayer Quest".
- **Skill progress** (`SkillProgress`, `SkillLevels`, `SkillProgressHud`, `SkillBarHud`): SkyHanni “Skill Progress", “Progress Bar" and “Overflow" (`SkillApi`, `SkillUtil`, `SkillProgress`,
  `SkillTooltip`). Rule: the action bar writes “+3.5 Mining (12,345/40,000)" or “+1.1 Mining (48.39%)"; the level follows from the price of the next level, with the percentage form
  it is named by the widget of the tab list; for a maxed skill the target is 0 and the standing is the experience above the cap; the “Your Skills" menu supplies the standing in advance.
  The prices of the levels up to 60 (111,672,425 in total) are those of the Hypixel wiki, their sum is proven by the test; after that each level costs 7,000,000 plus a surcharge that grows by 600,000 with each level
  and doubles every tenth one (the rule of SkyHanni's `calculateSkillLevel`). Caps per skill as in SkyHanni (Foraging 57, Fishing/Alchemy/Carpentry/Hunting 50, otherwise 60).
  Own additions: two boxes of the HUD editor (line and bar) instead of a fixed position, the bar with colour, rainbow, width and height, the standings read are saved in the mod setting,
  a calculation of the percentage form that does not count twice above the cap, own message for a new level above the cap (without SkyHanni's reward lines), tooltips and stack size in the menu
  of the skills. **Not taken:** the line with all skills, the time until the next level, the desired level, the experience from gifts and the bar with textures.
- **Inventory > Auction house** (`AuctionUnderbid`): SkyHanni “Auto Copy Underbid Price" and “Copy Underbid Keybind" (`AuctionHouseCopyUnderbidPrice`). Rule: in the “Create BIN Auction" window the item is
  in slot 13; its price (lowest BIN times stack size) minus one coin goes into the clipboard, once per item; without a known price it is cleared. In “Auctions Browser", “Manage Auctions" and
  “Auctions: ..." a key copies the price of the auction under the pointer (line “Buy it now", “Starting bid" or “Top bid") minus one coin. Own additions: the prices are the lowest BINs of the
  profit tracker (`ItemValue.LOWEST_BIN`, also for pets), the key is a key of this mod (rising edge), the window copies again when reopened with the same item, own wording.
- **Inventory > Bazaar** (`BazaarHelpers`, `WindowHighlights`, `BazaarSellHud`): SkyHanni “Purchase Helper", “Order Helper", “Best Sell Method" and “Cancelled Buy Order Clipboard" (`BazaarApi`,
  `BazaarOrderApi`, `BazaarOrderHelper`, `BazaarBestSellMethod`, `BazaarCancelledBuyOrderClipboard`). Rules: the item searched for is green in the Bazaar lists (slots 9 to 44); every order in
  “Your Bazaar Orders" is named “BUY/SELL Name" and carries quantity, “Filled: x/y", “You have n items to claim!" and “Price per unit: p coins" - “100%!" is finished (green), a buy order below the best
  buy order or a sell offer above the cheapest offer is outbid (gold); in a product's window (slot 10 “Buy Instantly", slot 13 the item) the difference between instant sell
  and offer (cheapest offer minus best buy order) times the quantity in the inventory can be seen; in the “Order options" window slot 11 (“Cancel Order") names the missing items, and after
  “[Bazaar] Cancelled! Refunded N coins from cancelling Buy Order!" there is a line with a click to order again. Own additions: the highlights sit on the existing injection before the item
  (`SlotBackgroundMixin`), the prices are the Bazaar prices of the profit tracker (top of the order book), which order is meant is remembered by the pointer instead of a click event, the search
  also remembers /bz and /bazaar, the click runs via `/shoki bzreorder`, the box is a box of the HUD editor, own wording. Not taken: Hide Order Owner, Hide Trade Partners, Daily Limit
  Tracker, Price Website, Max Items With Purse and Craft Materials - they were not part of the request.
- **Misc** (`NpcDayLimit`, `NpcDayLimitHud`, `WarpCommands`, `FixDoubleClicks`, `DoppelklickMixin`): SkyHanni “NPC Daily Limit Tracker" (`NpcDayLimitTracker`), “Shorten /warp" (`ShortenWarpCommand`),
  “Replace /warp is" (`WarpIsCommand`) and “Fix item double clicks" (`FixDoubleClicks`). Rules: NPCs only buy up to 500 million coins per day (midnight GMT), counted from the chat line
  “You sold … for N Coins!", shown as 400k/500m or 400,000/500,000,000; a command consisting only of a warp name becomes “/warp Name" (except on the private island: /jerry), and
  “/warp is" becomes “/is"; on a right click on a block with one of the six blaze daggers or a fishing rod only the block packet is not sent. The list of the 96 warp names is SkyHanni's
  (facts about Hypixel's commands). Own additions: the counter is in the settings file and belongs to the player instead of the profile, it is saved at most once per minute, shortening cuts off
  instead of rounding, the command is replaced via the Fabric API (`ALLOW_COMMAND`), omitting the packet sits in a non-required injection into `Connection.sendPacket`, own wording. Not
  taken: tab completion and SkyHanni's exception for /barn in the garden.
- **Misc › Prevent early commands** (`EarlyCommands`): SkyHanni “Prevent Early Command Execution" (`PreventEarlyCommands`). Rule: in the first seconds on a server Hypixel answers
  some commands with “You may only use this command after Ns on the server!" (a fact about Hypixel's commands); the mod hides the answer and sends the last typed command again after the
  lock time. Own additions: at most two repetitions, the answer only belongs to a command of the last five seconds, a new world discards the waiting ones, several waiting ones go
  out with a gap, the Fabric events (`COMMAND`, `JOIN`, tick) instead of SkyHanni's timers, own wording.
- **Misc › Transfer cooldown** (`TransferCooldown`): SkyHanni “Transfer Cooldown" (`TransferCooldown`). Rule: in the first three seconds after a server change, `/is`, `/warp Ziel`,
  `/warpforge` and `/hub` do not go out; instead the last of them is sent after the three seconds (`/warpforge` as `/warp forge`, `/hub` as `/warp hub`; the three seconds are SkyHanni's
  value, a fact about Hypixel). Own additions: a bare `/warp` (menu) is not held back, a change of world discards the waiting one, the location “SkyBlock" is remembered across the change,
  notices already when holding back, the Fabric events (`ALLOW_COMMAND`, `JOIN`, tick) instead of SkyHanni's timers, own wording.
- **Guild / Party › Party › Kick by role** (`PartyInfoApi`, `PartyInfoBridge`): Hypixel's Mod API (`net.hypixel:mod-api`, MIT, github.com/HypixelDev/ModAPI) as an optional dependency - not built in, the
  Fabric mod “Hypixel Mod API" supplies the classes, without it everything runs as before (`suggests` in the `fabric.mod.json`). The mod asks with `ServerboundPartyInfoPacket` and reads `ClientboundPartyInfoPacket`
  (in a party yes/no, UUID and role LEADER/MOD/MEMBER per member); “Player Kick" is only in the menu for leaders and moderators. The way of using it (on the hello packet, every 30 seconds, after party messages,
  at most every 5 seconds) was read in Skysoft (`HypixelPartyApi`). Own additions: no classes of the Mod API outside the bridge (`PartyInfoBridge`), an error on registration switches the source off,
  an unknown role hides nothing, own wording.
- **Guild / Party › Party › Skip party chat without party** (`PartyChat`): the user's wish. Rule: Hypixel answers `/pc ...` without a party with “You are not in a party"; the mod then does not send its
  own messages to party chat (Rare Loot, shiny alert, mineshaft, cocoon, leap menu and others) when Hypixel's Mod API (`ClientboundPartyInfoPacket`, as with “Kick by role") says that you are
  in no party. Own work: one way for all ten places (`PartyChat#send`), without information or without the Fabric mod everything goes out as before, commands that the player types themselves remain untouched.
- **Guild / Party › Party › Party from Hypixel** (`PartyApiRoster`, `PartyNames`): Skysoft (`PartyDisplay`, `HypixelPartyApi`) reads the party from Hypixel's Mod API (UUID and role per member, see “Kick by role"); the names
  Skysoft gets from the tab list for people in the same lobby, and for all others it sends `/party list` itself. Here: names from the tab list, otherwise from the game's profile lookup (`Services#profileResolver`, on an
  own thread, at most one request per UUID and minute) - nothing goes into the chat. Own additions: the list is only taken over when all names are there, until then the chat applies and “Read party on join" asks as
  before; moderators before members, then by name; the chat lines keep the list up to date until Hypixel's next state; own wording.
- **Misc > Legion/Bobbin Overlay** (`LegionBobbin`, `LegionBobbinHud`): SkyHanni “Legion/Bobbin Overlay" (`LegionBobbinOverlay`, from the GUI area). Rules: Legion counts real players (UUID version 4) within a radius of
  30 blocks without yourself, at most 20, and gives 0.07 percent per player per level; Bobbin' Time counts fishing hooks within a radius of 30 blocks, at most 5, and gives 0.2 percent per hook per level; the levels
  (`ultimate_legion`, `ultimate_bobbin_time` in the `enchantments` of the four armor pieces) are added up, with “Hide without enchant" the line is only there with the enchantment on the armor. The numbers
  (30 / 20 / 0.07 and 30 / 5 / 0.2) are in the SkyHanni repo (`Items.json`, `distance_enchant_data`) and are facts about the game; here they are fixed in the code. Own additions: players and hooks are counted every
  five ticks, the armor is read once per second (SkyHanni: every tick), the box is a box of the HUD editor with sample values, own wording. Not taken: reloading the numbers from
  the net.
- **Inventory > Estimated Item Value** (`EstimatedItemValue`, `EivCalculator`, `EivData`, `EivLive`, `EivFormat`, `EstimatedItemValueHud`): SkyHanni “Estimated Item Value", “Estimated Item Value Tooltip" and “Estimated
  Wardrobe Price" (`EstimatedItemValue`, `EstimatedItemValueCalculator`, `EstimatedItemValueTooltip`, `EstimatedWardrobePrice`). Rules: the value is the base price plus everything applied to it in a fixed order
  (reforge stone including the cost of applying by rarity, Recombobulator, Art of War/Peace, Etherwarp, power scroll, Singularity, Jalapeno and stats book, enrichment, Divan coating, Mithril infusion,
  Free Will, Crimson prestige, stars with essence, coins and items including Kuudra tiers, master stars, Hot Potato and Fuming books, Wet Book, Farming for Dummies, Overclocker, Silex, Transmission Tuner,
  Mana Disintegrator, Polarvoid, Bookworm, Pocket Sack-in-a-Sack, Helmskin, armor colour, rune, ability scrolls, boosters, drill and fishing parts, gemstone slots and gemstones, enchantments with the
  special rules for intrinsically active ones, completion pieces, only level 1 or 5, book bundles and stacking ones); nothing is shown if only the base price remains; price sources instant buy, instant sell and NPC; the numbers
  are cut off (56.1M, 12k); in the wardrobe, under the button of a set, each of the four pieces is listed with its value and the sum. The tables (reforge stones, essence costs, gemstone slots from NEU-REPO;
  Items.json and Enchants.json from the SkyHanni repo) are facts about the game and are fetched from the net like the item names. Own additions: the calculator runs against an interface and is tested without
  the game, the item under the mouse is read in the tick and recalculated every three seconds, the box is a box of the HUD editor, own wording. Not taken: the crafting price as a fallback
  (the base price of an item without a Bazaar, auction and NPC price remains zero) and SkyHanni's error reports.
- **Chat (part 1)** (`ChatFilters`, `ChatFilterEngine`, `ChatRule`, `ChatPlace`, `GeneralChatRules`, `DungeonChatRules`, `PowderMiningFilter`, `CrystalNucleusFilter`,
  `StashFilter`, `WatchdogFilter`, `FarDeathMessages`, `WrapperBlocks`): SkyHanni “Chat” and “Chat Filter Types” (`ChatFilter`, `PowderMiningChatFilter`, `CrystalNucleusChatFilter`,
  `StashCompact`, `WatchdogHider`, `ArachneChatMessageHider`, `PlayerDeathMessages`, `PlayerDeathManager`, `DungeonChatFilter`, `DungeonBossMessages`, `GiftProfitTracker`, `SackApi`).
  Rules: which lines Hypixel writes and which switch hits them - Lobby, Empty, Warping, Welcome, Guild/Event EXP, Winter Gifts, Kill Combo, Profile Join, Fire Sale, Reward
  Bundles, Event Level Up, Factory Upgrade, Hoppity, Sacrifice, Garden Pest, Legacy Items, Parkour, Teleport Pads, Feast Chef Ted, Others; the eleven kinds of the Dungeon Filters and the speeches
  of the dungeon bosses; Arachne Hider, Anita's Accessories, Sky Mall, Lottery; Hide Far Deaths (the line “☠ Name …”, whoever was not within a radius of 25 blocks in the last 30 seconds);
  Sack Change Hider; Powder Mining (the lines before the chest, in the block only the rewards above the threshold, the list of the unimportant ones, goblin eggs by colour, gemstones by quality, the
  rest as “+ 537 Gemstone Powder”); Crystal Nucleus (a found crystal as a line with “(n/5)”, a run as “Crystal Nucleus Run complete!”, the speeches of the keepers, of Professor
  Robot, King Yolkar and the goblin guard); Stash (four lines into one with a click, the same state only once per world, threshold, “Hide Added”, /viewstash); Watchdog. The example lines
  of the tests are SkyHanni's “REGEX-TEST” lines without colour codes. Own additions: all patterns new for the plain text of the line with a pre-filter, the decision as a pure value
  (`ChatVerdict`) with an exchangeable location (`ChatPlace`), a shared state for the blocks between two long lines (`WrapperBlocks`), in which the first line determines the kind (the
  colour of the line is missing in plain text), an emergency brake for blocks without an end, the colour of the short powder lines from the name of the reward, Friend Join/Left and Diana from Hypixel's
  messages (SkyHanni only has the switch for these, no rule), the list of parts for Professor Robot (in SkyHanni it is never reached), “Show all” for the gemstones also shows
  the rough ones (SkyHanni hides them nevertheless), own wording. **Not taken:** the subsequent deletion of lines already shown (the empty lines around Stash and Watchdog
  remain, there is “Empty” for that), the warning “Disable Empty Warnings”, tab completion, the dungeon switches Rare Drops, Solo Class, Solo Stats and Fairy (in SkyHanni under
  Dungeon) and everything from Chat that does not hide anything (Peek Chat, Player Messages, Sound Responses, Rare Drop Messages, Copy Chat, Current Chat Display, Compact Potion/Bestiary/Enchanting/
  Jacob, Translator, SkyBlock XP in Chat, Show Actual Powder Gained, Shorten Coin Amounts, Hide Clickable Hints, Dark Auction Item Display).
- **Chat (part 2)** (`ChatRewrites`, `StyledText`, `Incoming`, `CompactPotionMessages`, `CompactBestiary`, `CompactExperimentRewards`, `CompactJacobClaim`, `ShortenCoins`, `ActualPowder`,
  `DarkAuctionItems`, `RareDropMessages`, `SkyblockXpInChat`, `ClickableHints`; the settings `ChatTabCategory`, `RareDropMessagesCategory`, `CompactPotionCategory`): the features of
  SkyHanni “Chat” that rewrite a line instead of hiding it (`CompactSplashPotionMessage`, `CompactBestiaryChatMessage`, `CompactExperimentRewards`, `CompactJacobClaim`,
  `ShortenCoins`, `DarkAuctionItemDisplay`, `RareDropMessages`, `SkyblockXPInChat`, `ActualGemstonePowderDisplay`, `ActionBarStatsData`, `ChatConfig.hideClickableHint`).
  Rules: the six potion messages and their short line “Potion Effect! … by …” with a click on /effects; the bestiary block (line “BESTIARY”, level, description on hover, milestone
  as its own line, at most 15 lines); the rewards of the Experimentation Table (only in the three seconds after closing, 100 milliseconds after the last reward);
  the Jacob block (tickets, books, medals, bits, overclockers; the bits are the last line, otherwise a 300 millisecond pause); numbers at the start of a golden part as “5.1M”; the
  calculation of the actual powder (bonuses within a group added, groups multiplied; drills, Sky Mall 15%, Scatha 0.2% per level); the item of the Dark Auction behind
  the line with the highest bid; the rarity of the pet before the name (five messages, “a” becomes “an”), the name of the book in “RARE DROP! Enchanted Book”, the message for
  a slayer book without a line and the list of slayer books; SkyBlock XP from the action bar into the chat; the hint “Click to …” is removed, click and hover remain. The example lines
  of the tests are SkyHanni's “REGEX-TEST” lines without colour codes (with the colours of the parts where the rule needs them). Own additions: the line as a sequence of pieces with style (`StyledText`:
  replace, insert, append, with colour, click and hover being kept per piece), the text with colour codes for exactly the section that a pattern has hit, instead of patterns with codes, the
  chat's clock (`poll`) instead of delayed tasks, two stages as with SkyHanni's “Allow” and “Modify” before and after the hide switches, the bestiary line between two long lines
  (the opening one stays, the closing one is written once more), the line “RARE DROP! Enchanted Book” is held back for up to 1.5 seconds until the book is in the inventory,
  instead of being changed afterwards, a claim of the Experimentation Table without a reward and a block without an end are not lost, “Hide Clickable Hints” applies to the four
  lines of the mod with an appended button, own wording. **Not taken:** the subsequent deletion and changing of lines already shown, the HOTM bonus “Powder Buff”, the
  attributes (Atomized Crystals and its echoes) and the event “2x Powder” in “Show Actual Powder Gained” (ShokiMod does not read them; the hover text says so), the “User Luck” on
  the message for a missing book, and of SkyHanni's hints the line “[CLICK to … or disable this feature]” under its own messages (in ShokiMod there are only buttons at
  the end of a line).
- **Chat (part 3)** (`ChatPeek`, `CopyChat`, `CurrentChatDisplay`, `ChatChannelTracker`, `ChatChannel`, `SoundResponseType`, `ChatSoundResponse`, `TabCompleteRules`,
  `CommandSuggestionTree`, `TabCompleteCommands`, `TabCompleteRosters`, `PartyRoster`, `GuildRoster`, `FriendRoster`, `AbiphoneContacts`, `PlayerNames`, `ChatLineReaders`,
  `CurrentChatHud`, two mixins in `paket/mixin`; the settings `ChatSoundResponseCategory` and `TabCompleteCategory`): the features of SkyHanni “Chat” that
  neither hide nor rewrite the chat (`ChatPeek`, `CopyChat`, `CurrentChatDisplay`, `ChatSoundResponse`, `SoundResponseTypes`), and the tab completion of commands from
  SkyHanni's “Commands” (`TabComplete`, `PlayerTabComplete`, `WarpTabComplete`, `GetFromSacksTabComplete`, `ShowItemTabComplete`, `ViewRecipeCommand`, `AbiphoneFeatures`,
  `StashCompact`, `SuggestionProvider`, `PartyApi`, `GuildApi`, `FriendApi`). Rules: Peek Chat draws the chat in foreground mode and with the height of the open chat,
  as long as the key is held; Copy Chat copies the message with a right click, with Ctrl only the line under the pointer; Current Chat Display reads “You are now in the X
  channel”, the return to ALL and the private conversation (five minutes, renewed with every message) and shows “Chat: Party (3 members)”; the fifteen animal sounds with their
  words (as a pattern, whole words, upper and lower case irrelevant); the commands and subcommands of /p, /f, /g, /msg, /visit, /invite, /ah, /pv, /trade, the sources of the names (island,
  friends, best friends, party, guild), /warp, /call, /gfs (contains instead of begins with), /show (the slots), /viewrecipe (only with a recipe) and /viewstash (item, material); party,
  guild and friends from Hypixel's messages (join, leave, transfer, /party list, /guild list, /friend list). The example lines of the tests are SkyHanni's
  “REGEX-TEST” lines without colour codes. Since 2.6.6 the way into the game has been SkyHanni's (`MixinCommandDispatcher`): a mixin into Brigadier's
  `getCompletionSuggestions` (`CommandDispatcherMixin`), which replaces the server's list with the mod's when the latter has something. Up to 2.6.5 these were client commands of Fabric;
  they lost against commands the server already knows and therefore hardly ever delivered anything. Own additions: the mixin needs no MixinExtras and no variables from the
  inside of the method (only the two parameters) and is in its own, non-mandatory configuration, the tree of subcommands is permeable for groups with a condition (in SkyHanni
  “/p kick Na” therefore never finds the members), the line under the pointer in Copy Chat is calculated back via the chat's matrix, the members of the friends list are
  read only from a page of “/friend list” (not from every line that says “Friends”), own wording. **Not taken:** “Carry Customers” (needs SkyHanni's Carry Tracker),
  SkyHanni's word replacements (“Shwords”) with Shift in Copy Chat, the menu key in Copy Chat, reloading the Abiphone contacts from the net (SkyHanni loads them; here
  there is a fixed list, see below), the suggestions for the quantity after /gfs, and remembering the chat in the player's file.
  **/gfs since 2.6.7 as in SkyHanni** (`SackItems`, `GfsUnderscores`): suggestions only from the items that fit into a sack (display names in capital letters with
  underscores), at every word position, and when sending, underscores in known sack names become spaces. The list of sack items (681 in 34 sacks, as of 28 November 2026,
  `assets/shokimod/sack-items.txt`) comes from `constants/sacks.json` of the NotEnoughUpdates REPO (facts from the game, no texts) and is refreshed from the net once a day.
  Own addition: commands that the mod sends itself (`/gfs OIL_BARREL 5`, `/gfs UMBER_KEY 2`) are never rewritten (in SkyHanni `senderIsSkyhanni`).
  **VIP Visits since 2.6.8** (`VipVisits`): after `/visit` the six names from `constants/VipVisits.json` of the SkyHanni REPO (as of 28 November 2026), refreshed from the net once
  a day, behind the “VIP Visits” switch (off). **The list of /call names** (`AbiphoneContacts`, 154 names since 2.6.8) comes from the contact table of the
  community wiki hypixelskyblock.minecraft.wiki (page “Abiphones”, as of 27 November 2026; the official Hypixel wiki has been closed since July 2026: all 85 contacts with all
  call names, including those with spaces) and from `constants/abiphone.json` of the NotEnoughUpdates REPO (`alixer`, `bingo`, `thaumaturgist`, `clerk seraphine`,
  `mad redstone engineer`, `spider tamer`, `wool weaver`; with that it contains everything SkyHanni suggests). Only the call names were taken (facts, no wiki text);
  new contacts of the game are only in it after a change to the list. Own addition: for `/call` the whole text after the command counts, not only the last word,
  so that “/call clerk s” finds “clerk seraphine”.
- **Chat (part 4)** (`PlayerChatParser`, `PlayerChatFormatter`, `PlayerChatBlacklist`, `TabPlayers`, `TranslatableLanguage`, `GoogleTranslate`, `Translator`,
  `TranslateOnClick`, `TranslateLines`; the settings `PlayerMessagesCategory` and `TranslatorCategory`): “Player Messages” and “Translator” from SkyHanni's “Chat”
  (`PlayerMessagesConfig`, `PlayerChatManager`, `PlayerNameFormatter`, `PlayerChatModifier`, `PlayerChatFilter`, `MultiFilter`, `TranslatorConfig`, `TranslatorCommand`,
  `GoogleTranslator`, `TranslatableLanguage`, `AdvancedPlayerList`). Rules: the six kinds of player lines (chat to all, co-op, party, guild, private message, “/show”)
  with their patterns and their “REGEX-TEST” examples (the tests read them without colour codes and with colour codes), the parts of the name (level, emblem, name including rank,
  guild rank, rank and guest notice of the private island, ironman and faction from the tab list) in the order of the setting, the level with grey brackets, the name
  in the colour of the level or without rank (ADMIN stays, YOUTUBE if desired), the private message without rank, the rank hider also for lines that are not player chat,
  the matching of the block list (equals, begins, ends, contains, contains as a word), the list of languages with their codes and the spelling in the selection, the
  address of Google's translator and the form of its answer. Own additions: the line is rebuilt piece by piece (click and hover text of the message remain),
  the colour codes of SkyHanni's patterns are read as the colour of the character (regardless of whether Hypixel writes it as a code or as a style), the click names a number instead of the
  text (the mod remembers the last hundred), the text field “Language Code” is empty by default and wins when it is filled (so field and selection need no
  synchronisation), a message from the block list stays grey even with “Same Chat Color”, own wording. **Network request:** On a click on
  a player line (switch “Translate On Click”, off by default) or on `/shoki translate <Sprachcode> <Text>` the translator sends exactly ONE request (HTTPS, GET) to
  `translate.googleapis.com`, without a key, in its own thread with a time limit of ten seconds. What goes out is the text of the one clicked line (only the message,
  without the name before it) or the text of the command, the two language codes (source “auto”, target) and what every request on the net reveals (the computer's address, the header
  `User-Agent: ShokiMod`). Without a click or command nothing goes out, and the tests make no network access. **Not taken:** the “Bingo Level” part of the order
  (SkyHanni reads the symbols and ranks from a file of its repo that is not in the source code), SkyHanni's list of blocked words (it is also in its repo;
  the mod has a small one of its own), the three patterns of the rank hider for names without a rank in lines that are not player chat, the synchronisation of the language selection with the
  text field through callbacks.
- **Fishing lines, auction house highlights and action bar** (`SeaCreatureLines`, `AuctionHighlights`, the free colours in `WindowHighlights`,
  `SkillProgress.stripSkillGain`; the settings in `FishingCategory`, `AuctionHouseHelpersCategory` and `SkillProgressCategory`): three small features from SkyHanni
  (`SeaCreatureManager`, `AuctionsHighlighter`, `SkillProgress`, `SkillApi`). Rules: “Compact Double Hook” hides the line “It's a Double Hook! (Woot woot!)” and
  remembers the point in time; the next catch line of a sea creature within 100 milliseconds gets “DOUBLE HOOK! ” in bold yellow before it (Left) or after it
  (Right), the point in time is forgotten after a catch line, not on another line; “Shorten Fishing Message” turns it into “You caught a/an <Name>!” in blue
  with the name in the colour of the sea creature; “Highlight Auctions” colours in “Manage Auctions” the entries with “Status: Sold!” and “Status: Expired!”, “Highlight
  Underbid Auctions” those with “Buy it now: N coins” if N is greater than the estimated value of the item (sum of Estimated Item Value; not at an equal value or without
  a value); “Hide in action bar” cuts the gain “+881.8 Fishing (99.61%)” together with the spaces before it out of the action bar and trims the rest. Own
  additions: the catch lines are already in the table from Feesh (`SeaCreatures`), the colour of the name is their rarity colour, the action bar is read and changed from
  `MODIFY_GAME` (ALLOW_GAME only lets it through), so that every reader sees the original exactly once, the gain is recognised in plain text and removed together with its
  colour codes, the highlights in the auction house carry free colours from the colour picker, own wording. **Differences:** “Highlight Underbid Auctions” applies
  even without “Highlight Auctions” (in SkyHanni it is inside it), the estimated value is multiplied by the stack size, a name with “The” before it gets no
  article, “Hide in action bar” only takes effect if the gain also ended up in the box, and all switches except “Hide in action bar” are off by default (SkyHanni:
  Highlight Auctions and Compact Double Hook on, Hide In Action Bar off).
- **Garden > Visitor Shopping List and Visitor Reward Warning** (`VisitorWindow`, `VisitorBook`, `VisitorOffer`, `VisitorDecision`, `VisitorReward`, `VisitorTab`,
  `ShoppingListText`, `VisitorPrices`, `VisitorShoppingHud`, `VisitorRewardNames`; the settings in `GardenShoppingListCategory` and `GardenRewardWarningCategory`): two
  features from SkyHanni (`GardenVisitorShoppingList`, `VisitorRewardWarning`, `VisitorApi`, `GardenVisitorTooltip`, `VisitorPriceCalculator`, `VisitorReward`). Rules: the
  names of the visitors are in the “Visitors: (n)” widget of the tab list; a visitor's window is recognised by the sign in slot 13 (four lines, the last one “Offers Accepted: N”)
  and by the “Accept Offer” button in slot 29, “Refuse Offer” is in slot 33; the description names the requested items under “Items Required:” (“Enchanted Carrot x3”, also
  “8x Name”), after an empty line under “Rewards:” “+20 Copper”, “+15 Garden Experience” and items, and “Click to give!” as soon as everything is there. The list sums the
  requested items of all visitors that have neither been accepted nor refused, with quantity and price; visitors whose window has not been open yet are listed as “New Visitors”
  with their names below, a click on a name takes it (struck through) out of the sum; it is shown in the Garden (with “Only when Close” only on the barn's plot), in the Bazaar
  Alley and - with “Farming Areas” - on the Farming Islands and on the farm in the Hub. One copper is worth as much as Green Thumb I divided by 1500, the price of an offer is that of the
  requested items minus the rewards (never below zero). The lock knows six reasons in a fixed order (selected reward, visitor never served, cheap
  copper, expensive copper, small loss, high loss), locks refusing or accepting and does not apply while the bypass key (left Ctrl) is held; the
  numbers (6,000 coins per copper, 150,000 coins loss, transparency 180), the list of the 32 rewards including the preselection of ten, and the chat line “Found Visitor Reward X!”
  on first opening. Own additions: Java instead of Kotlin; the list is a box of the HUD editor (a click on an item searches for it in the Bazaar); every reward has
  its own switch in an accordion instead of a draggable list; the clicks in the window come from `ScreenMouseEvents.allowMouseClick` and the keys (hotbar, drop, swap,
  which would be a click on the slot) from `ScreenKeyboardEvents.allowKeyPress`, drawing happens after the window (`ScreenEvents.afterExtract`, with two accessors for position and
  slot under the pointer); the window is read every five ticks; a visitor is tracked by their name, not by the clicked entity; the price rules only apply
  if all requested items and Green Thumb I have a price; the locked button names the reason and the bypass key in its description; “Show over Name” is a
  text on the screen above the visitor's armor stand. **Differences:** all switches except the sub-options are off by default (SkyHanni: Enable, Notify in Chat,
  Show over Name, Block Refusing Reward and Block Refusing New Visitors on); the mod does not detect a bingo profile, “Block Refusing New Visitors” applies there too; what was taken out of the sum
  only applies until the restart. **Not taken:** Show Sack Count, Show Super Craft and Item Preview (the mod knows neither the quantities in the sack nor recipes nor
  the directory of visitors with their wishes), inserting the quantity into a sign, the lines in the tooltip (“Visitor Inventory”), Accept Hotkey, colouring the visitors.
- **Inventory > NPC Shop Values** (`ShopValue`, `ShopPrices`, `ShopValues`, `ShopValueHud`; the settings in `ShopValueCategory`; since 2.6.11): **own feature, not part of the
  26.3 changeover** (is not in `Update263Scope`, is never paused by the 26.3 switch). The idea of showing in a merchant window what a copper or a pest is worth in coins
  is known from SkyHanni (`SkyMartCopperPrice`, `PesthunterProfit`, LGPL-2.1); the calculation also comes from there: value of the item minus the other costs, divided by the
  amount of the currency. The implementation is own work: pure Java without game classes (`ShopValue`), the costs are in the item's description (line “Cost” and below,
  one per line, “250 Copper”, “10x Green Candy”, “Enchanted Fig Log x24”), the prices are the mod's (Bazaar with a choice of instant sell or sell order, otherwise lowest BIN, never
  the NPC price); an item without a price, with a raw material without a price or with a second currency is not in the list. Five merchants: SkyMart (copper), Pesthunter's Wares
  (pests), Fear Mongerer (Green Candy and Purple Candy, two lists), Agatha's Shop (Agatha's Coupon), Miria's Shop (Miria's Coupon) and - since 2.6.13 - the Bits Shop of
  Elizabeth (bits; the first page is called “Community Shop”, every subpage “Bits Shop - Sacks”, “Bits Shop - Stacking Enchants” and so on gets its own list); the
  page number in the title (“(1/2) …”) does not count. Since 2.10.18 also **Junker Joel** (Rusty Coin, Busted Belt Buckle and Old Leather Boot, one list each, plus a fourth “Junk (combined)”
  for items that cost several kinds together): an own extension, SkyHanni and Skyblocker do not have this merchant.
  **Differences:** one list per currency with the best ten (adjustable, 3 to 20) instead of a table with all items, the box is close to the left of the window
  (setting “Position”, otherwise the place from `/shoki hud`), off by default. Since 2.6.12 every line shows the whole value of the item and in parentheses the value per unit
  of the currency (sorting is by the second), and the item whose line the pointer is on lights up in the window (an evenly filled field behind the item, as with the
  Order helper; SkyHanni knows this as “highlightsOnHoverSlots”). The pointer is read in the box in every frame (`NearbyOverlay`), drawing happens in `extractSlot`
  (`SlotBackgroundMixin`).

- **Chest value (since 2.9.6)**, `features/inventory/ChestValue.kt` with `ChestValueConfig` (read on the clone, as of 3 December 2026): the idea of showing next to a container the items with their
  estimated value and the sum; the pages of the Ender Chest (title “Ender Chest (3/9)”) and of the backpacks (title with “Backpack” and “Slot #”) count as there. No code
  taken: `ChestValue` and `ChestValueHud` are own Java, the calculation uses the mod's Estimated Item Value calculator (`EivCalculator`). **Differences:** identical
  items with the same value in several slots are one line (SkyHanni groups them by ID and value), there is no button for sorting, format or presentation
  (the list is descending by value, the box short), no highlighting when pointing at a line, and the page is only read every ten ticks per window; the number of lines
  (0 to 20, at 0 only the sum) and the position (to the left of the window or in the HUD editor) are adjustable, off by default.
  Since 2.9.10 the mod also recognises titles with a symbol before the parenthesis (“Ender Chest ✦ (3/9)”, “… Backpack ✦ (Slot #3)”): the title patterns are taken from Skysoft's storage overview
  (`enderChestTitlePattern`, `backpackTitlePattern`) and Skyblocker's `BackpackPreview` (both read on the clone, as of 3 December 2026), no code.

- **Sack overview (since 2.9.15)**, `data/skyblock/SkyBlockSackContents.kt` and `SkyBlockSackChanges.kt` of Skysoft (read on the clone, as of 4 December 2026; Skysoft is licensed under LGPL-3.0): the idea
  of not asking Hypixel for the contents of the sacks but reading them from the windows of the sacks you have opened (title ends in “Sack”, except “Sack of Sacks”; per item
  the line “Stored: N”), and remembering them per profile. No code taken: `SackOverview` is own Java; reading uses the reader of Sack value (`SackValue`), saving is per sack
  and page in `config/shokimod/sack-cache.json`. Skysoft's “Used Software” lists nothing for this (only data repositories and libraries: SkyBlock API Repo, NEU-Repo, Wiki, MoulConfig,
  Fabric, Hypixel Mod API). **Own concern** (the user's wish, 4 December): in the tooltip of “Sell Sacks Now” show the items behind Hypixel's ten best (“N x Other items”) individually,
  ten per page, scroll with the arrow keys and switch between Insta Sell and Sell Order - neither Skysoft nor SkyHanni has this. **Differences:** the list is as complete
  as the sacks opened; the ranking is the mod's (prices as with Sack value, gemstones from the Fine price) and can differ from Hypixel's by one place. Off by default.
  Since 2.9.17 the mod reads the buttons in the “Sack of Sacks” menu (name ends in “ Sack”) in order to know which sacks there are (SkyHanni `ItemUtils.isSack` and `hideSackOfSacks`, Skysoft
  `SACK_OF_SACKS_MENU`, read on the clone, as of 4 December 2026; no code taken), and highlights the never opened ones in red; the tooltip names them.
  Since 2.9.20, at the user's wish, the mod also reads the “Sacks” window of the mod SkyBlockPv (`me.owdding.skyblockpv`, `SacksScreen.getRawInventory`, read on the 1.8.9 jar with javap; reflection without
  a reference to the mod, no code taken) as a full scan, and Hypixel's own ten items in the tooltip belong to the list. **Own concern**, neither in Skysoft nor in SkyHanni.

- **Auction duration (since 2.9.18)**, the user's wish (4 December 2026): in the “Auction Duration” window a button for the longest time (14 days), so that one does not have to go via “Custom Duration” and
  type the time on the sign. The idea of pre-filling a sign with a button (`messages[0] = value`) is known from Skyblocker's `BazaarQuickQuantities` (read on the clone, as of
  4 December 2026); there the buttons are in the sign itself. No code taken: `AuctionDuration` is own Java; the click is passed on, as with the Leap Menu, as a click on a slot in the
  server window. **Differences:** the button is on an empty slot next to “Custom Duration” (a window element of the mod, not an item of the server), the sign is only
  filled and not confirmed (one click, one action on the server); the days are adjustable (3 to 14). Off by default.

- **Heart perks (since 2.10.1)**, SkyHanni `features/mining/HotxFeatures.kt` with `data/hotx/HotxHandler.kt`, `HotmData.kt`, `HotfData.kt` and the settings `highlightEnabledPerks` and
  `levelStackSize` (read on the clone, as of 4 December 2026; LGPL-2.1) as well as Skyblocker's `item/slottext/adders/HeartOfTheXAdder.java` with `HotmPerkLevelAdder` and `HotfPerkLevelAdder` (LGPL-3.0): the
  idea of giving the perks in the Heart of the Mountain and Heart of the Forest windows a coloured background (locked dark grey, active green, off red) and writing their level into the slot, plus the
  patterns of the description (“Level N/M”, “ENABLED” or “SELECTED”, “Requires …”, “Click to unlock!”; at the maximum level “/M” is missing). No code taken: `HeartPerks` is own Java.
  **Differences:** SkyHanni recognises the perks by a list of names, here the form of the description applies (the names of the cores excepted); SkyHanni shows the level only for an active
  perk below the maximum level, Skyblocker always and in gold at the maximum level - here SkyHanni's rule is the default and Skyblocker's way is the setting “Show max level”; tokens on the heart
  and the display of the changing perks are missing. Off by default.

- **Stats tuning (since 2.10.16)**, SkyHanni `features/inventory/StatsTuning.kt` with the setting `points` (“Tuning Points”) in `config/features/inventory/StatsTuningConfig.kt` (read on the clone,
  5 December 2026; LGPL-2.1) as well as Skyblocker's `item/slottext/adders/StatsTuningAdder.java` (LGPL-3.0): the idea of writing, in the “Stats Tuning” window, the points per stat as a small number into the slot
  (from the line “Stat has: N points” of the description), plus, in Skyblocker, the free points (line “Unassigned Points: N!!!”; the setting there is called “Displays your assigned and unassigned
  tuning points”). No code taken: `StatsTuning` is own Java. **Differences:** the free points are on the slot whose description carries the line (in Skyblocker only on the
  “Stats Tuning” item); the points in the stat are white, the free ones gold; a zero stays empty (Skyblocker), SkyHanni shows it - here the setting “Show zero”; SkyHanni's further
  settings (values in the Thaumaturgy window, highlighting the selected template, values of the templates) are missing. Off by default.

- **Chocolate Factory stats (since 2.10.17)**, SkyHanni `features/inventory/chocolatefactory/CFStats.kt` with `data/CFDataLoader.kt`, `CFTimeTowerManager.kt`, `CFApi.kt` (`timeUntilNeed`) and
  `hitman/HitmanApi.kt` (read on the clone, 5 December 2026; LGPL-2.1): the idea of showing in the `/cf` window a box with the chocolate, the production, the multiplier, the barn, the charges of the Time
  Tower, the leaderboard and the Rabbit Hitman, plus the patterns of the lines (e.g. “Your Barn: 16/450 Rabbits”, “Charges: 2/3”, “Next Charge: 7h59m58s”, “Available eggs: 3”) and the
  calculation of the time until prestige. No code taken: `ChocolateFactoryStats` and `ChocolateFactory` are own Java. **Differences:** every slot that a pattern hits is read,
  not fixed slot numbers; the state is not saved, the box is only shown in the window (and in “Hoppity” and the Milestones with the last state); while the Time Tower is running the number of
  charges is shown as well (SkyHanni then only shows “Active”); the Hitman's slots are never counted below zero. **Missing:** the time until the best upgrade, “Full Hitman Slots” and “Hitman Claims”
  (need the tables from SkyHanni's repo), the rabbit Mu in the Time Tower (+0.7) and Einstein (7 instead of 8 hours per charge); SkyHanni's other features of the factory (highlighting the
  upgrades, warnings, tooltips, keyboard shortcuts). Off by default. **Since 2.11.0 also** the numbers on the icons, SkyHanni's “Show Stack Sizes” (`CFInventory.onRenderItemTip`, `CFUpgrade.stackTip`:
  level of the employees in the colour of their rank, level of the upgrades, green check mark at the highest level, also without code): recognised by the names of the slots (“Rabbit Bro - [14] Employee”,
  “Time Tower III”) instead of by the slot numbers from the repo; the box is not in the HUD editor but always at its standard position. Since 2.11.1 the Time Tower shows the charges on its icon (green while it is running, otherwise red) and the Hitman the eggs to collect: SkyHanni
  does not have this, it is a wish.

- **Visitor chat (since 2.10.2)**, SkyHanni `features/garden/visitor/GardenVisitorChat.kt` (`hideChat`), `GardenVisitorCompactChat.kt` (`compactRewardChat`) and `VisitorPriceCalculator.kt`
  (`calculatePricePerCopper`) (read on the clone, as of 4 December 2026; LGPL-2.1): the idea of hiding the visitors' spoken lines, blocking the block after “OFFER ACCEPTED” (“REWARDS” and the reward lines
  indented by four characters) and sending it as one line with the original lines as hover text (for copper, Farming XP, Garden Experience and bits only the number), plus the
  calculation price of the requested items divided by copper. No code taken: `VisitorChat` is own Java. **The user's own concern** (4 December): the coins per copper are shown after the copper in
  the short line, adjustable to the price of an NPC (default) or Insta Buy; the requested items come from the tooltip of “Accept Offer” (not from the visitor book).
  **Differences:** SkyHanni exempts visitors with long conversations from hiding (list in the repo), here there is no such exception; SkyHanni also recognises visitors by their figure in the barn, here only
  by the open window and by the tab list. Off by default.

- **Pet exp tooltip (since 2.9.7)**, `features/pets/PetExpTooltip.kt` (read on the clone, as of 3 December 2026): the idea of inserting two lines into a pet's description while Shift is held (or always) -
  “Progress to Level 100: 48.7 %” and a bar with experience/target -, after the line “MAX LEVEL” (two lines after it) or “Progress to Level” (three
  after it); the experience is in the pet item's own data (`petInfo`). No code taken: `PetExpTooltip` is own Java. **Differences:** SkyHanni calculates with fixed
  numbers (25,353,230 up to level 100 for every rarity except Bingo, 210,255,385 up to level 200); here the target comes from the mod's pet tables (`PetLevels`, NotEnoughUpdates
  directory), that is, exact per species and rarity. For pets that go up to 200, the 100 applies first, then the 200 (SkyHanni has the setting “Show Dragon Egg” for this). The target is shown
  with all digits (SkyHanni shortens it). Settings: “Enabled” and “Show always”, both off by default.

- **Pest timer (since 2.9.8)**, `features/garden/pests/PestSpawnTimer.kt`, `PestSpawn.kt` and `PestTimerConfig.kt` (read on the clone, as of 3 December 2026): the idea and the behaviour - a box with
  “Last pest spawned: 8s ago” and “Pest Cooldown: 1m 8s”, a warning an adjustable time before the end of the cooldown (“Warn Before Cooldown End”, 5 s), and “Custom Pest Cooldown”
  (the cooldown counts from the spawn instead of from the tab list, with Finnegan's perk “Pest Eradicator” a shorter time). What was taken are the patterns of the lines: the chat lines
  “GROSS! A Pest has appeared in Plot - 4!” and “YUCK! 4 Pest have spawned in …!” (the line “While you were offline” does not count), the “Pests” widget of the tab list with the lines
  “Cooldown: 1m 58s” / “READY” / “MAX PESTS” and “Alive: 8” (eight living pests are called “MAX PESTS”) and the order according to which the own cooldown replaces the widget's time.
  No code taken: `PestTimer`, `PestCooldownTab` and `PestTimerHud` are own Java. **Differences:** the warning is a chat line with a sound (like the reminder of full
  pest traps) instead of a title on the screen, there is no repetition of the warning and no line with the average time, the box has no setting “only with
  a tool in hand”, the default times are 130 and 70 seconds (SkyHanni 135 and 75), and the perk comes from the mod's election data (`SkyBlockYear`: perk of the mayor or
  of the minister). Off by default.
- **Alerts > Reminder > Ubik's Cube** (`UbikReminder`): SkyHanni “Ubik's Cube Reminder" (`UbikReminder`, `MountaintopConfig`, read on 9 December 2026). What was taken is the rule: the cube in the Rift has
  a waiting time of two hours; it begins when the “Split or Steal” window opens; the chat line “SPLIT! You need to wait 1h 23m before you can play again.” names the exact remaining time and sets it anew;
  when the time is up, the message “Ubik's Cube is ready in the Rift!” comes once in SkyBlock, after that it stays quiet. No code taken: `UbikReminder` is own Java. **Differences:** the time
  is remembered as a timestamp in the mod setting and applies to all profiles (the mod does not know the profile; the line with the remaining time corrects the state again), plus a sound at the
  alarm volume, a test button and a button to forget. Not taken: the display with the cube symbol (“Ubik's Cube GUI”, “Only Show When Ready”) and “Ubik's Cube Quick Close”. Off by default.
- **Misc > Hotbar cooldowns** (`HotbarCooldown`, `HotbarCooldownHud`): SkyHanni “Item Ability Cooldown" (`ItemAbilityCooldown`, `ItemAbility`, read on 10 December 2026). What was taken is the idea: on the slot of the
  hotbar it is shown how long the item's ability is not yet available again; below about two seconds with one digit after the point; the number turns red shortly before the end; who
  uses the ability is recognised by the action bar “-24 Mana (Name)". No code taken: `HotbarCooldown` is own Java. **Differences:** no table with sounds and fixed times per item; the time is in
  the item's description (“Cooldown: 10s", per ability), the name of the ability in the action bar - this applies to every item with mana costs, including new ones, and to two abilities of one item.
  In return: no ability without mana costs, no reduction by the Mage class in the dungeon. Not taken: the colouring of the slot, the “R" for ready, the special cases (Ragnarock, Wither scrolls).
  Off by default.

---

### IQ (Apache-2.0, PeHenrii and DarkJota, `iqaddons/IQ`)

From IQ, a Kuudra mod for Hypixel SkyBlock, come the features in the **IQ** tab. They are rebuilt in Java; the rules, numbers and the
wording come from IQ's source code (branch `ver/26.1.x`), and what is different is stated with it. The developers are PeHenrii (lead) and DarkJota.

**On the licence:** IQ is not unambiguously labelled. The file `LICENSE` in the repository and the `LICENSE_IQ` shipped in IQ's jar are the
text of the **Apache License 2.0**, and GitHub recognises them as such; `fabric.mod.json` and the README, however, say "MIT". The stricter one is followed, the Apache
License 2.0 - what it requires also satisfies the MIT condition. It requires (section 4): to pass on the licence text (below, and this file is in the
jar), to mark modified files as modified (all files below are newly written and carry the reference to IQ in their header), to retain the notices
of the original (the source files carry no copyright notice; the developers are stated here and in the header of each file) and to take over a
NOTICE file, if there is one (there is none in the IQ repository). The names "IQ", PeHenrii and DarkJota are there only as
a statement of origin (section 6).

- **Fire Veil Overlay** (`FireVeilOverlayFeature`, `FireVeilOverlayManager`, `FireVeilOverlayWidget`, `PhaseTwoConfig.FireVeilOverlayConfig`,
  `WorldRenderUtils.drawThickCircleOutline` and `drawCircleWireframeWall`) — version 1.18.5. After a right click with the Fire Veil Wand (item
  `FIRE_VEIL_WAND`, fallback: the name contains "fire veil") the mod draws the area of effect around the player figure for five seconds: a thick
  ring (radius 3.5 blocks, thickness 0.08, 60 segments) or a wall (three rings on the ground, at half and full height of one block, plus vertical
  strokes), for nine seconds the game's flames are hidden, a box counts down the time ("Fire Veil: 4.83s", colour steps
  green, yellow, orange, red; afterwards "READY" for two seconds), and on casting again there is a sound (note block pling, volume 2, pitch 1.6).
  Settings as in IQ: Render (Default / Wall / Circle, default Circle), colour (default orange, 255/170/0), opacity (IQ: 200 of 255), through
  walls, countdown, sound. Rebuilt as `FireVeil`, `FireVeilRenderer`, `FireVeilHud` and the fold-out "Fire Veil Overlay" in the IQ tab.
  Differences: the main switch is **off** by default (on in IQ); the opacity is its own slider in percent (default 78), because the
  colour picker here knows no opacity; drawing is done with Minecraft's gizmos instead of with IQ's own render layers; the cast comes from the
  right-click event of Fabric; what is hidden are the flames that the server sends (the particle packet), not every flame in the game - torches and
  fire in the world remain; the box is a box of the HUD editor (`/shoki hud`) with position, size and opacity.

The licence text of IQ (source: `LICENSE` in the IQ repository, identical to `LICENSE_IQ` in IQ's jar; the template at the end is from the licence itself
and not filled in, there is no copyright notice of its own there):

    Apache License
                               Version 2.0, January 2004
                            http://www.apache.org/licenses/

       TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION

       1. Definitions.

          "License" shall mean the terms and conditions for use, reproduction,
          and distribution as defined by Sections 1 through 9 of this document.

          "Licensor" shall mean the copyright owner or entity authorized by
          the copyright owner that is granting the License.

          "Legal Entity" shall mean the union of the acting entity and all
          other entities that control, are controlled by, or are under common
          control with that entity. For the purposes of this definition,
          "control" means (i) the power, direct or indirect, to cause the
          direction or management of such entity, whether by contract or
          otherwise, or (ii) ownership of fifty percent (50%) or more of the
          outstanding shares, or (iii) beneficial ownership of such entity.

          "You" (or "Your") shall mean an individual or Legal Entity
          exercising permissions granted by this License.

          "Source" form shall mean the preferred form for making modifications,
          including but not limited to software source code, documentation
          source, and configuration files.

          "Object" form shall mean any form resulting from mechanical
          transformation or translation of a Source form, including but
          not limited to compiled object code, generated documentation,
          and conversions to other media types.

          "Work" shall mean the work of authorship, whether in Source or
          Object form, made available under the License, as indicated by a
          copyright notice that is included in or attached to the work
          (an example is provided in the Appendix below).

          "Derivative Works" shall mean any work, whether in Source or Object
          form, that is based on (or derived from) the Work and for which the
          editorial revisions, annotations, elaborations, or other modifications
          represent, as a whole, an original work of authorship. For the purposes
          of this License, Derivative Works shall not include works that remain
          separable from, or merely link (or bind by name) to the interfaces of,
          the Work and Derivative Works thereof.

          "Contribution" shall mean any work of authorship, including
          the original version of the Work and any modifications or additions
          to that Work or Derivative Works thereof, that is intentionally
          submitted to Licensor for inclusion in the Work by the copyright owner
          or by an individual or Legal Entity authorized to submit on behalf of
          the copyright owner. For the purposes of this definition, "submitted"
          means any form of electronic, verbal, or written communication sent
          to the Licensor or its representatives, including but not limited to
          communication on electronic mailing lists, source code control systems,
          and issue tracking systems that are managed by, or on behalf of, the
          Licensor for the purpose of discussing and improving the Work, but
          excluding communication that is conspicuously marked or otherwise
          designated in writing by the copyright owner as "Not a Contribution."

          "Contributor" shall mean Licensor and any individual or Legal Entity
          on behalf of whom a Contribution has been received by Licensor and
          subsequently incorporated within the Work.

       2. Grant of Copyright License. Subject to the terms and conditions of
          this License, each Contributor hereby grants to You a perpetual,
          worldwide, non-exclusive, no-charge, royalty-free, irrevocable
          copyright license to reproduce, prepare Derivative Works of,
          publicly display, publicly perform, sublicense, and distribute the
          Work and such Derivative Works in Source or Object form.

       3. Grant of Patent License. Subject to the terms and conditions of
          this License, each Contributor hereby grants to You a perpetual,
          worldwide, non-exclusive, no-charge, royalty-free, irrevocable
          (except as stated in this section) patent license to make, have made,
          use, offer to sell, sell, import, and otherwise transfer the Work,
          where such license applies only to those patent claims licensable
          by such Contributor that are necessarily infringed by their
          Contribution(s) alone or by combination of their Contribution(s)
          with the Work to which such Contribution(s) was submitted. If You
          institute patent litigation against any entity (including a
          cross-claim or counterclaim in a lawsuit) alleging that the Work
          or a Contribution incorporated within the Work constitutes direct
          or contributory patent infringement, then any patent licenses
          granted to You under this License for that Work shall terminate
          as of the date such litigation is filed.

       4. Redistribution. You may reproduce and distribute copies of the
          Work or Derivative Works thereof in any medium, with or without
          modifications, and in Source or Object form, provided that You
          meet the following conditions:

          (a) You must give any other recipients of the Work or
              Derivative Works a copy of this License; and

          (b) You must cause any modified files to carry prominent notices
              stating that You changed the files; and

          (c) You must retain, in the Source form of any Derivative Works
              that You distribute, all copyright, patent, trademark, and
              attribution notices from the Source form of the Work,
              excluding those notices that do not pertain to any part of
              the Derivative Works; and

          (d) If the Work includes a "NOTICE" text file as part of its
              distribution, then any Derivative Works that You distribute must
              include a readable copy of the attribution notices contained
              within such NOTICE file, excluding those notices that do not
              pertain to any part of the Derivative Works, in at least one
              of the following places: within a NOTICE text file distributed
              as part of the Derivative Works; within the Source form or
              documentation, if provided along with the Derivative Works; or,
              within a display generated by the Derivative Works, if and
              wherever such third-party notices normally appear. The contents
              of the NOTICE file are for informational purposes only and
              do not modify the License. You may add Your own attribution
              notices within Derivative Works that You distribute, alongside
              or as an addendum to the NOTICE text from the Work, provided
              that such additional attribution notices cannot be construed
              as modifying the License.

          You may add Your own copyright statement to Your modifications and
          may provide additional or different license terms and conditions
          for use, reproduction, or distribution of Your modifications, or
          for any such Derivative Works as a whole, provided Your use,
          reproduction, and distribution of the Work otherwise complies with
          the conditions stated in this License.

       5. Submission of Contributions. Unless You explicitly state otherwise,
          any Contribution intentionally submitted for inclusion in the Work
          by You to the Licensor shall be under the terms and conditions of
          this License, without any additional terms or conditions.
          Notwithstanding the above, nothing herein shall supersede or modify
          the terms of any separate license agreement you may have executed
          with Licensor regarding such Contributions.

       6. Trademarks. This License does not grant permission to use the trade
          names, trademarks, service marks, or product names of the Licensor,
          except as required for reasonable and customary use in describing the
          origin of the Work and reproducing the content of the NOTICE file.

       7. Disclaimer of Warranty. Unless required by applicable law or
          agreed to in writing, Licensor provides the Work (and each
          Contributor provides its Contributions) on an "AS IS" BASIS,
          WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or
          implied, including, without limitation, any warranties or conditions
          of TITLE, NON-INFRINGEMENT, MERCHANTABILITY, or FITNESS FOR A
          PARTICULAR PURPOSE. You are solely responsible for determining the
          appropriateness of using or redistributing the Work and assume any
          risks associated with Your exercise of permissions under this License.

       8. Limitation of Liability. In no event and under no legal theory,
          whether in tort (including negligence), contract, or otherwise,
          unless required by applicable law (such as deliberate and grossly
          negligent acts) or agreed to in writing, shall any Contributor be
          liable to You for damages, including any direct, indirect, special,
          incidental, or consequential damages of any character arising as a
          result of this License or out of the use or inability to use the
          Work (including but not limited to damages for loss of goodwill,
          work stoppage, computer failure or malfunction, or any and all
          other commercial damages or losses), even if such Contributor
          has been advised of the possibility of such damages.

       9. Accepting Warranty or Additional Liability. While redistributing
          the Work or Derivative Works thereof, You may choose to offer,
          and charge a fee for, acceptance of support, warranty, indemnity,
          or other liability obligations and/or rights consistent with this
          License. However, in accepting such obligations, You may act only
          on Your own behalf and on Your sole responsibility, not on behalf
          of any other Contributor, and only if You agree to indemnify,
          defend, and hold each Contributor harmless for any liability
          incurred by, or claims asserted against, such Contributor by reason
          of your accepting any such warranty or additional liability.

       END OF TERMS AND CONDITIONS

       APPENDIX: How to apply the Apache License to your work.

          To apply the Apache License to your work, attach the following
          boilerplate notice, with the fields enclosed by brackets "[]"
          replaced with your own identifying information. (Don't include
          the brackets!)  The text should be enclosed in the appropriate
          comment syntax for the file format. We also recommend that a
          file or class name and description of purpose be included on the
          same "printed page" as the copyright notice for easier
          identification within third-party archives.

       Copyright [yyyy] [name of copyright owner]

       Licensed under the Apache License, Version 2.0 (the "License");
       you may not use this file except in compliance with the License.
       You may obtain a copy of the License at

           http://www.apache.org/licenses/LICENSE-2.0

       Unless required by applicable law or agreed to in writing, software
       distributed under the License is distributed on an "AS IS" BASIS,
       WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
       See the License for the specific language governing permissions and
       limitations under the License.

## Only looked up — no code

These mods are listed here because things were checked against them, not because anything of theirs
is in here.

- **SkyHanni** (LGPL-2.1, `SkyHanniStudios/SkyHanni`) — the damage number above a hit mob (`HideDamageSplash`,
  `DamageIndicatorManager.isDamageSplash`, `damagePattern`), version 1.18.9: an armor stand with a name, at most 300 ticks old, whose name without
  commas consists only of a number with a few characters before and after it (✧ ✯ ⚔ + ❤ ♞ ☄ ✷ ﬗ). This is an observation about how Hypixel sends
  these names, and not code: the pattern is written out here by ourselves (`FrozenBlaze.hidesDamage`), only the characters are the same. Differences: SkyHanni always hides
  the numbers when you switch it on; here only while you wear the whole Frozen Blaze set (Fishing > Frozen Blaze > Hide damage numbers).
  *Correction:* This place previously said "AGPL-3.0". The `LICENSE` in the repository is the GNU Lesser General Public License v2.1 (read on 24 October 2026).
- **SkyHanni** (LGPL-2.1) — the approach for recognising a pet (version 1.19.5, `PetStorageApi`, `CurrentPetApi`): the
  pet item in the menu carries `petInfo` with ID, experience, item and skin; the Autopet line names the item in the
  hover text ("Held Item: ..."); right after a switch the tab list counts for five seconds less than chat and menu,
  because it lags behind; an assignment only counts if exactly one remembered pet fits (name, rarity, skin, item).
  Here it is own code (`PetIdentity`, `PetState`): the key consists of name, skin character and item, because tab list,
  chat line and menu all name these three, but only the menu names the ID. The ID is only written into the log for now (`shokimod-pet.log`).
- **SkyHanni** (LGPL-2.1) — the following were cross-checked against it: the Sky Mall placement, the
  quantities in the Hunting Box, the Whale Bait recipe and the four helmets by which a
  frozen corpse can be recognised (`LAPIS_ARMOR_HELMET`, `ARMOR_OF_YOG_HELMET`,
  `MINERAL_HELMET`, `VANGUARD_HELMET` — Lapis, Umber, Tungsten, Vanguard) as well as the
  colours by which a gemstone vein can be recognised (stained glass or glass pane:
  red = Ruby, purple = Amethyst, light blue = Sapphire, blue = Aquamarine, brown = Citrine,
  green = Peridot, lime = Jade, magenta = Jasper, white = Opal, black = Onyx, yellow =
  Topaz, orange = Amber — looked up in `OreBlock`). From `CorpseType` additionally comes
  which key belongs to which corpse: Tungsten and Umber their own, Vanguard the
  `SKELETON_KEY`, Lapis none — and the colour per type (Lapis blue, Tungsten grey, Umber
  gold, Vanguard white). These are facts about Hypixel; scanner and markers here are
  own code. In addition, the **appearance** of its waypoints was compared: the
  guide line begins two blocks in front of the camera — at the crosshair, not at the feet —
  and the target is filled instead of only outlined, with an opacity that grows with the
  distance (`WorldRenderUtils.drawLineToCrosshair`, `drawWaypointFilled`).
  Read off, not taken: the implementation here uses the gizmos of the game version,
  and the slope of the opacity is flatter, because a vein fills more than one block.
  The AGPL would **not** be compatible with the LGPL, which is why deliberately no code has ever
  been taken here, only facts read off. The own slayer boss also came about this way:
  from `Mob`, `MobFilter` and `MobUtils` comes the fact that Hypixel creates the mob and its name tags
  one after another and that the owner is in the line “Spawned by: <Name>”, two IDs
  behind the first name tag. Here the search goes back up to six IDs, because it has not been checked
  whether it is always exactly two, and also in the vicinity; the choice is made by kind, ID, visibility
  and proximity. No code taken. In addition, from
  `SlayerApi` comes the line “Slay the boss!” in the sidebar as the sign that your own boss is
  there; here it also decides who a boss belongs to that carries no “Spawned by” line (seen this way on
  pictures from Hypixel). The fact that mobs built from NPC players (no version 4 ID)
  count comes from `MobFilter.isSkyBlockMob`. SkyHanni does not use particles for this, only to hide the spawn effects
  (`HideSlayerSpawnParticles`); here only the sidebar applies. The names of the slayer minibosses
  (`SlayerMiniBossType`) also come from there and match those in Skyblocker's
  `SlayerType`; recognition and outline are own code. SkyHanni also draws a line
  to the miniboss (`SlayerMiniBossFeatures`); the idea is the same, the implementation (only the nearest line
  per kind, via the lines of the mob marking) is our own. That a mob marked as invisible
  can nevertheless be the boss comes from `Mob.isInvisible` (zombies always count as visible there,
  and the mob is created without this check anyway); Skyblocker (`BossFight`) searches for the boss by
  kind (zombie, spider, wolf, enderman, blaze) and without a visibility check. Both only read off;
  the assignment of the name tags to a kind (`SlayerMobKind`) and the scoring are own code.
- **Feesh** (Apache-2.0, `Sleepy-Panda/Feesh`) — there a pet that reaches the maximum level
  is put into the tracker: the line "Your … leveled up to level 100!" is
  read, and only 100 and 200 count. The notation of the ID is also taken
  from there (`FLYING_FISH;4+100`) — two mods that name the same goods the same
  spare the next reader a translation. The price here comes from our own
  auction evaluation, not from someone else's interface.
- **Feesh** (Apache-2.0, `Sleepy-Panda/Feesh`) — the overlay when a pet reaches its
  maximum level (`features/alerts/PetLevelUpAlert.kt`): a title “X is maxed"
  with the level below it, a sound, and optionally a line about what levelling it up
  was worth. Rebuilt, not taken over — and with one difference: Feesh reports at
  level 100 and 200 alike, here the maximum level of the respective pet counts. A
  Golden Dragon at 100 is not finished but half finished, and “is maxed" would be
  wrong there. The two prices come from our own auction evaluation instead of from two
  individual queries.
- **Feesh** (Apache-2.0, `Sleepy-Panda/Feesh`) — the form of the pet loot line
  (`events/publishers/RareDropsPublisher.kt`): "PET DROP!", optionally preceded by the rarity as a
  word. Read off as a line format, the implementation (ID `NAME;Stufe`, rescue from the chat)
  is our own.
- **Feesh** (Apache-2.0, `Sleepy-Panda/Feesh`) — the alarm for rare sea creatures
  (`features/alerts/RareCatchAlert.kt` and `constants/SeaCreatures.kt`). Here, for the
  first time, not only the idea was taken but **data**: the table of the ninety
  sea creatures with the sentence with which Hypixel reports each catch, plus rarity and
  the information which ones count as rare (26 of 90). This collection *is* the work —
  without it a mod recognises nothing at all, and copying it anew line by line
  would benefit nobody. Also taken are the patterns with which Feesh and
  SkyHanni write their finds into party chat, so that the alarm also works
  when the others in the party use a different mod. The overlay itself is
  that of this mod: the same banner, the same sound and the same volume rule as for
  a rare find.
- **Feesh** (Apache-2.0, `Sleepy-Panda/Feesh`) — it also says there that George pays a million for a
  Baby Yeti (`npcPrice = 1_000_000.0`). This is rebuilt differently:
  Feesh enters the number per find by hand and only uses it when Bazaar and Auction House
  yield nothing; here the whole list comes from the NEU repo and applies as a lower limit,
  not as a fallback — if the Auction House has less, George still counts.
- **Feesh** (Apache-2.0, `Sleepy-Panda/Feesh`) — it was looked up there where one can learn of
  an essence gain at all. Feesh reads it for Ice Essence from the
  action bar (`+100 Ice Essence`) and, against the segment that stays for several
  seconds, makes do with the last number seen. That Hypixel announces the gain
  there is a fact about Hypixel; the handling of the persistent segment is
  the same thought, here per type instead of for one. The standing from the essence widget of the
  tab list takes precedence here, because it can lose nothing — Feesh does not read it.
- **Feesh** (Apache-2.0, `Sleepy-Panda/Feesh`) — the lines about deployables
  (`features/overlays/DeployablesTimer.kt`): “Your flare disappeared because you were too far
  away!" and “Your previous … was removed!". These are texts by Hypixel, not code. The message
  when a deployable expires (`DeployableReminder`) additionally reads “Your … despawned." The
  warning before it (`DeployableCountdown`, since 1.15.19) goes the way that SkyHanni (`Deployable.kt`),
  Riccio's Fishing Utils and SkyCubed go: the remaining time from the name of the armor stand above
  the deployable, “Umberella 298s". It therefore applies to every deployable in range, including someone
  else's — the stand does not say who it belongs to.
- **Feesh** (Apache-2.0, `Sleepy-Panda/Feesh`) — the HP display of the sea creatures
  (`features/overlays/SeaCreatureHpTracker.kt`, version 1.13.0, and the reading of the name tags in
  `utils/EntityUtils.kt`): the name tags of the armor stands within a radius of 30 blocks, the
  Reindrake even further away, the lines by lowest health, the list of creatures with
  the default setting (twenty-eight), the immune display for the first five seconds and Nessie's
  escape, the sound on a new arrival (not when the Reindrake returns). Rebuilt, not
  taken over — and with four differences: the symbols to the left of the name and the heart on the right are missing,
  the order can also be chosen by rarity, the names are in the colour of their
  rarity (can be switched off; the colours of the health remain those of the name tag), and the selection
  of creatures is in the same window as that of the alarm (`/shoki seacreatures`, HP column) instead of in
  a list of its own.
- **Feesh** (Apache-2.0, `Sleepy-Panda/Feesh`) — the banner for rare catches
  (`utils/CommonUtils.kt` `showTitle`, `constants/SeaCreatures.kt` `getTitle`): Feesh shows the catch as
  a title of the game — the name bold in the colour of the rarity, on a double hook a red “X2",
  on a Mythic a flickering golden “x" before and after it, below it the name of the catcher; staying two
  seconds, fading out half a second. The default setting “Feesh" (background “Like the game's
  title") draws it with the same call as the game itself and matches its
  title pixel for pixel. What was taken is the appearance and the structure of the lines, no code.
- **Feesh** (Apache-2.0, `Sleepy-Panda/Feesh`) — the highlighting of the books one wants to get rid of
  (`features/items/background/TrashBooksHighlighter.kt`, `BackgroundHighlighterManager.kt`,
  `ItemUtils.getEnchantedBookName`): a slot with an “Enchanted Book" gets a red background
  (`0x90FF0000`), Feesh reads the name of the book from the first description line without “Combinable in
  Anvil", drawing happens in `extractSlot` before the call that draws the item (`SlotBackgroundMixin`).
  Rebuilt — with four differences: the books are in a window (those seen in the inventory so far
  and a field for a new name) instead of in a text field with commas, and each has three states —
  neutral, red, green —, where a newly found one always starts neutral (Feesh only has red and “Corruption I"
  by default); only what is in your own inventory is remembered, and colouring happens only there, not in every
  window.
- **Feesh** (Apache-2.0, `Sleepy-Panda/Feesh`) — the two mutes
  (`features/sounds/MuteJadeDragonSound.kt`, `MuteReindrakeGifts.kt`, `mixin/SoundEngineMixin.java`):
  the mixin in `SoundEngine.play` swallows all sounds `entity.ender_dragon.*` in the Moonglade Marsh in the
  zones “Dragon's Lair" and “Murkwater Depths" and the sound `item.totem.use` with volume 0.5 in Jerry's
  Workshop. Rebuilt — with three differences: the mixin reports “not started" instead of returning
  nothing, the zone is read from the sidebar once a second instead of on every sound, and
  both switches are under Fishing > Mute.
- **Feesh** (Apache-2.0, `Sleepy-Panda/Feesh`) — the drowning warning
  (`features/alerts/OutOfAirAlert.kt`): once a second the player's air in relation to the full
  supply, at 15 percent or less a message — title “Out of air soon!", chat line “You are almost out of
  air!" and the drowning sound —, only in the Moonglade Marsh and in Torrhus Canyon, once, until the air has been above
  the threshold again. Rebuilt — with one difference: banner, chat line and sound can be switched off
  individually, the sound can be replaced by an own file, and the banner takes a design (default
  “Feesh", which traces the game's title).
- **Feesh** (Apache-2.0, `Sleepy-Panda/Feesh`) — the suggestion to share a found hotspot
  (`features/chat/HotspotFoundMessage.kt`, `utils/HotspotUtils.kt`): every ten ticks the nearest armor stand
  named “HOTSPOT" within ten blocks (with a fishing rod in the hotbar, in one of the eight worlds with hotspots), the
  bonus from the stand just below it (same X and Z, up to one block lower, same pitch angle); each
  hotspot once, the last two are remembered. In chat “You found <Bonus> Hotspot." and below it
  “[Share to PARTY chat] or [Share to ALL chat]"; a click sends “x: …, y: …, z: … | <Bonus> Hotspot at <Zone>"
  to `/pchat`, to `/achat` with a random ID after it. Rebuilt — with three differences: the
  sound can be switched off individually, the settings have a test button whose line is not clickable,
  and Feesh's forgetting of a hotspot when its stand disappears nearby is omitted (a new
  hotspot is a new stand with a new ID, and only the last two are remembered anyway). In addition Feesh's
  “Share hotspot" key, which sends the nearest hotspot within ten blocks to the party without chat (`sendMessageWithNearestHotspot`):
  taken only for the party, without requiring a fishing rod, with a notice line when none is in range. Not
  taken: Feesh's key for everyone and the automatic sharing.
- **Odin** — the ping display was compared against its one in order to find our own measurement
  error.
- **Odin** (BSD-3-Clause, Odtheking, `OdinFabric`) — your own figure in a different size
  (`features/impl/render/PlayerSize.kt`, `AvatarRendererMixin`): scaling the
  matrix stack just before the body, at a negative height shifting it up by twice the height so that
  the flipped figure stays on the ground, and the value range from −1 to 3. That is
  the technique, and it is rebuilt here (`PlayerSize`, `PlayerSizeMixin`). **Not**
  taken is what Odin also fetches from the developer server (fixed sizes and names for
  individual players). The recognition of your own figure is also different: Odin remembers the
  player profile in the render state via a Fabric key, here the
  entity number is enough. The mixin targets `AvatarRenderer.scale(AvatarRenderState, PoseStack)`,
  which has the same signature in 26.1, 26.2 and 26.3.

- **Skyblocker** (LGPL-3.0-or-later, `SkyblockerMod/Skyblocker`) — the lines of the Forge widget in the tab list
  (`skyblock/tabhud/widget/ForgeWidget.java`, read on 6 November 2026): "Forges:" as a heading, below it per slot
  `<Nr>) LOCKED`, `<Nr>) EMPTY` or `<Nr>) <Gegenstand>: <Zeit>`, with "Ready!" instead of the time; seven slots, slots 3 to 7
  locked until Heart of the Mountain 3 to 7. That is an observation about how Hypixel sends the lines, and not
  code: the reading (`ForgeTab`), the remembering of the end (`ForgeTracker`) and the box (`ForgeHud`) are our own. Unlike
  Skyblocker's widget, which only shows what is currently in the list, the mod remembers the end and shows it on every map.
  On Hypixel itself the format has not yet been seen here (`ForgeTracker` writes lines it does not understand into the log).

- **Skyblocker** (LGPL-3.0-or-later, `SkyblockerMod/Skyblocker`) — the corpse profit tracker (Mining > Corpse tracker, since 2.7.4, read on
  28 November 2026: `skyblock/dwarven/profittrackers/corpse/CorpseProfitTracker.java`, `CorpseLoot.java`, `CorpseList.java`,
  `RewardList.java`, `skyblock/dwarven/CorpseType.java`; the command `/skyblocker rewardTrackers corpse list`). From there come the
  idea and the calculation: a corpse is its loot from the chat block "UMBER CORPSE LOOT!" ... dash line, minus the
  key of its type (Lapis none, Umber the Umber Key, Tungsten the Tungsten Key, Vanguard the Skeleton Key); afterwards a
  chat line with the profit (green or red, with hover text and a click for the list); a list with all goods and quantities, the number
  of corpses per type, the keys used and the total profit. Goods without a price (Glacite Powder, crystals) count there
  as zero, as here. The implementation is own work (`CorpseReader`, `CorpseLedger`, `CorpseTracker`): no code taken. Unlike
  there, the state is in the settings file as numbers (per type, per item, the last ten corpses) instead of every corpse individually
  with a date, the prices apply at the time of the find, the list is in a window with four tabs (All, Vanguard, Lapis, Tungsten / Umber; `/shoki corpsetracker`, `CorpseTrackerScreen`, `CorpseView`) and in chat
  (`/shoki corpsetracker list`), the saving of the
  key by the Resourceful perk is taken into account (the chat line waits 1.5 s for it), and reading uses the same rules
  as the Profit Tracker (`RareLootParser`).

- **Skyblocker** (LGPL-3.0-or-later, `SkyblockerMod/Skyblocker`) — the Crystal Hollows map (Mining > Map, since 2.8.11, read on the clone on 30 November 2026, as of 23 November:
  `skyblock/dwarven/CrystalsLocationsManager.java`, `CrystalsHudWidget.java`, `MiningLocationLabel.java` with `CrystalHollowsLocationsCategory`). From there come the idea, the
  13 location types with their names and colours (Jungle Temple, Mines of Divan, Goblin Queen's Den, Lost Precursor City, Khazad-dûm, Fairy Grotto, Dragon's Lair, Corleone, King Yolkar,
  Odawa, Key Guardian, Xalx, Unknown; Purple and Orange from `DyeColor#getTextColor`), the lines that evidence a location (the line of an NPC or the crystal message), the rules
  (the zone in the sidebar is a find and a chat line sets it to your own position; a remembered location is not moved; an "Unknown" close to a named location
  is dropped; the world ranges from 202 to 823 in X and Z and from 31 to 188 in Y), the map with dots per location (small locations half as big) and the player's arrow, the names with
  the distance in the world and the line "Mark (x y z) as: [Location] ..." with one button per location for coordinates from the chat. The implementation is own Java (`CrystalPlaces`,
  `CrystalMap`, `CrystalMapPanel`): no code taken. Unlike there, nothing goes to a server - Skyblocker synchronises the locations of a lobby with other users via a WebSocket,
  which can only be reached with its login and is not used here; the locations come from your own finds, from the chat and from what you enter yourself. There is no picture
  of the world under the map: the five areas (Jungle, Mithril Deposits, Goblin Holdout, Precursor Remnants, Nucleus; since 2.9.5, `CrystalAreas`) are self-drawn areas and
  a circle. From Skyblocker's map image (`crystals_map.png`) only measured values are taken - the colours of the five areas, the centre of the division (512) and the radius
  of the circle (58.5 blocks) -, not the image itself; the names are written small in the quarters, light or dark depending on the background. The locations are set with commands (`/shoki chwaypoint`) instead of `/skyblocker crystalWaypoints`, names in chat are recognised as whole
  words (Skyblocker takes every word of a name, including "of"), and the coordinates are also read in the form "x: 500, y: 70, z: 400". With `/shoki sharechwaypoints`
  the remembered locations go into party chat as short lines ("Jungle Temple: 500, 70, 400"), in a form that Skyblocker reads.

- **SkyOcean** (source code `.java`/`.kt` under MIT, "SkyOcean License v1", `meowdding/SkyOcean`) and the library
  **SkyblockAPI** (MIT, `SkyblockAPI/SkyblockAPI`) — the Forge window as the source of the time (since 2.7.3, read on 28 November 2026:
  SkyOcean's `features/mining/ForgeReminder.kt` and `CooldownHelper.kt`, SkyblockAPI's
  `api/profile/items/forge/ForgeAPI.kt`, `ForgeSlot.kt`, `api/data/stored/ForgeStorage.kt`). From there come the rules: the
  window is called "The Forge"; the seven slots are in slots 10 to 16 of the window; an occupied slot carries the
  forged item (with a SkyBlock ID), and its description contains the line `Time Remaining: <Dauer>`; the end
  is saved as "now + remaining time" and compared in real time; a slot without an item in the window counts as collected.
  The implementation is own work (Java, `ForgeWindowParser`, `ForgeWindow`, `ForgeTracker.processWindow`): no code
  taken. Unlike there, the end that the window has fixed to the second remains untouched by the tab list
  (which rounds up and jumps while farming), Ghost kills are not counted, and the tab only fills in what the window does not
  say. The duration "Time Remaining: 2h 20m 24s" is also in our own recording of 9 November 2026.

## Data from outside

- **Spawn round in the Glacite Tunnels** — the 25 points in
  `assets/shokimod/routes/glacite-spawn.json` do not come from this mod: they were walked and written down
  in the game and contributed for ShokiMod. You put your own rounds
  as `.json` into `config/shokimod/routes`; the mod takes the one you are standing near.


Not mod features, but numbers that the mod fetches:

- **[NotEnoughUpdates-REPO](https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO)**
  (MIT) — pet levels, item names and images, crafting and forge recipes. In addition
  `constants/george.json` — what George pays for a pet, per pet and rarity. According to its own header this
  file comes from the [Hypixel-SkyBlock-Wiki](https://hypixelskyblock.minecraft.wiki/w/George/Prices)
  and is licensed under CC BY-NC-SA 3.0; it is fetched at runtime and stored in the
  config folder instead of being shipped.
- **[SkyShards](https://github.com/Campionnn/SkyShards)** (MIT, Campionnn) — the
  fusion data for `/shoki shardprofit`.
- **Hypixel API** — Bazaar, auctions, item list.
- **hysky.de** — lowest auction prices.

---

## Without a model in another mod

What follows has no origin in another mod — idea, structure and implementation came about
in this project.

**Market data and profit**
- Fusion profit (`/shoki shardprofit`) including the stock from the opened Hunting Box
- Crafting and forge profit (`/shoki craftprofit`) with forge time and coins/h
- Pet profit (`/shoki petprofit`)
- The live Bazaar with gzip and a 15-second cycle
- The GitHub Action that precalculates the lists every ten minutes

**Banners**
- The whole banner model: one design instead of twenty fixed styles
- The sandbox with four tab cards, six outlines and the four font styles
- The chest animation
- Sharing and reading in banners as code via the clipboard

**Displays**
- Mining HUD: commissions, pickaxe ability with cooldown, Sky Mall buff
- Performance HUD with self-measured ping via an own ping packet
- Pet HUD with overflow levels and the chat message on level-up
- Collection tracker
- Contest HUD with its own clock
- Nearby overview of the mobs in the vicinity

**Guild**
- The guild events in the game and the ShokiTeufelBot behind them — a project of its own

**Other**
- Own audio files for every alarm (`CustomSoundPlayer`)
- HUD editor and the MoulConfig interface
- Shiny alarm with party call
- Hideyho finder

### Own extensions to adopted features

The core came from somewhere else, this did not:

- **Rare Loot:** four tiers instead of Skysoft's one, each with its own reaction and
  its own banner; the loot bundles from the Crystal Nucleus and from the corpses of the
  glacier mineshafts; the own dye alarm.
- **Chat rules:** own audio files, which Skyblocker cannot play; implemented
  with vanilla APIs instead of Skyblocker's internals.
- **Hunting tracker:** the stock from the Hunting Box and the link to the
  fusion profit.
