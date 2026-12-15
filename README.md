# ShokiMod

Fabric mod for **Hypixel Skyblock** on **Minecraft 26.2**, maintained by
[shokiteufel](https://github.com/shokiteufel).

ShokiMod is a compilation: features that exist separately in other mods, brought together in
one mod — plus a larger part of its own, mainly around market prices, profit and
the on-screen alerts for rare finds. It started as a fork of
[GanKura](https://github.com/GanKuraDee/GanKura); only around five
percent of that code is left today.

**Where each feature comes from is documented in full in [CREDITS.md](CREDITS.md)** — along with
the license and exactly what was taken over.

## Download

The finished `.jar` is in the **[Releases](https://github.com/shokiteufel/ShokiMod/releases)** —
always take the topmost version, download `shokimod-<version>+26.2.jar` and put it in your
`mods/` folder. The `-sources.jar` is **not** needed, it is only the source code.

Requirements: Minecraft 26.2, Fabric Loader 0.19.3+, Fabric API.

If you still play on **26.1.2**, take a file with `+26.1.x` in its name; that version is
maintained in the [`26.1.x`](https://github.com/shokiteufel/ShokiMod/tree/26.1.x) branch. The mod checks
the game version at startup — the loader won't even load the wrong file.

## What the mod can do

<details>
<summary><b>Rare Loot</b></summary>

- Reads Hypixel's `RARE DROP!` lines, the loot bundles from the Crystal Nucleus and from
  the corpses in the Glacite Mineshafts, caught shards, fishing catches
  (`OUTSTANDING JUNK CATCH! ...`) and the dye messages (`WOW! ... found a Necron Dye!`).
- Also looks into your inventory: finds that Hypixel says nothing about at all still
  trigger. An open container blocks this, so that purchases don't become finds.
- Prices every find from the Bazaar, otherwise the Auction House, otherwise the NPC merchant. A price
  you entered yourself takes precedence over all of them.
- Four tiers with their own threshold, each with its own banner, toast, chat line and sound. If several finds drop almost
  at once (say Tier 1 and Tier 2), the sounds play one after another, the highest tier's first (the
  dye alarm before all tiers; the same tier sounds once) - or all at the same time: `Several sounds`.
- A separate dye alarm that goes off even when the dye currently has no price — and,
  if you like, dye sharing that ignores the threshold.
- Sharing to party and guild from a separate threshold - also for finds that only show up in your
  inventory (`Share inventory finds`). A find is never posted twice, and several at once
  go out one and a half seconds apart.
- Diagnostics button: logs what the mod saw and decided for every find.
</details>

<details>
<summary><b>Banner Sandbox</b></summary>

- One design instead of fixed styles: shape (rectangle, rounded, pill, oval, diamond,
  cut), background, border, accent, alignment, padding.
- Font styles bold, italic, underlined, strikethrough — separately for
  heading and value.
- Animations all the way up to a chest that springs open and throws out the find.
- Big entrance: the item flies across the screen, sparks rise.
- Designs can be shared as a code via the clipboard.
</details>

<details>
<summary><b>Profit Windows</b></summary>

- `/shoki shardprofit` — which shard fusion is worth it right now, with the stock from the
  Hunting Box you opened last.
- `/shoki craftprofit` — crafting and Forge recipes with cost, revenue, Forge time and
  coins per hour.
- `/shoki fishingprofit` — what an hour of fishing brings at every spot, with your own stats, shards and
  Bestiary: which items and creatures earn it, and the best hook, bait and pet for it. The Stats page opens
  `/stats`, the Shards page `/am`; you flip through the pages, the mod reads along and comes back to the
  window. What the game does not show you type in on the Setup page. Also inside: a stat builder, a guide to
  what is still missing at a spot, and prices of your own.
- `/shoki petprofit` — which pets are worth leveling.
- `/shoki corpseprofitcheck` — what a corpse in the Glacite Mineshaft (Lapis, Umber, Tungsten,
  Vanguard) currently drops on average, with and without the Frozen Corpse RNG Meter; the output
  appears in chat.
- Prices from the Bazaar (live every 15 seconds if you like) and the Auction House.
</details>

<details>
<summary><b>HUD Panels</b></summary>

- Mining: active commissions, pickaxe ability with cooldown, Sky Mall buff.
- Mineshaft: the shaft's corpses, keys and gemstone veins — see the section
  **Glacite Mineshafts**.
- Pet: name, level, progress — including overflow levels and a message on level-up.
- Forge: the Forge slots with item and time remaining, on every map. It reads the "Forges" widget of the
  tab list (Dwarven Mines; `/widget` if it is missing there), per slot `1) Refined Diamond: 2h 15m`, `EMPTY`, `LOCKED`
  or `Ready!`. What is remembered is the end time, not the time remaining: if you put something in and leave the mines,
  you see it keep running, even after a restart. You can set 1 to 7 slots (Forge > Slots shown); locked ones
  are not shown in the box, and the box only appears once the Forge has been read once. The time on other maps is
  a calculation: an item you collect only shows as empty once the tab list shows it. The Forge belongs to the profile -
  after switching profiles, "Forget saved times" or a visit to the mines helps.
- Performance: frames per second, server tick rate, self-measured ping and, if you like, the
  day counter - stacked or side by side in one line.
- Collections: what your sacks pick up, in collection units and in coins. Plus the
  next collection tier and, calculated from your pace, when you will reach it.
- Hunting tracker: every caught shard, priced and calculated per hour.
- Profit tracker: everything that drops into your inventory or a sack during a run
  — even without a chat line. For each item you can set whether it appears in the box and whether it is
  valued as sold instantly, placed in an order, given to the NPC or with your own price
  (`/shoki profit`). Correct numbers by hand with `[-]` and `[+]` while your inventory is open,
  remove an item entirely with the red [X] next to it, and with the note
  on the far left set a separate sound per item that plays on the next find — or by command
  (`/shoki profittracker <item> set|add|remove <number>`), with name suggestions from the first
  letter on. For each item you can set what it counts as: Bones as Enchanted Bones, Rough
  and Flawed as Fine, Magmafish and silver as gold — the conversion comes from the
  recipe, and the lines are merged. Conversion is done in whole items and
  only up to the set tier: 400 Bones are two Enchanted Bones and eighty Bones,
  and if you choose the block as the target, you see the rest as Enchanted Bones instead of Bones.
  It is set in the item list (`/shoki profit`) with the `as is` / `x1` /
  `x2` button or by command. Deleting and
  resetting ask for confirmation in chat first. Time and profit/h can be turned off individually, and the clock keeps running if you like.
  Three time periods — run, day and all-time total; clicking the heading switches between them.
  The day starts at the set hour, six in the morning by default. When the
  day changes, the totals move into the log `config/shokimod/profit-days.log` — a readable text file,
  one block per day, one line per item with quantity and value at that day's prices. The last
  120 days are available under `/shoki dayprofit`, with the items of each individual day. Days from before
  the log existed are converted automatically on the first start with prices (at the prices of the time of conversion, not
  of back then — nobody knows those), or on command with `/shoki profitlog migrate`. The day's time always
  keeps counting, even if the box shows no clock: every find counts for thirty seconds,
  and finds in quick succession keep the clock running.
  Throwing something away and picking it up again doesn't count, and neither does moving it around: armor and
  off-hand are included, so a helmet that moves from your head into your inventory is not a find —
  not even if the server moves it spread over two ticks (loadout switch)
  or takes a second to do it: whatever was just on your body is not a find.
  Taking items out of a sack doesn't count either — they were already counted when they
  fell into it. The same goes for an emptied stash and a claimed Bazaar order: both are
  items that arrive without having been found — as is a cancelled sell order,
  those were never gone. A pet is never worth less than what George
  pays for it — so a Baby Yeti is worth at least one million. Essence counts too — it
  is not in your inventory: if the tab list's Essence widget is on, its amount is read from
  there, otherwise the gain from the Action Bar (`+3 Fossil Essence`). A pet that reaches its
  maximum level counts too — at the price of a fully leveled one. For
  Golden, Jade and Rose Dragon that is level 200, for all others 100.
- Contest, nearby mobs.
- All boxes can be moved freely in the HUD editor (`/shoki hud`).
</details>

<details>
<summary><b>Glacite Mineshafts</b></summary>

- Shows the possible corpse locations of the layout you are standing in. The sidebar names the
  layout, the locations come from Meowdding's repo.
- Recognizes the corpses that are actually there by their helmet — with type and in their
  color: Lapis blue, Umber gold, Tungsten gray, Vanguard white. It only recognizes what you
  could see yourself: within range and with a clear line of sight, not through a wall.
  Glass and gemstone veins don't block the view.
- Remembers locations you found yourself, per layout and variant. The shared list knows
  five layouts only in their first variant and doesn't know the Little shaft at all — what
  you find yourself is there on your next visit. Export as JSON for submitting.
- Keys: which ones you are carrying, and `(no key)` on the corpse you can't open.
  Lapis needs none, Tungsten and Umber need their own, Vanguard needs a Skeleton Key.
- Locations you have stood at disappear. Once as many corpses are known as are still
  unopened, the remaining locations disappear as well.
- Gemstone veins, read from the blocks themselves: frame, type and size, and for the
  nearest one also the distance and a line to it. Veins with no air next to them are marked
  `(in wall)`. Configurable per layout, or all types.
- Configurable per layout: from how many corpses on mining out is worth it — one to four,
  no shaft has more. The checkboxes for Umber and Tungsten only say whether these types
  count towards that number or whether only Lapis counts.
- Party: share a corpse you have seen with coordinates (Lapis only, or all except Vanguard),
  and a call-out when there is a Vanguard corpse in the shaft. Anyone who also has the mod gets
  a marker in the type's color from the message. Coordinates appear in all messages
  as `x: -158, y: 10, z: -165` - Skyblocker recognizes this format in chat and offers the
  waypoint on click. The mod still reads the old format (`-158 10 -165`).
- Says in chat why nothing is being shown — unknown layout or rule not
  met — instead of staying silent.
- When you leave, a chat line with how many coins the shaft earned, valued at sell
  order prices. Rough and Flawed are derived from the Fine price (/6400 and
  /80 respectively), because their own Bazaar rate is too thinly traded — the same applies in the
  profit tracker.
</details>

<details>
<summary><b>Fishing</b></summary>

- Hotspots: circle in the color of its bonus, warning before it disappears, including a sound.
- Fishing catches feed into the alarm and the profit tracker — including those for which Hypixel writes no
  `RARE DROP!` line.
</details>

<details>
<summary><b>Mob Visuals</b></summary>

- Mark your own mobs: highlight, tracer line, name tag, world text. A name rule
  matches whole words in the name ("Rat" hits the rat, not the "Lift Operator").
- Color and style can be chosen freely per marker.
</details>

<details>
<summary><b>Critter Safari</b></summary>

- What is still missing in the biome, progress, nests, breakable walls, Rockmite Mounds.
- Shiny alarm with a call-out to the party.
</details>

<details>
<summary><b>Chat &amp; Reminders</b></summary>

- Chat rules: hide, replace, Action Bar, on-screen popup, toast — with your own
  audio files.
- Sound Settings (Alerts): the volume of each file in the sound folder individually, from 0 to
  100. It belongs to the file and applies wherever it is played - in addition to the Alert
  Volume and the rule's volume.
- Cake reminder with one click to catch up.
- Pest traps: warning as soon as enough traps are full, and when leaving the
  Garden with full traps. The status comes from Hypixel's tab widget.
- Pests in the Garden: outline and line to every pest that appears (Garden > Pests). Independent,
  without the switches of the mob list; the line there only goes to the nearest mob per entry.
  The range is always the whole plot (96 x 96) you are standing on - not configurable.
  The line goes to all pests or only to the nearest one (`Line to pest` dropdown). The outline sits on the visible model of the
  pest, not on the invisible silverfish underneath. A pest needs its silverfish or its bat nearby -
  your own pet with the same name (Mosquito, Rat, Slug) gets no line.
- Guild events from the ShokiTeufelBot: banner at the start, live leaderboard in the box.
- Party invites (Guild / Party category): a key accepts the pending invite (no
  default, valid for 60 seconds), and a configurable word in guild chat (default `+`, off)
  gets an invite button. A second key (`Invite key`, no default) invites everyone
  who wrote the word in the last 30 seconds all at once.
</details>

## Commands

| Command | What it does |
|---|---|
| `/shoki` | Settings |
| `/shoki hud` (also `/shoki hub` and `/shoki gui`) | HUD editor: move and scale boxes, choose the maps for each box |
| `/shoki effects` | The remembered potions: for each effect, box, alarm and the maps on which it appears in the box |
| `/shoki shardprofit` | Profit per shard fusion |
| `/shoki craftprofit` | Profit per crafting and Forge recipe |
| `/shoki fishingprofit` | What an hour of fishing earns at every spot with your own stats, and the best gear for it |
| `/shoki petprofit` | Profit per pet; for each pet the list shows the best offer and the best one at level 1 |
| `/shoki corpseprofitcheck` | Profit per corpse in the Glacite Mineshaft (Lapis, Umber, Tungsten, Vanguard) with and without RNG Meter, in chat |
| `/shoki topslayer` | The three fastest boss times per Slayer (and tier) in chat, from the times saved by Slayer > Boss Kill time |
| `/shoki profit` | The profit tracker's list: which finds count and how they are sold |
| `/shoki dayprofit` | What the past days earned, optionally by SkyBlock year or mayor; a click shows the items |
| `/shoki profitlog [migrate]` | Where the day log is and how many days it contains; `migrate` writes days from the config into the log |
| `/shoki pet` | Build the pet HUD |
| `/shoki update` | Fetch the newest version from GitHub; it is installed when you close the game |
| `/shoki profittracker <item> set\|add\|remove <number>` | Straighten out a number in the profit box; the name is suggested |
| `/shoki profittracker <item> countas <target>` | Count the item as its upcrafted version (`none` undoes it) |

## Is it safe?

The complete source code is open here — every line can be inspected, and the jar is built
from exactly that. If you want to check what the mod does, you will find the code under
[`src/client/java/com/shokiteufel/shokimod/`](src/client/java/com/shokiteufel/shokimod).
To the outside, the mod only talks to public Skyblock APIs (`api.hypixel.net`,
`hysky.de`, the NotEnoughUpdates repository) and to its own data branch on
GitHub. You can build it yourself with `./gradlew build`; the jar then ends up in `build/libs/`.

## License

LGPL-3.0-or-later, inherited from the upstream project GanKura. See [LICENSE](LICENSE).

All adopted features, their source mods and their licenses are listed in
**[CREDITS.md](CREDITS.md)**.
