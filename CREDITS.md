# Herkunft der Funktionen

Diese Datei beantwortet eine einzige Frage: **Was in ShokiMod kommt woher?**

Sie ist keine Höflichkeit, sondern Pflicht. ShokiMod steht unter LGPL-3.0, und wer
fremde Arbeit einbaut, nennt sie beim Namen — auch dann, wenn nur die Idee übernommen
wurde und keine einzige Zeile.

Gemessen am Stand vom 13.09.2026 (Version 1.6.3).

---

## Kurzfassung

ShokiMod ist ein **Fork von [GanKura](https://github.com/GanKuraDee/GanKura)**. Das
bleibt es auch: Die Vorgeschichte steckt im Repo, die Lizenz ist von dort geerbt, und
ein paar Dateien stehen noch fast unverändert da.

Ein *Abklatsch* von GanKura ist es nicht mehr. Der Vergleich gegen den Abzweigpunkt
(`39d3901`, GanKura 6.4.0 vom 22.08.2026) über 143 eigene Commits:

| | Zeilen | Anteil |
|---|---:|---:|
| praktisch unverändert aus GanKura | 532 | 2,6 % |
| aus GanKura, überarbeitet | 475 | 2,3 % |
| von ShokiTeufel | 19 337 | **95,1 %** |

Von GanKuras 111 Java-Dateien sind 83 gelöscht, 89 neue sind dazugekommen. Sechs
Dateien sind noch zu über 95 % Original.

Die treffendere Beschreibung ist deshalb: **ein Fork von GanKura, in dem von GanKura
kaum noch etwas steckt — und ein Zusammenschnitt von Funktionen, die anderen Mods
nachgebaut sind, plus einem größeren eigenen Teil.**

---

## Was von GanKura übrig ist

Fast unverändert (über 95 % gleich):

| Datei | Was sie tut |
|---|---|
| `ColorPickerScreen`, `ColorPalette`, `ColorSwatchButton` | Der Farbwähler, den alle Marker benutzen |
| `ScoreboardUtils` | Sidebar auslesen |
| `FloorDropHandler` | Boden-Fundstücke markieren (GanKura hatte es seinerseits von Skyblocker) |
| `HudRenderMixin`, `GizmoTextFogMixin` | Zeichen-Einhängepunkte |

Überarbeitet, aber erkennbar GanKura:

`BossNameplateRenderer`, `EntityTracerRenderer`, `PlayerGlowingMixin`,
`ArmorStandHeadOnlyGlowMixin`, `FloorDropParticleMixin`, `LocationScanner`,
`TabListScanner`, `ModMenuIntegration`, `WorldTextRenderMixin`.

Umgeschrieben bis zur Unkenntlichkeit, Idee von GanKura:

`EntityHighlightManager` (2007 → 388 Zeilen), `MobVisual` (432 → 46),
`WorldTextRenderer` (259 → 73), `GameState` (307 → 29), `ModConstants` (233 → 22),
`HudRenderer`, `NetworkHandler`, `EntityGlowingMixin`, `DayHud`.

**Was es aus GanKura nicht mehr gibt:** die kompletten Area-Minibosse (Broodmother,
Ashfang, Golem, Dragon, Magma Boss …) mit Stage Announce, HP-HUD, DPS-Rechner und
Loot-Quality; die Custom Waypoints; Armor-, Equipment-, Quiver-, Ferocity-, Yaw/Pitch-
und Armor-Stack-HUD; Warp-Cooldown-Queue; Server-Reboot-Alarm; die Menü-Tastenkürzel.
Nachgeprüft: Keines dieser Wörter kommt im heutigen Quelltext noch vor.

---

## Aus anderen Mods nachgebaut

### Critter Safari Tracker (MIT, Rok)

Die gesamte Safari-Seite geht auf crittermod zurück.

| Funktion | Was übernommen wurde |
|---|---|
| Critter-Artenliste | Arten und Stückzahlen je Biom (`Critters`) |
| „Fehlt noch"-Anzeige | Aufbau und Zeilen (`MissingHud`) |
| Fortschritts-Anzeige | Nachbau des CritterHud (`ProgressHud`) |
| Nest-Zähler | Nachbau des NestTracker |
| Wände und Rockmite Mounds | Koordinaten und Erkennungsregel (`SafariExtras`) |
| Vollbild-Einblendung | Aufbau des FullScreenAlert (Vorlage „Alert band“ in `BannerDesign`, früher `AlertBanner`) |
| Kasten-Layout | Der Panel-Aufbau beider Anzeigen (`HudPanel`) |
| Biom-Farben | Reihenfolge und Farben (`SafariBiome`) |
| Shiny-Erkennung | Die Prüfung hinter dem Präfix (`SparklingTarget`) |
| Welttext-Umriss | Nur Rahmen, keine Füllung |

### Skysoft (LGPL-3.0-only / LGPL-2.1-only, Akinsoft)

| Funktion | Was übernommen wurde |
|---|---|
| Rare Drop Titles | Der Grundaufbau des Fund-Alarms (`RareLootHandler`) |
| Rare Loot Sharing | Das Teilen in Party und Gilde, samt Vorlagen-Wortlaut |
| Fund-Erkennung | Portiert aus RareLootChatParser, RareLootItemIds, RareLootDisplayNames |
| Preis-Auflösung | Reihenfolge und Quellen aus RareLootValueResolver (`ItemValue`) |
| Profit/h | Die Idee, Pausen nicht mitzuzählen (`HuntingTracker`) |
| Fund-Erkennung am Inventar | Der Weg selbst: jeden Tick nachzählen statt den Chat zu lesen, mit Beruhigungszeit nach einem Wechsel und Blindheit bei offenem Behälter — aus SkyBlockInventoryChanges / ProfitTrackerItemTracking (`ItemChanges`) |
| Profit-Tracker | Aufbau und Bedienidee: Auswahl je Item, eigene Verkaufsart je Item, Preisquellen Instant Sell / Sell Order / NPC (`ProfitTracker`, `ProfitItemScreen`) |
| Item aus dem Inventar in den Tracker nehmen | Der Weg „Add Item“, Betriebsart „Inventory“: ein Item im eigenen Inventar anklicken (`ProfitTrackerHudControls.wasInventoryItemAdded`, `TrackedItemSelectionPanel`). Gebucht wird anders: Skysoft nimmt das Item in eine feste Liste auf, hier kommt der Stapel als Fund in den Kasten (`InventoryPick`, `ProfitTracker.takeIn`) |

### Skyblocker (LGPL-3.0-or-later, SkyblockerMod)

| Funktion | Was übernommen wurde |
|---|---|
| Chat-Regeln | Funktionsumfang: ausblenden, ersetzen, Action Bar, Einblendung, Toast, Ton |
| Gebiets-Liste | Location-Enum als Grundstock (`KnownAreas`) |
| Toast | Aufbau des BasicToast (`ShokiModToast`) |
| Special Effects | Die Erkenntnis, welche zwei Spielfunktionen das können (`SpecialEffects`) |
| Dye-Drop-Zeile | Das Muster, an dem Hypixels Meldung abzulesen ist |
| Preis-Rückfall | hysky.de als Tiefstpreis-Quelle |
| Floor Drops | Mittelbar — GanKura hatte es von dort |
| Eigener Slayer-Boss | Woran man ihn erkennt: der Name auf dem Schild des Bosses; wem er gehört, sagt die Zeile „Spawned by: <Name>“ daneben, sonst die Seitenleiste (`SlayerBossTarget`, `EntityHighlightManager`) |
| Slayer-Boss erschienen | Woran man es sieht: die Zeile „Slay the boss!“ im Kasten „Slayer Quest“ der Seitenleiste (`SlayerBossSpawn`) |
| Slayer-Minibosse | Die Namen der Minibosse je Slayer (`SlayerMinibossTarget`) - in Skyblockers `SlayerType` und SkyHanni gleich |
| Garden Plots Widget | Die Karte der Plots (`PlotGrid`, `PlotsState`, `GardenPlotsHud`; Einstellungen `GardenPlotsCategory`): Skyblockers `GardenPlotsWidget`. Regeln: ein Raster aus fünf mal fünf Plots, in der Mitte die Scheune, die Nummern 1 bis 24 an festen Plätzen (die Tabelle stimmt mit SkyHannis `GardenPlotApi` überein); die befallenen Plots stehen in der Zeile „Plots: 4, 12, 13“ des Widgets „Pests“ der Tab-Liste; ein Klick auf einen Plot schickt `/plottp <Nummer>`, auf die Scheune `/plottp barn`; „Close Inventory on Teleport“. Eigene Zutaten: kein Widget neben dem Inventar, sondern ein Kasten des HUD-Editors mit fünf Textzeilen (zweistellige Nummern, befallen rot, der eigene Plot grün), den Klick nimmt der vorhandene Weg für Klicks auf Kästen bei offenem Inventar an. **Nicht übernommen:** die eigenen Symbole je Plot (Rechtsklick), die Knöpfe „Open Desk“, „TP to Garden spawn“ und „Set Garden spawn“, das Einlesen der Plot-Namen aus „Configure Plots“, das Ausblenden der Statuseffekte |
| Input Calculator | Rechnen auf den Zahlenschildern von SkyBlock (`InputCalculator`, `SignInputRules`, `SignCalculator`, `SignCalculatorMixin`; Einstellung `InputCalculatorCategory`): Skyblockers `SignCalculator` und `AbstractSignEditScreenMixin`. Regeln: Auf einem Zahlenschild (zweite Zeile fünfzehn Pfeile, oder sechs; kein Suchschild, dessen dritte Zeile auf „your“ oder „query“ endet, und nicht „Enter name“) steht unter dem Titel in Grün „Eingabe = Ergebnis“ mit Tausenderkommas, ein Fehler in Rot; beim Fertigmachen ersetzt das Ergebnis eine Rechnung (Menge auf ganze Zahlen gerundet, Preis auf zwei Nachkommastellen; ein Preisschild erkennt man am Wort „price“ in der dritten Zeile); k, m, b für Tausend, Million, Milliarde. Eigene Zutaten: ein eigener kleiner Parser (Potenz vor Punkt vor Strich, Klammern, Vorzeichen) ohne Funktionen; eine Zahl allein oder mit k/m/b bleibt, wie sie getippt wurde (das versteht Hypixel selbst); ein negatives oder zu langes Ergebnis ersetzt nichts; der Einsprung steht in der nicht erforderlichen Mixin-Konfiguration. **Nicht übernommen:** die Funktionen (sqrt, log, sin ...), die Optionen „Requires Equals“ und „Close Signs With Enter“, die Gebots-Eingabe der Auktion und die Bazaar-Schnellmengen |
| Order icons (seit 2.6.10) | Die kleinen Zeichen oben links im Feld eines Auftrags in „Your/Co-op Bazaar Orders“ (`BazaarHelpers.iconFor`, `WindowHighlights.markIcon`/`onSlotDrawn`; Einstellung „Order icons“ in `BazaarHelpersCategory`): Skyblockers `BazaarHelper`. Regeln: Liegt etwas zum Abholen bereit (die letzte Zeile der Beschreibung ist „Click to claim!“) und steht „Filled: … n%“ da, so ist es ein gelbes Prozentzeichen unter hundert Prozent und ein grünes Häkchen bei hundert; sonst ein roter Wecker bei „Expired!“ und ein gelber bei „Expires in …“; Farben 0xE6BA0B, 0x1EE60B, 0xE60B1E, fett. Eigene Zutaten: die Zeichen kommen aus dem Einlesen des Fensters (alle fünf Ticks) statt aus Skyblockers Slot-Text-Mechanismus und werden mit dem Einsprung in `extractSlot` nach dem Stück gezeichnet (75 Prozent der Schriftgröße); sie gelten nur für Plätze, die „BUY …“ oder „SELL …“ heißen. Die Füllung des „Order helper“ ist seit 2.6.10 gleichmäßig und deckend wie bei SkyHanni (`Slot.highlight`), vorher durchscheinend mit hartem Rand |
| Calendar real time (seit 2.8.19) | Die graue Zeile mit dem Datum unter „Starts in:“ im Fenster „Calendar and Events“ (`CalendarRealTime`, `CalendarDates`; Einstellung `CalendarRealTimeCategory`): Skyblockers `DateCalculatorTooltip` (Abschnitt `Events`, Einstellung „Enable Date Calculator“). Der User kannte sie als Funktion von SkyHanni; SkyHanni hat sie nicht (am 01.12.2026 im Quelltext gesucht), sie kommt von Skyblocker. Regeln: Die Zeit aus „Starts in: 1d 14h 58m 9s“ wird zur jetzigen Uhrzeit gezählt, 30 Sekunden kommen dazu und auf die Minute wird abgeschnitten (also auf die nächste Minute gerundet); die Zeile steht direkt unter „Starts in:“, grau und schräg, in der Schreibweise „Wed Dec 2 2026 07:55“ in der Zeitzone des Rechners. Eigene Zutaten: Der Bezugspunkt wird je Ereignis gemerkt (das Datum wandert nicht, wenn man länger mit der Maus auf dem Ereignis bleibt; ändert Hypixel den Text, gilt der neue Augenblick), das Rechnen steht ohne Minecraft in `CalendarDates` und ist getestet, ein Schalter „24-hour clock“ (Vorgabe an), und die Funktion ist von Haus aus aus. **Nicht übernommen:** der zweite Teil von Skyblockers `DateCalculatorTooltip` (die Monatsansicht „Autumn, Year 498“, wo bei jedem Tag das Datum steht) |
| Pet level number (seit 2.9.0) | Die kleine Zahl mit der Stufe auf Pets, die noch nicht fertig sind (`PetLevelNumbers`; Einstellung `PetLevelCategory`): Skyblockers `PetLevelAdder` und `ChoosePetLevelAdder` und SkyHannis „Item Number“ „Pet level“ (`ItemDisplayOverlayFeatures`, `PET_LEVEL`) - beide haben es, der User wusste nicht, bei welcher Mod er es gesehen hatte. Regeln: Die Stufe steht im Namen des Pets („[Lvl 87] Enderman“); bei der Höchststufe steht keine Zahl; Skyblocker schreibt sie in der Farbe CREAM (0xFFDDC1), SkyHanni rechnet die Stufe aus der Erfahrung des Pets und vergleicht sie mit der Höchststufe der Art. Eigene Zutaten: die Zahl steht unten rechts im Platz wie bei „Book level“ (bei Skyblocker oben links, im Fenster „Choose Pet“ unten rechts; seit 2.9.3 liest die Mod dort die Stufe wie `ChoosePetLevelAdder` aus der Zeile „Equip:“ der Beschreibung und verlangt keine SkyBlock-Kennung am Kopf); die Höchststufe kommt nicht aus einer Namensregel im Code (Skyblocker: „Dragon“ im Namen, aber nicht „Ender Dragon“, sonst 100 oder 200 als fertig), sondern aus denselben Pet-Tabellen, aus denen auch der Pet-Gewinn rechnet (`PetLevels`, NotEnoughUpdates-Verzeichnis: Golden, Jade und Rose Dragon 200); fehlen die Tabellen noch, bekommt ein Pet ab 100 vorerst keine Zahl; das Rechnen steht ohne Minecraft in `PetLevelNumbers` und ist getestet; die Funktion ist von Haus aus aus. **Nicht übernommen:** SkyHannis Bedingung „mehr als 10 Erfahrung oder im Pet-Menü“ (ein Pet mit der Stufe 1 bekommt hier überall seine „1“), die Stufe aus der Erfahrung und die Zahl oben links |
| Command Aliases | Der zweite Reiter des Fensters `/shoki shortcut` (`CommandAlias`, `CommandAliasHandler`, `ShortcutScreen`; die Liste `aliases` der Config): Skyblockers „Shortcuts“, Gruppe „Command Shortcuts“ (`Shortcuts.modifyCommand`, `ShortcutsConfigScreen`). Regel: Ein kurzer Befehl wird beim Abschicken durch einen anderen ersetzt (`/g` schickt `/warp garden`), über `ClientSendMessageEvents.MODIFY_COMMAND`. Eigene Zutaten: Was hinter dem Alias steht, wird angehängt (bei Skyblocker gilt ein Eintrag nur für den ganzen Befehl; das Anhängen entspricht dort der Gruppe „Command Arg Shortcuts“), Groß und Klein und ein Schrägstrich davor zählen nicht, ein Alias darf aus mehreren Wörtern bestehen (der längste gewinnt), es wird nur einmal ersetzt (keine Kette, keine Schleife), und derselbe Haken wie bei den Tasten: von zwei gleichen Aliasen gilt nur das mit Haken (bei Skyblocker sperrt ein Doppelter den Knopf „Done“); der Reiter ist ein Teil des vorhandenen Fensters statt einer Liste mit Gruppen. **Nicht übernommen:** Skyblockers Vorgabeliste (`/s`, `/i`, `/h`, `/ga` ...: hier startet die Liste leer), die Wortersetzung in jedem Wort eines Befehls, die Rückfrage beim Löschen und beim Schließen mit Änderungen, und die Befehlsvorschläge für die Aliase (Skyblocker meldet sie als Client-Befehle an) |
| Search overlay (seit 2.11.7) | Das Fenster statt des Suchschildes im Basar und im Auktionshaus, mit Vorschlägen und den letzten Suchen (`SearchOverlay`, `SearchOverlayRules`, `SearchOverlayScreen`, `SearchOverlayMixin`; Einstellung `SearchOverlayCategory`): Skyblockers „AH/BZ Search Overlay“ (`SearchOverManager`, `OverlayScreen`, `LocalPlayerMixin`, am Klon gelesen, Stand 23.11.2026; Wunsch des Users mit dem Bild der Einstellung). Regeln: Das Suchschild von Hypixel trägt in der vierten Zeile „Enter query“; die ersten beiden Zeilen nehmen die Eingabe (je bis zu fünfzehn Zeichen, am letzten Leerzeichen getrennt, nie mitten im Wort); ob es der Basar oder das Auktionshaus ist, sagt der Titel des Fensters dahinter („Bazaar“, „Auction“, „Cosmetics“); der Einsprung ist der Anfang von `LocalPlayer.openTextEdit`; eine Suche, die mit „null“ beginnt, geht in Anführungszeichen. Kein Code übernommen: eigenes Java. **Abweichungen:** kein Museum (der Mod fehlt die Liste der Spenden), keine Befehle `/ahs` und `/bzs`, kein Knopf für Pet-Stufe 100, keine Sterne; die Vorschläge kommen aus der Item-Liste von Hypixel statt aus dem NEU-Repo und stehen mit den Namen, die mit der Eingabe beginnen, zuerst; die Suchen werden in der Config gemerkt. Von Haus aus aus. |

### SkyOcean (SkyOcean License v1 — Quelltext MIT, meowdding)

Der Hotspot-Kreis beim Angeln: Erkennung über den unsichtbaren Armorstand, Kreis in
der Farbe des Bonus, Warnung beim Verschwinden (`HotspotTracker`, `HotspotRenderer`).

Die Leichen-Stellen im Glacite Mineshaft: die Funktionsidee aus `CorpseWaypoint` —
Bauplan aus der Seitenleiste lesen und die möglichen Stellen dieses Schachts
einblenden. Eigene Umsetzung in Java (`MineshaftState`, `MineshaftCorpses`); von
SkyOcean stammt der Gedanke, nicht der Code.

### SkyblockCollectionTracker (LGPL-2.1-only, ChindeaOne)

Der Gedanke, die Schacht-Marker an eine Bedingung zu hängen: Dort erscheinen die
Routen nur in Schächten mit genug Lapis-Leichen. Übernommen ist die Idee, nicht der
Code — und hier steht die Bedingung nicht fest, sondern je Bauplan mit eigener Zahl
je Leichen-Sorte (`MineshaftRule`, `MineshaftRuleScreen`).

Dazu der Gedanke, neben Zuwachs und Tempo auch die nächste Stufe der Collection zu
zeigen und aus dem Tempo zu sagen, wann sie erreicht ist. Wie die Stufe gefunden wird,
ist hier anders: SCT holt den Stand über seinen eigenen Server
(`api.skyblockcollections.com`, Anmeldung per Mojang-Sitzung) und stellt das Zählen ein,
wenn der nicht erreichbar ist; hier stehen die Stufen in Hypixels eigener, schlüssellos
abrufbarer Liste, die die Mod für die Namen ohnehin schon holt (`CollectionData`).

### Meowdding-Repo (MIT, meowdding)

Die Koordinaten der Leichen-Stellen selbst: `repo/mining/mineshaft_corpses` — sechzehn
Baupläne mit ein bis drei Ausführungen, von Spielern zusammengetragen. Die Datei wird
zur Laufzeit geholt und liegt im Config-Ordner, statt mitgeliefert zu werden: So kommen
neu gefundene Stellen von selbst dazu.

### SkyBlock API (MIT, thatgravyboat)

Wo Hypixel den Schacht hinschreibt: in der untersten Zeile der Seitenleiste, hinter
Datum und Server, als `TUNG_1` (Bauplan und Ausführung). Das ist eine Tatsache über
Hypixels Anzeige — übernommen wurde das Muster, kein Code.

### RiccioFishingUtils (GPL-3.0-or-later, Riccio)

Die Kuchen-Erinnerung (`CakeReminder`): „Yum! You gain … for 48 hours!" mitlesen, je
Kuchen den Zeitpunkt merken, nach 48 Stunden melden, und die Liste leeren, sobald die
Tab-Liste wieder die volle Zahl Century Cakes zeigt.

**Abgeglichen am 13.09.2026** gegen RFUs
[`CakeExpiredAlert.kt`](https://github.com/Ricciow/RiccioFishingUtils-Modern/blob/main/src/main/kotlin/cloud/glitchdev/rfu/feature/other/CakeExpiredAlert.kt),
Zeile für Zeile:

| | RFU | ShokiMod |
|---|---|---|
| Ablauf-Logik | 48 h, `lastOutdated`-Differenz, Tab-Abgleich bei `current == total` | **gleich** |
| Muster (Chat, Tab) | zwei Regexe | **zeichengleich** (nur `^`/`$` ergänzt) |
| Sprache und Aufbau | Kotlin, drei getrennte Tick-Schleifen (20/300/3000) | Java, eine Schleife alle 20 Ticks mit Verzweigung |
| Datenhaltung | eigene Datenklassen `CakesEntry`/`Cake` mit `Instant` | `Map<String, Long>` in der Mod-Einstellung |
| Wiederholung | fest alle 3000 Ticks | einstellbar in Minuten |
| Zurücksetzen | eigener Befehl `/rfuclearcakes` | Knopf in den Einstellungen |
| Zusätzlich | — | `[Get Cakes!]` mit Klick-Befehl, Ton, Testknopf |

**Einordnung: inspiriert, nicht übernommen.** Der Ablauf ist RFUs, die Umsetzung ist
eigene Arbeit — andere Sprache, anderer Aufbau, andere Datenhaltung, andere
Bedienung. Wörtlich gleich sind allein die beiden Muster, und die beschreiben
Hypixels Chat- und Tab-Zeilen, nicht RFUs Erfindung.

Beim Abgleich fiel auf, dass die **Meldungstexte** wörtlich RFUs waren („… of your
cakes just expired!", „You have … expired cakes!", „Expired Cakes:"). Das sind
Riccios Sätze, keine Tatsachen über Hypixel. Sie sind durch eigene ersetzt — damit
steht nichts Geschriebenes aus einer GPL-Mod in dieser LGPL-Mod, und die Frage
erledigt sich, statt offen zu bleiben.

**Aura-Zeitgeber** (Fishing > Frozen Blaze > Aura timer, `FrozenBlaze.observe`,
`FrozenBlazeHud`) — Version 2.3.13. RFU zeigt seit 1.20.2 („Added frozen blaze aura
timer") einen Kasten mit den Sekunden, die die Frozen Blazing Aura noch wirkt. Gelesen
wurden `FrozenBlazeAura.kt` und `FrozenBlazeDisplay.kt` (Stand 1.20.3, 18.11.2026);
**übernommen ist die Regel**: dreißig Sekunden, Bewegung des Blicks UND des Körpers
nötig, die Restzeit ist die kürzere der beiden Uhren, beim Anlegen des Sets beginnen
beide von vorn, aus bei null. **Eigene Arbeit** ist alles Geschriebene: Java statt
Kotlin, eine Beobachtung je Tick mit nachrechenbaren Funktionen und Tests, ein Kasten
des HUD-Editors (Lage, Größe, Deckkraft), eigener Wortlaut („Blazing Aura", „OFF -
move!") und eigene Beschreibung. Ob Hypixel die Aura genau so prüft, ist hier nicht
nachgesehen; die Regel gilt, weil RFU sie so hat.

**Gruppenzeile eines Fangs lesen** (Fishing > Rare catch > From your party,
`RareCatchAlert.lesen`) — Version 2.14.19. RFU schreibt einen seltenen Fang in den
Gruppenchat („WOAH! A Water Hydra just surfaced! Catch #261 after 1d 9h!"). Gelesen
wurden `RareScPartyMessage.kt` und `SeaCreatureConfig.kt` (Stand 11.12.2026), um die
Vorlage und ihre Platzhalter zu kennen. **Übernommen ist nur das Erkennen** dieser einen
Zeile bei anderen Spielern, damit ihr Fang als Alarm erscheint; die Mod schreibt sie
nie selbst (eigene Fänge gehen weiter im Wortlaut von Feesh in die Gruppe). Das Muster
sucht Kennzeichen (Name zwischen „WOAH!" und „just surfaced!", „Catch #n after …"),
kein Code aus RFU ist dabei. Der Wortlaut ist Riccios Satz und keine Tatsache über
Hypixel; er steht hier nur als Erkennungsmuster, nicht als Meldungstext.

---

### NoammAddons (CC0-1.0, Noamm9, `Noamm9/NoammAddons`)

Aus NoammAddons kommt die **Funny Map** (Reiter *Funny Map*), die Suche des Körpers bei den **Stern-Mobs** (ikohS > Star mobs) und **Lava to Water**
(ikohS > Lava to Water). Alles ist in Java nachgebaut; die Regeln stammen aus Noamms Quelltext (Zweig `multiversion`, Ordner `features/impl/dungeon/map/` und `utils/dungeons/map/`; die
Stern-Mobs aus `StarMobESP` im Zweig `26.1.2-legacy`):

- Das Raster (11 x 11, Ursprung -185/-185, Raumabstand 32) und der **Welt-Scan** mit dem Kern-Hash der Blocksäule (y 140 bis 12; Kisten, Kolben,
  Wasser, Lava, Feuer und Bretter zählen als Luft): `KernHash`, `WeltScanner`.
- Die **Raumtabelle** `rooms-modern.json` (Zweig `data`, unverändert als Ressource `dungeonkarte/rooms-modern.json`): `RaumTabelle`.
- Das Lesen der Hypixel-Karte (Eingangsreihe, Farbnummern, Zustände, Kalibrierung je Stockwerk): `KartenLeser`.
- **Position und Größe** der Karte aus der Config von Noamm (Liste `hud`, Eintrag "Dungeon Map"): `NoammLage`.
- Stern-Mobs: der Körper steht eine Entity-ID vor dem Namensschild (beim Withermancer drei): `StarMobTarget.bodyIdOffset`. Am Mitschnitt von Schiggy
  (09.11.) bei allen 46 Schildern bestätigt.
- **Lava to Water** (`features/impl/visual/LavaToWater.kt`, `MixinFluidStateModelSet`, `MixinLavaFogEnvironment`, gelesen an Version 1.2.4): Lava bekommt das
  Flüssigkeits-Modell von Wasser (Einsprung am Rückgabewert von `FluidStateModelSet.get`), der Lava-Nebel fällt weg ("Hide fog") und auf Wunsch gibt
  ein Farbton dem Modell und der Sicht in der Lava eine eigene Farbe ("Color tint", Vorgabe 63/118/228). Nachgebaut als `LavaFishing`,
  `FluidStateModelSetMixin` und `LavaFogEnvironmentMixin`. Anders: Auf 26.3 liefert `getBaseColor` einen `Vector3fc` statt eines `int`, und der Nebel setzt
  auch `skyEnd` und `cloudEnd`; die Mixins stehen in einer eigenen, nicht zwingenden Konfiguration (`shokimod-lava.mixins.json`); das Modell mit Farbton
  wird zwischengemerkt statt bei jedem Aufruf neu gebaut; nach einem Wechsel der Einstellung werden die Abschnitte in Sichtweite neu gebaut.

Die Bilder der Funny Map sind die von NoammAddons (CC0): die vier Häkchen (grün, weiß, Kreuz, Fragezeichen) und der Pfeil des eigenen Spielers
unter `assets/shokimod/textures/gui/dungeonmap/` (aus `assets/noammaddons/textures/gui/dungeonmap/`, unverändert). Der Scan endet wie bei ihm, wenn
alle Chunks geladen waren (`hasScanned`), und die Karte von Hypixel wird nur bei einem Kartenpaket gelesen (`MapUpdater`).

Eigen sind die Darstellung (Flächen und Text im HUD), die Einstellungen, das Erkennen des Dungeons (wie "Hide Players") und die
Tests an echten Daten.

**Lizenz:** CC0 1.0 Universal (Public Domain; Datei `LICENSE` im Repository). Es gibt keine Bedingungen; die Herkunft steht trotzdem hier.
**Eine Besonderheit:** Noamm baut seine Karte in zwei Fassungen (`LEGIT` und `CHEAT`). Unentdeckte Räume zeigt nur die `CHEAT`-Fassung; das ist hier der
Zweck der Funktion, darum steht sie hinter einem eigenen Schalter (von Haus aus aus) mit einem Hinweis auf die Regeln des Servers.

### Odin (BSD-3-Clause, Odtheking, `OdinFabric`)

Aus Odin kommen die Funktionen im Reiter **Odin**. Jede ist in Java nachgebaut; die Regel stammt aus Odins Kotlin-Quelltext, und was
anders ist, steht dabei. Der Lizenztext folgt unten, wie die Lizenz es für die ausgelieferte Mod verlangt (Bedingung 2).

- **Hide Players** (`features/impl/render/HidePlayers.kt`, `EntityRendererMixin`) — Version 1.18.2. Ein Spieler wird nicht gezeichnet, wenn er
  ein echter Spieler ist (Kennung der Version 4; NPCs haben eine andere), nicht man selbst, und entweder alle ausgeblendet werden oder er
  näher als die eingestellte Entfernung steht; auf Wunsch nur im Dungeon. Nachgebaut als `HidePlayers` und `HidePlayersMixin`. Anders: Der
  Dungeon wird aus der Zeile der Tab-Liste ("Area: ..." oder "Dungeon: ..." mit "Catacombs") **und** aus dem Kasten der Seitenleiste
  gelesen, zweimal je Sekunde zwischengespeichert; der Einsprung versucht beide Formen von `shouldRender` (mit und ohne Teilticks) und steht in
  einer eigenen, nicht zwingenden Mixin-Konfiguration, damit eine geänderte Methode das Spiel nicht beim Start abbricht.
- **Camera** (`features/impl/render/Camera.kt`) — Version 1.18.3. Steht die Kamera am Ende eines Ticks auf der dritten Person von vorn, wird sie auf
  die erste Person zurückgesetzt. Nachgebaut als `FrontCamera`; die Regel ist dieselbe, die Einstellung ist ein Schalter in der Klappe "Camera"
  im Reiter Odin.
- **No Cursor Reset** (`features/impl/skyblock/NoCursorReset.kt`, `MouseHandlerMixin`) — Version 1.18.4. Öffnet sich ein Kisten-Fenster weniger als die
  eingestellte Zeit (Standard 150 ms, 0 bis 1000 in Zehnerschritten) nach dem Schließen des letzten Fensters, wird der Mauszeiger an die Stelle gestellt, an
  der er beim Schließen stand, statt in die Mitte. Nachgebaut als `NoCursorReset` und `MouseHandlerMixin`. Anders: Die Zeit nimmt der Mixin beim Schließen
  selbst (Odin führt sie jeden Tick nach); die Einsprünge sitzen an den Rändern von `grabMouse` und `releaseMouse` statt mitten in den Methoden; der
  Zeiger wird über GLFW gesetzt (`InputConstants.releaseMouse` gibt es nicht in jeder Version); und welches Fenster sich öffnet, kommt aus dem Fabric-Ereignis
  `ScreenEvents.AFTER_INIT`, weil der Zugriff auf das aktuelle Fenster je Version anders heißt.
- **Player Size** und die Ping-Anzeige: siehe weiter unten unter "Nur nachgeschlagen". Seit 1.18.1 steht Player Size als Unterreiter im Reiter Odin.

Der Lizenztext von Odin (Quelle: `LICENSE` im Odin-Repository):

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

Feesh ist die Fischerei-Mod, aus der die Funktionen unter **Fishing** (Rare catch, Sea creature HP, Trash books, Mute, Out of air, Frozen Blaze) und
Teile des Profit-Trackers stammen. Die Lizenz ist die **Apache License 2.0**: `LICENSE` im Repository und `"license": "Apache 2.0"` in `fabric.mod.json`
sagen dasselbe. Der Text ist derselbe wie beim Abschnitt IQ weiter unten und steht dort einmal vollständig. Ein eigener Urheberhinweis steht weder in
Feeshs `LICENSE` (die Vorlage am Ende ist nicht ausgefüllt) noch in den Quelldateien, und es gibt keine NOTICE-Datei; als Autor nennt `fabric.mod.json`
MoonTheSadFisher. Die Funktionen sind in Java nachgebaut; übernommen sind nur Daten und Muster, und wo das so ist, steht es bei der Funktion
(zum Beispiel die Tabelle der Meeresbewohner bei "Rare catch").

Die älteren Feesh-Einträge (Pet-Stufen, Rare catch, HP-Anzeige, Banner, Bücher, Mute, Out of air, Hotspot teilen) stehen weiter unten unter
"Nur nachgeschlagen"; für sie gilt dieselbe Lizenz auf dieselbe Weise.

- **Frozen Blaze erkennen** (`utils/PlayerUtils.kt`, `isInFrozenBlaze`, `FROZEN_BLAZE_ARMOR_IDS`) — Version 1.18.7. Das Set gilt als getragen, wenn alle vier
  Rüstungsplätze ein Stück der Frozen Blaze tragen: erkannt an der Kennung `FROZEN_BLAZE_HELMET`, `_CHESTPLATE`, `_LEGGINGS` oder `_BOOTS`, ersatzweise am Namen,
  und das alle fünf Ticks statt bei jeder Abfrage. Nachgebaut als `FrozenBlaze`. Anders: Die Erkennung läuft nur, solange eine der Funktionen unter
  Fishing > Frozen Blaze an ist. Darauf setzt die erste eigene Funktion dieses Unterreiters auf, "Hide players": Wer das Set trägt, sieht keine anderen
  Spieler (Feesh blendet an dieser Stelle nur Chatzeilen aus; das Ausblenden der Spieler ist eigen und nutzt den Einsprung von "Hide Players" aus dem Reiter Odin).
- **Hide lootshare messages when in Frozen Blaze armor** (`features/chat/HideLootshareMessages.kt`, `settings/categories/Chat.kt`) — Version 1.18.8. Solange das ganze
  Set getragen wird, werden die Chatzeilen "LOOT SHARE You received ... for assisting <Spieler>!" ausgeblendet, die jeder Kill der Party bringt. Feesh hat dafür ein
  Muster (`LOOTSHARE_ASSIST_PATTERN`) und blendet nur diese Zeilen aus - das README sagt zwar "all LOOT SHARE messages", der Quelltext tut es nicht; hier gilt der
  Quelltext. Nachgebaut als `FrozenBlaze.hidesLootshare`. Anders: Das Muster kennt auch die Schreibweise, die Hypixel heute verwendet (ein Ausrufezeichen hinter "LOOT SHARE",
  ein Zähler in Klammern am Ende), und die Zeile wird erst ausgeblendet, nachdem der Jagd-Zähler und der Rare-Loot-Alarm sie gelesen haben - bei Shards ist sie die einzige
  Meldung. Die Zeilen "from ... catching ..." bleiben.
- **Nearby rare** (`features/overlays/SeaCreatureHpTracker.kt`, `utils/EntityUtils.kt`: Namensschild "[Lv600] Name 69M/100M", Mob-Kennung = Kennung des Schildes minus eins) — Version 1.18.12.
  Die Erkennung der Bewohner aus den Namensschildern ist die der HP-Anzeige (siehe unten, "die HP-Anzeige der Meeresbewohner"), nachgebaut als `SeaCreatureHp.parse`.
  Neu ist, was darauf aufsetzt: eine Ansage je Mob, wenn ein seltener in den Umkreis kommt, und ein Kasten um seine Trefferbox (`SeaCreatureNear`,
  `SeaCreatureBoxRenderer`). Feesh hat beides nicht - sein Alarm liest nur den Chat. Die Tabelle der seltenen Bewohner ist dieselbe wie bei "Rare catch".

### SkyHanni (LGPL-2.1, `hannibal002/SkyHanni`)

Seit Version 2.4.10 (26.11.2026) werden Funktionen von SkyHanni nachgebaut, die der User dort sieht und hier haben will. Gelesen wurde der
Quelltext (Stand 25.11.2026, Version 7.48). **Übernommen ist jeweils die Regel** - was Hypixel schreibt, wo etwas liegt, wann etwas gilt -; **alles
Geschriebene ist eigene Arbeit**: Java statt Kotlin, eigener Aufbau über die Kästen, Banner und Einstellungen dieser Mod, eigener Wortlaut, eigene
Beschreibungen, eigene Tests. Es steht nichts Geschriebenes aus SkyHanni in dieser Mod.

- **Fishing > Lava to Water** (`LavaFishing`, `FluidStateModelSetMixin`): SkyHanni „Lava Replacement" (`LavaReplacement`, `LavaReplacementConfig`, `MixinFluidStateModelSet`). Regel: Lava, stehend und
  fließend, bekommt das Modell von Wasser in der undurchsichtigen Schicht (man sieht nicht hindurch); nur in SkyBlock, überall oder nur auf den gewählten Inseln (Kuudra, Dungeons, Crimson Isle);
  die Abschnitte werden beim Umschalten und beim Inselwechsel neu gebaut. Eigene Zutaten: das Modell von Wasser wird beim Aufruf geholt und einmal gemerkt (statt beim Backen der Modelle), die Insel
  steht im Tick fest und wird von den Mixins nur gelesen, der Neubau wartet eine halbe Sekunde auf einen ruhigen Zustand, und gelten beide Fassungen (die durchsichtige von NoammAddons unter ikohS),
  gewinnt die durchsichtige.
- **Fishing > Hook display** (`FishingHookDisplay`, `FishingHookHud`): SkyHanni „Fishing Hook Display". Regel: Hypixels Rüstungsständer am eigenen Haken
  trägt die Zeit; gelb und fett eine Zahl oder ein „!!!". Eigene Zutaten: Suche je Tick statt Namens-Ereignisse, einstellbarer Alarmtext mit „&"-Farbzeichen,
  Vorlaufzeit, Ausblenden des Originals über den vorhandenen Einsprung in `shouldRender`.
- **Fishing > Bait display** (`FishingBaitDisplay`, `FishingBaitHud`): SkyHanni „Fishing Bait Display". Regel: Der Köder liegt im letzten Platz der Schnellzugriffsleiste, in seiner
  Beschreibung steht „Bait Remaining: N"; ohne Köder „No Bait". Eigene Zutaten: Lesen alle fünf Ticks, ein Kasten des HUD-Editors.
- **Fishing > Cocoon settings** (`SeaCreatureCocoon`, `CocoonScreen`): SkyHanni „Cocoon Settings". Regel: Die Chatzeile „CAUGHT! You cocooned a X!"; je Bewohner Titel
  („X Has Been Cocooned") und Gruppenchat („My X has been cocooned!"), ohne eigene Wahl die seltenen. Eigene Zutaten: Titel über die Banner dieser Mod mit
  wählbarem Design und Ton, ein eigenes Fenster für die Liste (`/shoki cocoons`).
- **Slayer > Cocoon** (`SlayerCocoon`): SkyHanni „Slayer Cocoon Title" und „Slayer Cocoon Notification Sound". Regel: die Chatzeile „YOU COCOONED YOUR SLAYER BOSS"; Titel
  „Slayer Boss Cocooned!", zehn Töne im Abstand von hundert Millisekunden. Eigene Zutaten: Titel über die Banner dieser Mod (Design im Sandkasten), wählbare Tondatei, beides einzeln schaltbar, Testknopf.
- **Slayer > Spawn particles** (`SlayerSpawnParticles`, Einsprung in `ParticleHider.decide`): SkyHanni „Spawn Particles" (`HideSlayerSpawnParticles`). Regel: drei Arten (enchant = weiß,
  witch = lila, entity_effect = „Slayer specific"), nur bei laufender Slayer-Quest und nur nahe einem Mob, der in den letzten drei Sekunden gestorben ist (Abstand im Quadrat unter fünf).
  Eigene Zutaten: je Art drei Stellungen (wie es ist / ausblenden / immer zeigen), wobei „immer zeigen" über den vorhandenen Weg von „Show always" (`ParticleForce`) auch gegen
  Sodium Extra durchsetzt; die toten Mobs findet ein Tick alle zwei Ticks (`Mob.isDeadOrDying`) statt eines Gesundheits-Ereignisses; die Quest erkennt die Seitenleistenzeile „Slayer Quest".
- **Skill progress** (`SkillProgress`, `SkillLevels`, `SkillProgressHud`, `SkillBarHud`): SkyHanni „Skill Progress", „Progress Bar" und „Overflow" (`SkillApi`, `SkillUtil`, `SkillProgress`,
  `SkillTooltip`). Regel: Die Aktionsleiste schreibt „+3.5 Mining (12,345/40,000)" oder „+1.1 Mining (48.39%)"; aus dem Preis der nächsten Stufe folgt die Stufe, bei der Prozentform
  nennt sie das Widget der Tab-Liste; bei einer vollen Fähigkeit steht als Ziel 0 und als Stand die Erfahrung über der Obergrenze; das Menü „Your Skills" liefert den Stand vorab.
  Die Preise der Stufen bis 60 (zusammen 111.672.425) sind die der Hypixel-Wiki, ihre Summe belegt der Test; danach kostet jede Stufe 7.000.000 plus einen Zuschlag, der mit jeder Stufe um 600.000
  wächst und sich bei jeder zehnten verdoppelt (die Regel von SkyHannis `calculateSkillLevel`). Obergrenzen je Fähigkeit wie bei SkyHanni (Foraging 57, Fishing/Alchemy/Carpentry/Hunting 50, sonst 60).
  Eigene Zutaten: zwei Kästen des HUD-Editors (Zeile und Balken) statt fester Lage, der Balken mit Farbe, Regenbogen, Breite und Höhe, die gelesenen Stände in der Mod-Einstellung gespeichert,
  eine Rechnung der Prozentform, die über der Obergrenze nicht doppelt zählt, eigene Meldung bei einer neuen Stufe über der Obergrenze (ohne SkyHannis Belohnungszeilen), Tooltips und Stapelgröße im Menü
  der Fähigkeiten. **Nicht übernommen:** die Zeile mit allen Fähigkeiten, die Zeit bis zur nächsten Stufe, die Wunschstufe, die Erfahrung aus Geschenken und der Balken mit Texturen.
- **Inventory > Auction house** (`AuctionUnderbid`): SkyHanni „Auto Copy Underbid Price" und „Copy Underbid Keybind" (`AuctionHouseCopyUnderbidPrice`). Regel: Im Fenster „Create BIN Auction" liegt das Stück
  im Platz 13; sein Preis (niedrigster BIN mal Stapelgröße) minus ein Coin kommt in die Zwischenablage, einmal je Stück; ohne bekannten Preis wird sie geleert. In „Auctions Browser", „Manage Auctions" und
  „Auctions: ..." kopiert eine Taste den Preis der Auktion unter dem Zeiger (Zeile „Buy it now", „Starting bid" oder „Top bid") minus ein Coin. Eigene Zutaten: Die Preise sind die niedrigsten BIN des
  Profit-Trackers (`ItemValue.LOWEST_BIN`, auch für Pets), die Taste ist eine Taste dieser Mod (steigende Flanke), das Fenster kopiert beim erneuten Öffnen mit demselben Stück wieder, eigener Wortlaut.
- **Inventory > Bazaar** (`BazaarHelpers`, `WindowHighlights`, `BazaarSellHud`): SkyHanni „Purchase Helper", „Order Helper", „Best Sell Method" und „Cancelled Buy Order Clipboard" (`BazaarApi`,
  `BazaarOrderApi`, `BazaarOrderHelper`, `BazaarBestSellMethod`, `BazaarCancelledBuyOrderClipboard`). Regeln: Das gesuchte Stück ist in den Listen des Basars (Plätze 9 bis 44) grün; jeder Auftrag in
  „Your Bazaar Orders" heißt „BUY/SELL Name" und trägt Menge, „Filled: x/y", „You have n items to claim!" und „Price per unit: p coins" - „100%!" ist fertig (grün), ein Kaufauftrag unter dem besten
  Kaufauftrag oder ein Verkaufsangebot über dem billigsten Angebot ist überboten (gold); im Fenster eines Produkts (Platz 10 „Buy Instantly", Platz 13 das Stück) ist der Unterschied zwischen Sofortverkauf
  und Angebot (billigstes Angebot minus bester Kaufauftrag) mal die Menge im Inventar zu sehen; im Fenster „Order options" nennt Platz 11 („Cancel Order") die fehlenden Stücke, und nach
  „[Bazaar] Cancelled! Refunded N coins from cancelling Buy Order!" steht eine Zeile mit Klick zum erneuten Bestellen. Eigene Zutaten: Die Markierungen sitzen über den vorhandenen Einsprung vor dem Stück
  (`SlotBackgroundMixin`), die Preise sind die Basarpreise des Profit-Trackers (Spitzen des Auftragsbuchs), welcher Auftrag gemeint ist, merkt sich der Zeiger statt eines Klick-Ereignisses, die Suche
  merkt sich auch /bz und /bazaar, der Klick läuft über `/shoki bzreorder`, der Kasten ist ein Kasten des HUD-Editors, eigener Wortlaut. Nicht übernommen: Hide Order Owner, Hide Trade Partners, Daily Limit
  Tracker, Price Website, Max Items With Purse und Craft Materials - sie standen nicht im Auftrag.
- **Misc** (`NpcDayLimit`, `NpcDayLimitHud`, `WarpCommands`, `FixDoubleClicks`, `DoppelklickMixin`): SkyHanni „NPC Daily Limit Tracker" (`NpcDayLimitTracker`), „Shorten /warp" (`ShortenWarpCommand`),
  „Replace /warp is" (`WarpIsCommand`) und „Fix item double clicks" (`FixDoubleClicks`). Regeln: NPCs nehmen am Tag nur bis 500 Millionen Coins ab (Mitternacht GMT), gezählt aus der Chatzeile
  „You sold … for N Coins!", angezeigt als 400k/500m oder 400,000/500,000,000; ein Befehl, der nur aus einem Warp-Namen besteht, wird zu „/warp Name" (auf der privaten Insel ausgenommen: /jerry), und
  „/warp is" wird zu „/is"; bei einem Rechtsklick auf einen Block mit einem der sechs Blaze-Dolche oder einer Angel wird nur das Block-Paket nicht gesendet. Die Liste der 96 Warp-Namen ist die von SkyHanni
  (Tatsachen über Hypixels Befehle). Eigene Zutaten: der Zähler liegt in der Einstellungsdatei und gehört zum Spieler statt zum Profil, gespeichert wird höchstens einmal je Minute, beim Kürzen wird abgeschnitten
  statt gerundet, der Befehl wird über die Fabric-API (`ALLOW_COMMAND`) ersetzt, das Auslassen des Pakets sitzt in einem nicht erforderlichen Einsprung an `Connection.sendPacket`, eigener Wortlaut. Nicht
  übernommen: das Vervollständigen mit Tab und SkyHannis Ausnahme für /barn im Garten.
- **Misc › Prevent early commands** (`EarlyCommands`): SkyHanni „Prevent Early Command Execution" (`PreventEarlyCommands`). Regel: Hypixel antwortet in den ersten Sekunden auf einem Server auf
  manche Befehle mit „You may only use this command after Ns on the server!" (Tatsache über Hypixels Befehle); die Mod blendet die Antwort aus und schickt den zuletzt getippten Befehl nach der
  Sperrzeit nochmal. Eigene Zutaten: höchstens zwei Wiederholungen, die Antwort gehört nur zu einem Befehl der letzten fünf Sekunden, eine neue Welt verwirft die Wartenden, mehrere Wartende gehen
  mit Abstand hinaus, die Fabric-Ereignisse (`COMMAND`, `JOIN`, Tick) statt SkyHannis Zeitgeber, eigener Wortlaut.
- **Misc › Transfer cooldown** (`TransferCooldown`): SkyHanni „Transfer Cooldown" (`TransferCooldown`). Regel: In den ersten drei Sekunden nach einem Serverwechsel gehen `/is`, `/warp Ziel`,
  `/warpforge` und `/hub` nicht hinaus, sondern der letzte von ihnen wird nach den drei Sekunden gesendet (`/warpforge` als `/warp forge`, `/hub` als `/warp hub`; die drei Sekunden sind SkyHannis
  Wert, eine Tatsache über Hypixel). Eigene Zutaten: ein bloßes `/warp` (Menü) wird nicht gehalten, ein Wechsel der Welt verwirft den Wartenden, der Ort „SkyBlock" wird über den Wechsel gemerkt,
  Hinweise schon beim Halten, die Fabric-Ereignisse (`ALLOW_COMMAND`, `JOIN`, Tick) statt SkyHannis Zeitgeber, eigener Wortlaut.
- **Guild / Party › Party › Kick by role** (`PartyInfoApi`, `PartyInfoBridge`): Hypixels Mod API (`net.hypixel:mod-api`, MIT, github.com/HypixelDev/ModAPI) als optionale Abhängigkeit - nicht eingebaut, die
  Fabric-Mod „Hypixel Mod API" liefert die Klassen, ohne sie läuft alles wie vorher (`suggests` in der `fabric.mod.json`). Die Mod fragt mit `ServerboundPartyInfoPacket` und liest `ClientboundPartyInfoPacket`
  (in einer Party ja/nein, UUID und Rolle LEADER/MOD/MEMBER je Mitglied); „Player Kick" steht im Menü nur für Leiter und Moderatoren. Die Art der Nutzung (beim Hello-Paket, alle 30 Sekunden, nach Party-Meldungen,
  höchstens alle 5 Sekunden) ist bei Skysoft (`HypixelPartyApi`) gelesen. Eigene Zutaten: keine Klassen der Mod API außerhalb der Brücke (`PartyInfoBridge`), ein Fehler beim Anmelden schaltet die Quelle ab,
  eine unbekannte Rolle versteckt nichts, eigener Wortlaut.
- **Guild / Party › Party › Skip party chat without party** (`PartyChat`): Wunsch des Users. Regel: Hypixel antwortet auf `/pc ...` ohne Party mit „You are not in a party"; die Mod schickt ihre
  eigenen Nachrichten an den Party-Chat (Rare Loot, Shiny-Alert, Mineshaft, Cocoon, Leap-Menü u. a.) dann nicht, wenn Hypixels Mod API (`ClientboundPartyInfoPacket`, wie bei „Kick by role") sagt, dass man
  in keiner Party ist. Eigene Arbeit: ein Weg für alle zehn Stellen (`PartyChat#send`), ohne Auskunft oder ohne die Fabric-Mod geht alles hinaus wie vorher, Befehle, die der Spieler selbst tippt, bleiben unberührt.
- **Guild / Party › Party › Party from Hypixel** (`PartyApiRoster`, `PartyNames`): Skysoft (`PartyDisplay`, `HypixelPartyApi`) liest die Party aus Hypixels Mod API (UUID und Rolle je Mitglied, siehe „Kick by role"); die Namen
  holt Skysoft für Leute in derselben Lobby aus der Tab-Liste und schickt für alle anderen selbst `/party list`. Hier: Namen aus der Tab-Liste, sonst aus der Profilsuche des Spiels (`Services#profileResolver`, auf einem
  eigenen Faden, höchstens eine Anfrage je UUID und Minute) - es geht nichts in den Chat. Eigene Zutaten: die Liste wird erst übernommen, wenn alle Namen da sind, sonst gilt der Chat und „Read party on join" fragt wie
  bisher; Moderatoren vor Mitgliedern, dann nach dem Namen; die Chatzeilen halten die Liste bis zum nächsten Stand von Hypixel auf dem Laufenden; eigener Wortlaut.
- **Misc > Legion/Bobbin Overlay** (`LegionBobbin`, `LegionBobbinHud`): SkyHanni „Legion/Bobbin Overlay" (`LegionBobbinOverlay`, aus dem GUI-Bereich). Regeln: Legion zählt echte Spieler (UUID-Version 4) im Umkreis von
  30 Blöcken ohne einen selbst, höchstens 20, und gibt je Stufe 0,07 Prozent je Spieler; Bobbin' Time zählt Angelhaken im Umkreis von 30 Blöcken, höchstens 5, und gibt je Stufe 0,2 Prozent je Haken; die Stufen
  (`ultimate_legion`, `ultimate_bobbin_time` in den `enchantments` der vier Rüstungsteile) werden addiert, die Zeile steht mit „Hide without enchant" nur mit der Verzauberung an der Rüstung. Die Zahlen
  (30 / 20 / 0,07 und 30 / 5 / 0,2) stehen in SkyHanni-Repo (`Items.json`, `distance_enchant_data`) und sind Tatsachen über das Spiel; sie stehen hier fest im Code. Eigene Zutaten: Spieler und Haken werden alle
  fünf Ticks gezählt, die Rüstung einmal je Sekunde gelesen (SkyHanni: jeden Tick), der Kasten ist ein Kasten des HUD-Editors mit Beispielwerten, eigener Wortlaut. Nicht übernommen: das Nachladen der Zahlen aus
  dem Netz.
- **Inventory > Estimated Item Value** (`EstimatedItemValue`, `EivCalculator`, `EivData`, `EivLive`, `EivFormat`, `EstimatedItemValueHud`): SkyHanni „Estimated Item Value", „Estimated Item Value Tooltip" und „Estimated
  Wardrobe Price" (`EstimatedItemValue`, `EstimatedItemValueCalculator`, `EstimatedItemValueTooltip`, `EstimatedWardrobePrice`). Regeln: Der Wert ist der Grundpreis plus alles Verbaute in einer festen Reihenfolge
  (Umschmiedestein samt Kosten des Anbringens nach Seltenheit, Recombobulator, Art of War/Peace, Etherwarp, Kraftrolle, Singularität, Jalapeno- und Statistik-Buch, Anreicherung, Divan-Beschichtung, Mithril-Infusion,
  Free Will, Crimson-Prestige, Sterne mit Essenz, Coins und Gegenständen samt Kuudra-Stufen, Meistersterne, Hot-Potato- und Fuming-Bücher, Wet Book, Farming for Dummies, Overclocker, Silex, Transmission Tuner,
  Mana Disintegrator, Polarvoid, Bookworm, Pocket Sack-in-a-Sack, Helmskin, Rüstungsfarbe, Rune, Fähigkeits-Schriftrollen, Booster, Bohrer- und Angelteile, Edelstein-Plätze und Edelsteine, Verzauberungen mit den
  Sonderregeln für von sich aus aktive, Abschluss-Stücke, nur Stufe 1 oder 5, Buchpakete und stapelnde); es steht nichts da, wenn nur der Grundpreis bleibt; Preisquellen Sofortkauf, Sofortverkauf und NPC; die Zahlen
  werden abgeschnitten (56.1M, 12k); im Kleiderschrank steht unter dem Knopf eines Satzes jedes der vier Stücke mit Wert und die Summe. Die Tabellen (Umschmiedesteine, Essenz-Kosten, Edelsteinplätze von NEU-REPO;
  Items.json und Enchants.json von SkyHanni-Repo) sind Tatsachen über das Spiel und werden wie die Item-Namen aus dem Netz geholt. Eigene Zutaten: der Rechner läuft gegen eine Schnittstelle und ist ohne Spiel
  geprüft, der Gegenstand unter der Maus wird im Tick gelesen und alle drei Sekunden neu gerechnet, der Kasten ist ein Kasten des HUD-Editors, eigener Wortlaut. Nicht übernommen: der Herstellungspreis als Rückfall
  (der Grundpreis eines Stücks ohne Basar-, Auktions- und NPC-Preis bleibt null) und die Fehlerberichte von SkyHanni.
- **Chat (Teil 1)** (`ChatFilters`, `ChatFilterEngine`, `ChatRule`, `ChatPlace`, `GeneralChatRules`, `DungeonChatRules`, `PowderMiningFilter`, `CrystalNucleusFilter`,
  `StashFilter`, `WatchdogFilter`, `FarDeathMessages`, `WrapperBlocks`): SkyHanni „Chat“ und „Chat Filter Types“ (`ChatFilter`, `PowderMiningChatFilter`, `CrystalNucleusChatFilter`,
  `StashCompact`, `WatchdogHider`, `ArachneChatMessageHider`, `PlayerDeathMessages`, `PlayerDeathManager`, `DungeonChatFilter`, `DungeonBossMessages`, `GiftProfitTracker`, `SackApi`).
  Regeln: welche Zeilen Hypixel schreibt und welcher Schalter sie trifft - Lobby, Empty, Warping, Welcome, Guild/Event EXP, Winter Gifts, Kill Combo, Profile Join, Fire Sale, Reward
  Bundles, Event Level Up, Factory Upgrade, Hoppity, Sacrifice, Garden Pest, Legacy Items, Parkour, Teleport Pads, Feast Chef Ted, Others; die elf Arten der Dungeon Filters und die Reden
  der Dungeon-Bosse; Arachne Hider, Anita's Accessories, Sky Mall, Lottery; Hide Far Deaths (die Zeile „☠ Name …“, wer in den letzten 30 Sekunden nicht im Umkreis von 25 Blöcken stand);
  Sack Change Hider; Powder Mining (die Zeilen vor der Truhe, im Block nur die Belohnungen über der Schwelle, die Liste der unwichtigen, Goblin-Eier nach Farbe, Edelsteine nach Güte, der
  Rest als „+ 537 Gemstone Powder“); Crystal Nucleus (ein gefundener Kristall als Zeile mit „(n/5)“, ein Lauf als „Crystal Nucleus Run complete!“, die Reden der Hüter, von Professor
  Robot, King Yolkar und der Goblin-Wächter); Stash (vier Zeilen zu einer mit Klick, derselbe Stand nur einmal je Welt, Schwelle, „Hide Added“, /viewstash); Watchdog. Die Beispielzeilen
  der Tests sind SkyHannis „REGEX-TEST“-Zeilen ohne Farbcodes. Eigene Zutaten: alle Muster neu für den Klartext der Zeile mit einem Vorfilter, die Entscheidung als reiner Wert
  (`ChatVerdict`) mit austauschbarem Ort (`ChatPlace`), ein gemeinsamer Zustand für die Blöcke zwischen zwei langen Linien (`WrapperBlocks`), in dem die erste Zeile die Art bestimmt (die
  Farbe der Linie fehlt im Klartext), eine Notbremse für Blöcke ohne Ende, die Farbe der kurzen Powder-Zeilen aus dem Namen der Belohnung, Friend Join/Left und Diana aus den Meldungen von
  Hypixel (bei SkyHanni gibt es dafür nur den Schalter, keine Regel), die Liste der Bauteile bei Professor Robot (bei SkyHanni wird sie nie erreicht), „Show all“ bei den Edelsteinen zeigt
  auch die rohen (SkyHanni blendet sie trotzdem aus), eigener Wortlaut. **Nicht übernommen:** das nachträgliche Löschen schon gezeigter Zeilen (die leeren Zeilen um Stash und Watchdog
  bleiben, dafür gibt es „Empty“), die Warnung „Disable Empty Warnings“, das Vervollständigen mit Tab, die Dungeon-Schalter Rare Drops, Solo Class, Solo Stats und Fairy (bei SkyHanni unter
  Dungeon) und alles aus Chat, was nicht ausblendet (Peek Chat, Player Messages, Sound Responses, Rare Drop Messages, Copy Chat, Current Chat Display, Compact Potion/Bestiary/Enchanting/
  Jacob, Translator, SkyBlock XP in Chat, Show Actual Powder Gained, Shorten Coin Amounts, Hide Clickable Hints, Dark Auction Item Display).
- **Chat (Teil 2)** (`ChatRewrites`, `StyledText`, `Incoming`, `CompactPotionMessages`, `CompactBestiary`, `CompactExperimentRewards`, `CompactJacobClaim`, `ShortenCoins`, `ActualPowder`,
  `DarkAuctionItems`, `RareDropMessages`, `SkyblockXpInChat`, `ClickableHints`; die Einstellungen `ChatTabCategory`, `RareDropMessagesCategory`, `CompactPotionCategory`): die Funktionen von
  SkyHanni „Chat“, die eine Zeile umschreiben statt sie auszublenden (`CompactSplashPotionMessage`, `CompactBestiaryChatMessage`, `CompactExperimentRewards`, `CompactJacobClaim`,
  `ShortenCoins`, `DarkAuctionItemDisplay`, `RareDropMessages`, `SkyblockXPInChat`, `ActualGemstonePowderDisplay`, `ActionBarStatsData`, `ChatConfig.hideClickableHint`).
  Regeln: die sechs Tranknachrichten und ihre kurze Zeile „Potion Effect! … by …“ mit Klick auf /effects; der Bestiary-Block (Zeile „BESTIARY“, Stufe, Beschreibung beim Zeigen, Meilenstein
  als eigene Zeile, höchstens 15 Zeilen); die Belohnungen des Experimentation Table (nur in den drei Sekunden nach dem Schließen, 100 Millisekunden nach der letzten Belohnung);
  der Jacob-Block (Tickets, Bücher, Medaillen, Bits, Overclocker; die Bits sind die letzte Zeile, sonst 300 Millisekunden Pause); Zahlen am Anfang eines goldenen Teils als „5.1M“; die
  Rechnung des tatsächlichen Powders (Zuschläge innerhalb einer Gruppe addiert, Gruppen multipliziert; Bohrer, Sky Mall 15 %, Scatha 0,2 % je Stufe); das Stück der Dark Auction hinter
  der Zeile mit dem höchsten Gebot; die Seltenheit des Pets vor dem Namen (fünf Meldungen, „a“ wird zu „an“), der Name des Buchs in „RARE DROP! Enchanted Book“, die Meldung für
  ein Slayer-Buch ohne Zeile und die Liste der Slayer-Bücher; SkyBlock XP aus der Aktionsleiste in den Chat; der Hinweis „Click to …“ fällt weg, Klick und Hover bleiben. Die Beispielzeilen
  der Tests sind SkyHannis „REGEX-TEST“-Zeilen ohne Farbcodes (mit den Farben der Teile, wo die Regel sie braucht). Eigene Zutaten: die Zeile als Folge von Stücken mit Stil (`StyledText`:
  ersetzen, einfügen, anhängen, dabei bleiben Farbe, Klick und Hover je Stück), der Text mit Farbcodes für genau den Abschnitt, den ein Muster getroffen hat, statt Muster mit Codes, die
  Uhr des Chats (`poll`) statt verzögerter Aufgaben, zwei Stufen wie bei SkyHannis „Allow“ und „Modify“ vor und nach den Ausblend-Schaltern, die Bestiary-Zeile zwischen zwei langen Linien
  (die öffnende bleibt stehen, die schließende wird noch einmal geschrieben), die Zeile „RARE DROP! Enchanted Book“ wird bis zu 1,5 Sekunden zurückgehalten, bis das Buch im Inventar ist,
  statt nachträglich geändert zu werden, ein Anspruch des Experimentation Table ohne Belohnung und ein Block ohne Ende gehen nicht verloren, „Hide Clickable Hints“ liegt auf den vier
  Zeilen der Mod mit angehängtem Knopf, eigener Wortlaut. **Nicht übernommen:** das nachträgliche Löschen und Ändern schon gezeigter Zeilen, der HOTM-Zuschlag „Powder Buff“, die
  Attribute (Atomized Crystals und seine Echos) und das Ereignis „2x Powder“ bei „Show Actual Powder Gained“ (ShokiMod liest sie nicht; der Text beim Zeigen sagt es), die „User Luck“ an
  der Meldung für ein fehlendes Buch, und von SkyHannis Hinweisen die Zeile „[CLICK to … or disable this feature]“ unter ihren eigenen Meldungen (bei ShokiMod gibt es nur Knöpfe am
  Ende einer Zeile).
- **Chat (Teil 3)** (`ChatPeek`, `CopyChat`, `CurrentChatDisplay`, `ChatChannelTracker`, `ChatChannel`, `SoundResponseType`, `ChatSoundResponse`, `TabCompleteRules`,
  `CommandSuggestionTree`, `TabCompleteCommands`, `TabCompleteRosters`, `PartyRoster`, `GuildRoster`, `FriendRoster`, `AbiphoneContacts`, `PlayerNames`, `ChatLineReaders`,
  `CurrentChatHud`, zwei Mixins in `paket/mixin`; die Einstellungen `ChatSoundResponseCategory` und `TabCompleteCategory`): die Funktionen von SkyHanni „Chat“, die den Chat
  weder ausblenden noch umschreiben (`ChatPeek`, `CopyChat`, `CurrentChatDisplay`, `ChatSoundResponse`, `SoundResponseTypes`), und die Tab-Vervollständigung von Befehlen aus
  SkyHannis „Commands“ (`TabComplete`, `PlayerTabComplete`, `WarpTabComplete`, `GetFromSacksTabComplete`, `ShowItemTabComplete`, `ViewRecipeCommand`, `AbiphoneFeatures`,
  `StashCompact`, `SuggestionProvider`, `PartyApi`, `GuildApi`, `FriendApi`). Regeln: Peek Chat zeichnet den Chat im Vordergrund-Modus und mit der Höhe des offenen Chats,
  solange die Taste gehalten wird; Copy Chat kopiert mit Rechtsklick die Nachricht, mit Strg nur die Zeile unter dem Zeiger; Current Chat Display liest „You are now in the X
  channel“, die Rückkehr zu ALL und das Gespräch unter vier Augen (fünf Minuten, mit jeder Nachricht neu) und zeigt „Chat: Party (3 members)“; die fünfzehn Tierlaute mit ihren
  Wörtern (als Muster, ganze Wörter, Groß und Klein egal); die Befehle und Unterbefehle von /p, /f, /g, /msg, /visit, /invite, /ah, /pv, /trade, die Quellen der Namen (Insel,
  Freunde, beste Freunde, Party, Gilde), /warp, /call, /gfs (enthält statt beginnt), /show (die Plätze), /viewrecipe (nur mit Rezept) und /viewstash (item, material); Party,
  Gilde und Freunde aus den Meldungen von Hypixel (Beitritt, Austritt, Übergabe, /party list, /guild list, /friend list). Die Beispielzeilen der Tests sind SkyHannis
  „REGEX-TEST“-Zeilen ohne Farbcodes. Der Weg ins Spiel ist seit 2.6.6 der von SkyHanni (`MixinCommandDispatcher`): ein Mixin in Brigadiers
  `getCompletionSuggestions` (`CommandDispatcherMixin`), das die Liste des Servers durch die der Mod ersetzt, wenn diese etwas hat. Bis 2.6.5 waren es Client-Befehle von Fabric;
  die verloren gegen Befehle, die der Server schon kennt, und lieferten deshalb fast nie etwas. Eigene Zutaten: das Mixin braucht kein MixinExtras und keine Variablen aus dem
  Inneren der Methode (nur die beiden Parameter) und steht in einer eigenen, nicht zwingenden Konfiguration, der Baum der Unterbefehle ist durchlässig für Gruppen mit Bedingung (bei SkyHanni findet
  „/p kick Na“ deshalb nie die Mitglieder), die Zeile unter dem Zeiger bei Copy Chat wird über die Matrix des Chats zurückgerechnet, die Mitglieder der Freundesliste werden
  nur auf einer Seite von „/friend list“ gelesen (nicht in jeder Zeile, die „Friends“ sagt), eigener Wortlaut. **Nicht übernommen:** „Carry Customers“ (braucht SkyHannis Carry Tracker),
  SkyHannis Wort-Ersetzungen („Shwords“) bei Umschalt in Copy Chat, die Menü-Taste in Copy Chat, das Nachladen der Abiphone-Kontakte aus dem Netz (SkyHanni lädt sie; hier
  steht eine feste Liste, siehe unten), die Vorschläge für die Menge hinter /gfs, und das Merken des Chats in der Datei des Spielers.
  **/gfs seit 2.6.7 wie bei SkyHanni** (`SackItems`, `GfsUnderscores`): Vorschläge nur aus den Gegenständen, die in einen Sack passen (Anzeigenamen in Großbuchstaben mit
  Unterstrichen), an jeder Wortstelle, und beim Senden werden Unterstriche in bekannten Sack-Namen zu Leerzeichen. Die Liste der Sack-Gegenstände (681 in 34 Sacks, Stand 28.11.2026,
  `assets/shokimod/sack-items.txt`) stammt aus `constants/sacks.json` des NotEnoughUpdates-REPO (Tatsachen aus dem Spiel, keine Texte) und wird einmal am Tag aus dem Netz
  aufgefrischt. Eigene Zutat: Befehle, die die Mod selbst schickt (`/gfs OIL_BARREL 5`, `/gfs UMBER_KEY 2`), werden nie umgeschrieben (bei SkyHanni `senderIsSkyhanni`).
  **VIP Visits seit 2.6.8** (`VipVisits`): hinter `/visit` die sechs Namen aus `constants/VipVisits.json` des SkyHanni-REPO (Stand 28.11.2026), einmal am Tag aus dem Netz
  aufgefrischt, hinter dem Schalter „VIP Visits“ (aus). **Die Liste der /call-Namen** (`AbiphoneContacts`, seit 2.6.8 154 Namen) stammt aus der Kontakt-Tabelle des
  Community-Wikis hypixelskyblock.minecraft.wiki (Seite „Abiphones“, Stand 27.11.2026; das offizielle Hypixel-Wiki ist seit Juli 2026 geschlossen: alle 85 Kontakte mit allen
  Anrufnamen, auch denen mit Leerzeichen) und aus `constants/abiphone.json` des NotEnoughUpdates-REPO (`alixer`, `bingo`, `thaumaturgist`, `clerk seraphine`,
  `mad redstone engineer`, `spider tamer`, `wool weaver`; damit steht alles darin, was SkyHanni vorschlägt). Übernommen sind nur die Anrufnamen (Tatsachen, kein Wikitext);
  neue Kontakte des Spiels stehen erst nach einer Änderung der Liste darin. Eigene Zutat: bei `/call` zählt der ganze Text hinter dem Befehl, nicht nur das letzte Wort,
  damit „/call clerk s“ „clerk seraphine“ findet.
- **Chat (Teil 4)** (`PlayerChatParser`, `PlayerChatFormatter`, `PlayerChatBlacklist`, `TabPlayers`, `TranslatableLanguage`, `GoogleTranslate`, `Translator`,
  `TranslateOnClick`, `TranslateLines`; die Einstellungen `PlayerMessagesCategory` und `TranslatorCategory`): „Player Messages“ und „Translator“ aus SkyHannis „Chat“
  (`PlayerMessagesConfig`, `PlayerChatManager`, `PlayerNameFormatter`, `PlayerChatModifier`, `PlayerChatFilter`, `MultiFilter`, `TranslatorConfig`, `TranslatorCommand`,
  `GoogleTranslator`, `TranslatableLanguage`, `AdvancedPlayerList`). Regeln: die sechs Arten von Spielerzeilen (Chat an alle, Co-op, Party, Gilde, private Nachricht, „/show“)
  mit ihren Mustern und ihren „REGEX-TEST“-Beispielen (die Tests lesen sie ohne Farbcodes und mit Farbcodes), die Teile des Namens (Stufe, Emblem, Name samt Rang,
  Gildenrang, Rang und Gast-Hinweis der Privatinsel, Ironman und Fraktion aus der Tab-Liste) in der Reihenfolge der Einstellung, die Stufe mit grauen Klammern, der Name
  in der Farbe der Stufe oder ohne Rang (ADMIN bleibt, YOUTUBE auf Wunsch), die private Nachricht ohne Rang, der Rang-Verberger auch für Zeilen, die kein Spielerchat
  sind, der Abgleich der Sperrliste (gleich, beginnt, endet, enthält, enthält als Wort), die Liste der Sprachen mit ihren Codes und der Schreibweise in der Auswahl, die
  Adresse von Googles Übersetzer und die Form seiner Antwort. Eigene Zutaten: die Zeile wird Stück für Stück neu gebaut (Klick und Text beim Zeigen der Nachricht bleiben),
  die Farbcodes von SkyHannis Mustern werden als Farbe des Zeichens gelesen (gleich, ob Hypixel sie als Code oder als Stil schreibt), der Klick nennt eine Nummer statt des
  Textes (die Mod merkt die letzten hundert), das Textfeld „Language Code“ ist von Haus aus leer und gewinnt, wenn es gefüllt ist (so brauchen Feld und Auswahl keinen
  Abgleich), eine Nachricht von der Sperrliste bleibt auch mit „Same Chat Color“ grau, eigener Wortlaut. **Netzwerkanfrage:** Der Translator schickt bei einem Klick auf
  eine Spielerzeile (Schalter „Translate On Click“, von Haus aus aus) oder bei `/shoki translate <Sprachcode> <Text>` genau EINE Anfrage (HTTPS, GET) an
  `translate.googleapis.com`, ohne Schlüssel, in einem eigenen Thread mit zehn Sekunden Zeitlimit. Raus gehen der Text der einen angeklickten Zeile (nur die Nachricht,
  ohne den Namen davor) oder der Text des Befehls, die zwei Sprachcodes (Quelle „auto“, Ziel) und was jede Anfrage im Netz verrät (die Adresse des Rechners, der Kopf
  `User-Agent: ShokiMod`). Ohne Klick oder Befehl geht nichts raus, und die Tests machen keinen Netzzugriff. **Nicht übernommen:** der Teil „Bingo Level“ der Reihenfolge
  (SkyHanni liest die Zeichen und Ränge aus einer Datei seines Repos, die nicht im Quelltext liegt), SkyHannis Liste der Sperrwörter (sie liegt ebenfalls in seinem Repo;
  die Mod hat eine kleine eigene), die drei Muster des Rang-Verbergers für Namen ohne Rang in Zeilen, die kein Spielerchat sind, der Abgleich der Sprachauswahl mit dem
  Textfeld durch Rückrufe.
- **Fishing-Zeilen, Auction-house-Markierungen und Action Bar** (`SeaCreatureLines`, `AuctionHighlights`, die freien Farben in `WindowHighlights`,
  `SkillProgress.stripSkillGain`; die Einstellungen in `FishingCategory`, `AuctionHouseHelpersCategory` und `SkillProgressCategory`): drei kleine Funktionen aus SkyHanni
  (`SeaCreatureManager`, `AuctionsHighlighter`, `SkillProgress`, `SkillApi`). Regeln: „Compact Double Hook“ blendet die Zeile „It's a Double Hook! (Woot woot!)“ aus und
  merkt den Zeitpunkt; die nächste Fang-Zeile eines Meeresbewohners innerhalb von 100 Millisekunden bekommt „DOUBLE HOOK! “ in Fettgelb davor (Left) oder dahinter
  (Right), der Zeitpunkt wird nach einer Fang-Zeile vergessen, nicht bei einer anderen Zeile; „Shorten Fishing Message“ macht daraus „You caught a/an <Name>!“ in Blau
  mit dem Namen in der Farbe des Meeresbewohners; „Highlight Auctions“ färbt in „Manage Auctions“ die Einträge mit „Status: Sold!“ und „Status: Expired!“ ein, „Highlight
  Underbid Auctions“ die mit „Buy it now: N coins“, wenn N größer ist als der geschätzte Wert des Stücks (Summe von Estimated Item Value; bei gleichem Wert oder ohne
  Wert nicht); „Hide in action bar“ schneidet den Zugewinn „+881.8 Fishing (99.61%)“ samt den Leerzeichen davor aus der Aktionsleiste und trimmt den Rest. Eigene
  Zutaten: die Fang-Zeilen stehen schon in der Tabelle von Feesh (`SeaCreatures`), die Farbe des Namens ist deren Seltenheitsfarbe, die Aktionsleiste wird aus
  `MODIFY_GAME` gelesen und geändert (ALLOW_GAME lässt sie nur durch), damit jeder Leser das Original genau einmal sieht, der Zugewinn wird im Klartext erkannt und samt seinen
  Farbcodes entfernt, die Markierungen im Auktionshaus tragen freie Farben aus dem Farbwähler, eigener Wortlaut. **Abweichungen:** „Highlight Underbid Auctions“ gilt
  auch ohne „Highlight Auctions“ (bei SkyHanni liegt es darin), der geschätzte Wert wird mit der Stapelgröße malgenommen, ein Name mit „The“ davor bekommt keinen
  Artikel, „Hide in action bar“ wirkt nur, wenn der Zugewinn auch im Kasten gelandet ist, und alle Schalter außer „Hide in action bar“ sind von Haus aus aus (SkyHanni:
  Highlight Auctions und Compact Double Hook an, Hide In Action Bar aus).
- **Garden > Visitor Shopping List und Visitor Reward Warning** (`VisitorWindow`, `VisitorBook`, `VisitorOffer`, `VisitorDecision`, `VisitorReward`, `VisitorTab`,
  `ShoppingListText`, `VisitorPrices`, `VisitorShoppingHud`, `VisitorRewardNames`; die Einstellungen in `GardenShoppingListCategory` und `GardenRewardWarningCategory`): zwei
  Funktionen aus SkyHanni (`GardenVisitorShoppingList`, `VisitorRewardWarning`, `VisitorApi`, `GardenVisitorTooltip`, `VisitorPriceCalculator`, `VisitorReward`). Regeln: Die
  Namen der Besucher stehen im Widget „Visitors: (n)“ der Tab-Liste; das Fenster eines Besuchers erkennt man am Schild auf Platz 13 (vier Zeilen, die letzte „Offers Accepted: N“)
  und am Knopf „Accept Offer“ auf Platz 29, „Refuse Offer“ liegt auf Platz 33; die Beschreibung nennt unter „Items Required:“ die verlangten Gegenstände („Enchanted Carrot x3“, auch
  „8x Name“), nach einer Leerzeile unter „Rewards:“ „+20 Copper“, „+15 Garden Experience“ und Gegenstände, und „Click to give!“, sobald alles da ist. Die Liste summiert die
  verlangten Gegenstände aller Besucher, die weder angenommen noch abgelehnt sind, mit Menge und Preis; Besucher, deren Fenster noch nicht offen war, stehen als „New Visitors“
  mit Namen darunter, ein Klick auf einen Namen nimmt ihn (durchgestrichen) aus der Summe; sie steht im Garden (mit „Only when Close“ nur auf dem Plot der Scheune), in der Bazaar
  Alley und - mit „Farming Areas“ - auf den Farming Islands und auf dem Hof im Hub. Ein Copper ist so viel wert wie Green Thumb I durch 1500, der Preis eines Angebots ist der der
  verlangten Gegenstände abzüglich der Belohnungen (nie unter null). Die Sperre kennt sechs Gründe in fester Reihenfolge (gewählte Belohnung, nie bedienter Besucher, billiges
  Copper, teures Copper, kleiner Verlust, hoher Verlust), sperrt das Ablehnen oder das Annehmen und gilt nicht, solange die Umgehungstaste (Strg links) gehalten wird; die
  Zahlen (6.000 Coins je Copper, 150.000 Coins Verlust, Transparenz 180), die Liste der 32 Belohnungen samt der Vorauswahl von zehn, und die Chatzeile „Found Visitor Reward X!“
  beim ersten Öffnen. Eigene Zutaten: Java statt Kotlin; die Liste ist ein Kasten des HUD-Editors (Klick auf einen Gegenstand sucht ihn im Basar); jede Belohnung hat einen
  eigenen Schalter in einem Akkordeon statt einer ziehbaren Liste; die Klicks im Fenster kommen aus `ScreenMouseEvents.allowMouseClick` und die Tasten (Hotbar, Werfen, Tauschen,
  die ein Klick auf den Platz wären) aus `ScreenKeyboardEvents.allowKeyPress`, gezeichnet wird nach dem Fenster (`ScreenEvents.afterExtract`, mit zwei Zugriffen auf Lage und
  Platz unter dem Zeiger); das Fenster wird alle fünf Ticks gelesen; ein Besucher ist über seinen Namen geführt, nicht über die angeklickte Entität; die Preisregeln gelten nur,
  wenn alle verlangten Gegenstände und Green Thumb I einen Preis haben; der gesperrte Knopf nennt in seiner Beschreibung den Grund und die Umgehungstaste; „Show over Name“ ist ein
  Text auf dem Bildschirm über dem Rüstungsständer des Besuchers. **Abweichungen:** alle Schalter außer den Unteroptionen sind von Haus aus aus (SkyHanni: Enable, Notify in Chat,
  Show over Name, Block Refusing Reward und Block Refusing New Visitors an); ein Bingo-Profil erkennt die Mod nicht, „Block Refusing New Visitors“ gilt dort auch; was aus der Summe
  genommen wurde, gilt nur bis zum Neustart. **Nicht übernommen:** Show Sack Count, Show Super Craft und Item Preview (die Mod kennt weder die Mengen im Sack noch Rezepte noch
  das Verzeichnis der Besucher mit ihren Wünschen), die Menge in ein Schild einsetzen, die Zeilen im Tooltip („Visitor Inventory“), Accept Hotkey, das Einfärben der Besucher.
- **Inventory > NPC Shop Values** (`ShopValue`, `ShopPrices`, `ShopValues`, `ShopValueHud`; die Einstellungen in `ShopValueCategory`; seit 2.6.11): **eigene Funktion, keine der
  26.3-Umstellung** (steht nicht in `Update263Scope`, ruht nie mit dem 26.3-Schalter). Die Idee, in einem Händlerfenster zu zeigen, was ein Copper oder ein Pest in Coins wert
  ist, kennt SkyHanni (`SkyMartCopperPrice`, `PesthunterProfit`, LGPL-2.1); von dort stammt auch die Rechnung: Wert des Stücks abzüglich der übrigen Kosten, geteilt durch die
  Menge der Währung. Die Umsetzung ist eigene Arbeit: reines Java ohne Spielklassen (`ShopValue`), die Kosten stehen in der Beschreibung des Stücks (Zeile „Cost“ und darunter,
  eine je Zeile, „250 Copper“, „10x Green Candy“, „Enchanted Fig Log x24“), die Preise sind die der Mod (Basar nach Wahl Sofortverkauf oder Verkaufsorder, sonst niedrigste BIN, nie
  der NPC-Preis); ein Stück ohne Preis, mit einem Rohstoff ohne Preis oder mit einer zweiten Währung steht nicht in der Liste. Fünf Händler: SkyMart (Copper), Pesthunter's Wares
  (Pests), Fear Mongerer (Green Candy und Purple Candy, zwei Listen), Agatha's Shop (Agatha's Coupon), Miria's Shop (Miria's Coupon) und - seit 2.6.13 - der Bits Shop von
  Elizabeth (Bits; die erste Seite heißt „Community Shop“, jede Unterseite „Bits Shop - Sacks“, „Bits Shop - Stacking Enchants“ und so weiter bekommt ihre eigene Liste); die
  Seitenzahl im Titel („(1/2) …“) zählt nicht. Seit 2.10.18 dazu **Junker Joel** (Rusty Coin, Busted Belt Buckle und Old Leather Boot, je eine Liste, dazu eine vierte „Junk (combined)“
  für Stücke, die mehrere Sorten zusammen kosten): eine eigene Erweiterung, SkyHanni und Skyblocker haben diesen Händler nicht.
  **Abweichungen:** eine Liste je Währung mit den besten zehn (einstellbar, 3 bis 20) statt einer Tabelle mit allen Stücken, der Kasten steht dicht links neben dem Fenster
  (Einstellung „Position“, sonst Platz aus `/shoki hud`), von Haus aus aus. Seit 2.6.12 steht in jeder Zeile der ganze Wert des Stücks und in Klammern der Wert je Einheit
  der Währung (sortiert wird nach dem zweiten), und das Stück, auf dessen Zeile der Zeiger liegt, leuchtet im Fenster auf (ein gleichmäßig gefülltes Feld hinter dem Stück, wie beim
  Order helper; SkyHanni kennt das als „highlightsOnHoverSlots“). Der Zeiger wird im Kasten in jedem Bild gelesen (`NearbyOverlay`), gezeichnet wird in `extractSlot`
  (`SlotBackgroundMixin`).

- **Chest value (seit 2.9.6)**, `features/inventory/ChestValue.kt` mit `ChestValueConfig` (am Klon gelesen, Stand 3.12.2026): die Idee, neben einem Behälter die Gegenstände mit ihrem
  geschätzten Wert und die Summe zu zeigen; die Seiten der Enderchest (Titel „Ender Chest (3/9)“) und der Rucksäcke (Titel mit „Backpack“ und „Slot #“) zählen wie dort. Kein Code
  übernommen: `ChestValue` und `ChestValueHud` sind eigenes Java, gerechnet wird mit dem Rechner von Estimated Item Value der Mod (`EivCalculator`). **Abweichungen:** gleiche
  Gegenstände zum gleichen Wert in mehreren Plätzen sind eine Zeile (SkyHanni fasst sie nach Kennung und Wert zusammen), es gibt keinen Knopf für Sortierung, Format oder Darstellung
  (die Liste ist nach Wert absteigend, der Kasten kurz), keine Hervorhebung beim Zeigen auf eine Zeile, und die Seite wird je Fenster nur alle zehn Ticks gelesen; die Zahl der Zeilen
  (0 bis 20, bei 0 nur die Summe) und die Lage (links am Fenster oder im HUD-Editor) sind einstellbar, von Haus aus aus.
  Seit 2.9.10 erkennt die Mod auch Titel mit einem Zeichen vor der Klammer („Ender Chest ✦ (3/9)“, „… Backpack ✦ (Slot #3)“): Die Muster der Titel sind aus Skysofts Lager-Übersicht
  (`enderChestTitlePattern`, `backpackTitlePattern`) und Skyblockers `BackpackPreview` (beide am Klon gelesen, Stand 3.12.2026) übernommen, kein Code.

- **Sack overview (seit 2.9.15)**, `data/skyblock/SkyBlockSackContents.kt` und `SkyBlockSackChanges.kt` von Skysoft (am Klon gelesen, Stand 4.12.2026; Skysoft steht unter LGPL-3.0): die Idee,
  den Inhalt der Säcke nicht von Hypixel zu erfragen, sondern aus den Fenstern der Säcke zu lesen, die man geöffnet hat (Titel endet auf „Sack“, ausgenommen „Sack of Sacks“; je Gegenstand
  die Zeile „Stored: N“), und je Profil zu merken. Kein Code übernommen: `SackOverview` ist eigenes Java; gelesen wird mit dem Leser von Sack value (`SackValue`), gespeichert wird je Sack
  und Seite in `config/shokimod/sack-cache.json`. In „Used Software“ von Skysoft steht dafür nichts (nur Daten-Repositories und Bibliotheken: SkyBlock API Repo, NEU-Repo, Wiki, MoulConfig,
  Fabric, Hypixel Mod API). **Eigenes Anliegen** (Wunsch des Users, 4.12.): im Tooltip von „Sell Sacks Now“ die Posten hinter Hypixels zehn besten („N x Other items“) einzeln zeigen,
  zehn je Seite, mit den Pfeiltasten blättern und zwischen Insta Sell und Sell Order umstellen - weder Skysoft noch SkyHanni haben das. **Abweichungen:** Die Liste ist so vollständig
  wie die geöffneten Säcke; die Rangfolge ist die der Mod (Preise wie bei Sack value, Edelsteine aus dem Fine-Preis) und kann von Hypixels um eine Stelle abweichen. Von Haus aus aus.
  Seit 2.9.17 liest die Mod die Knöpfe im Menü „Sack of Sacks“ (Name endet auf „ Sack“), um zu wissen, welche Säcke es gibt (SkyHanni `ItemUtils.isSack` und `hideSackOfSacks`, Skysoft
  `SACK_OF_SACKS_MENU`, am Klon gelesen, Stand 4.12.2026; kein Code übernommen), und hinterlegt die noch nie geöffneten rot; der Tooltip nennt sie.
  Seit 2.9.20 liest die Mod auf Wunsch des Users auch das Fenster „Sacks“ der Mod SkyBlockPv (`me.owdding.skyblockpv`, `SacksScreen.getRawInventory`, am Jar von 1.8.9 mit javap gelesen; Reflexion ohne
  Verweis auf die Mod, kein Code übernommen) als Voll-Scan, und Hypixels eigene zehn Posten im Tooltip gehören zur Liste. **Eigenes Anliegen**, weder bei Skysoft noch bei SkyHanni.

- **Auction duration (seit 2.9.18)**, Wunsch des Users (4.12.2026): im Fenster „Auction Duration“ ein Knopf für die längste Zeit (14 Tage), damit man nicht über „Custom Duration“ gehen und
  die Zeit auf dem Schild tippen muss. Die Idee, ein Schild mit einem Knopf vorzufüllen (`messages[0] = value`), kennt man aus Skyblockers `BazaarQuickQuantities` (am Klon gelesen, Stand
  4.12.2026); dort sitzen die Knöpfe im Schild selbst. Kein Code übernommen: `AuctionDuration` ist eigenes Java; der Klick wird wie beim Leap Menu als ein Klick auf einen Platz im
  Serverfenster weitergegeben. **Abweichungen:** Der Knopf liegt auf einem leeren Platz neben „Custom Duration“ (Fenster der Mod, kein Gegenstand des Servers), das Schild wird nur
  gefüllt und nicht bestätigt (ein Klick, eine Handlung am Server); die Tage sind einstellbar (3 bis 14). Von Haus aus aus.

- **Heart perks (seit 2.10.1)**, SkyHanni `features/mining/HotxFeatures.kt` mit `data/hotx/HotxHandler.kt`, `HotmData.kt`, `HotfData.kt` und den Einstellungen `highlightEnabledPerks` und
  `levelStackSize` (am Klon gelesen, Stand 4.12.2026; LGPL-2.1) sowie Skyblockers `item/slottext/adders/HeartOfTheXAdder.java` mit `HotmPerkLevelAdder` und `HotfPerkLevelAdder` (LGPL-3.0): die
  Idee, die Perks in den Fenstern Heart of the Mountain und Heart of the Forest farbig zu hinterlegen (gesperrt dunkelgrau, aktiv grün, aus rot) und ihre Stufe in den Platz zu schreiben, dazu die
  Muster der Beschreibung („Level N/M“, „ENABLED“ oder „SELECTED“, „Requires …“, „Click to unlock!“; auf der Höchststufe fehlt „/M“). Kein Code übernommen: `HeartPerks` ist eigenes Java.
  **Abweichungen:** SkyHanni erkennt die Perks an einer Liste von Namen, hier gilt die Form der Beschreibung (die Namen der Kerne ausgenommen); SkyHanni zeigt die Stufe nur bei einem aktiven
  Perk unter der Höchststufe, Skyblocker immer und in Gold auf der Höchststufe - hier ist SkyHannis Regel die Vorgabe und Skyblockers Weise die Einstellung „Show max level“; Tokens auf dem Herzen
  und die Anzeige der wechselnden Perks fehlen. Von Haus aus aus.

- **Stats tuning (seit 2.10.16)**, SkyHanni `features/inventory/StatsTuning.kt` mit der Einstellung `points` („Tuning Points“) in `config/features/inventory/StatsTuningConfig.kt` (am Klon gelesen,
  5.12.2026; LGPL-2.1) sowie Skyblockers `item/slottext/adders/StatsTuningAdder.java` (LGPL-3.0): die Idee, im Fenster „Stats Tuning“ die Punkte je Wert als kleine Zahl in den Platz zu schreiben
  (aus der Zeile „Stat has: N points“ der Beschreibung), dazu bei Skyblocker die freien Punkte (Zeile „Unassigned Points: N!!!“; die Einstellung heißt dort „Displays your assigned and unassigned
  tuning points“). Kein Code übernommen: `StatsTuning` ist eigenes Java. **Abweichungen:** Die freien Punkte stehen auf dem Platz, dessen Beschreibung die Zeile trägt (bei Skyblocker nur auf dem
  Gegenstand „Stats Tuning“); die Punkte im Wert sind weiß, die freien gold; eine Null bleibt leer (Skyblocker), SkyHanni zeigt sie - hier die Einstellung „Show zero“; SkyHannis weitere
  Einstellungen (Werte im Thaumaturgy-Fenster, gewählte Vorlage hervorheben, Werte der Vorlagen) fehlen. Von Haus aus aus.

- **Chocolate Factory stats (seit 2.10.17)**, SkyHanni `features/inventory/chocolatefactory/CFStats.kt` mit `data/CFDataLoader.kt`, `CFTimeTowerManager.kt`, `CFApi.kt` (`timeUntilNeed`) und
  `hitman/HitmanApi.kt` (am Klon gelesen, 5.12.2026; LGPL-2.1): die Idee, im Fenster `/cf` einen Kasten mit der Schokolade, der Produktion, dem Multiplikator, dem Barn, den Ladungen des Time
  Towers, dem Leaderboard und dem Rabbit Hitman zu zeigen, dazu die Muster der Zeilen (z. B. „Your Barn: 16/450 Rabbits“, „Charges: 2/3“, „Next Charge: 7h59m58s“, „Available eggs: 3“) und die
  Rechnung der Zeit bis zum Prestige. Kein Code übernommen: `ChocolateFactoryStats` und `ChocolateFactory` sind eigenes Java. **Abweichungen:** Gelesen wird jeder Platz, den ein Muster trifft,
  nicht feste Platznummern; der Stand wird nicht gespeichert, der Kasten steht nur im Fenster (und in „Hoppity“ und den Milestones mit dem letzten Stand); bei laufendem Time Tower steht die Zahl der
  Ladungen mit dabei (SkyHanni zeigt dann nur „Active“); die Plätze des Hitmans werden nie unter null gezählt. **Fehlt:** die Zeit bis zum besten Upgrade, „Full Hitman Slots“ und „Hitman Claims“
  (brauchen die Tabellen aus dem Repo von SkyHanni), das Kaninchen Mu im Time Tower (+0,7) und Einstein (7 statt 8 Stunden je Ladung); SkyHannis übrige Funktionen der Fabrik (Hervorhebung der
  Upgrades, Warnungen, Tooltips, Tastenkürzel). Von Haus aus aus. **Seit 2.11.0 dazu** die Zahlen auf den Icons, SkyHannis „Show Stack Sizes“ (`CFInventory.onRenderItemTip`, `CFUpgrade.stackTip`:
  Stufe der Mitarbeiter in der Farbe ihres Ranges, Stufe der Upgrades, grünes Häkchen auf der höchsten Stufe, ebenfalls ohne Code): erkannt an den Namen der Plätze („Rabbit Bro - [14] Employee“,
  „Time Tower III“) statt an den Platznummern aus dem Repo; der Kasten steht nicht im HUD-Editor, sondern immer an seiner Standardlage. Seit 2.11.1 zeigt der Time Tower auf seinem Icon die Ladungen (grün, solange er läuft, sonst rot) und der Hitman die Eier zum Abholen: das hat
  SkyHanni nicht, es ist ein Wunsch.

- **Visitor chat (seit 2.10.2)**, SkyHanni `features/garden/visitor/GardenVisitorChat.kt` (`hideChat`), `GardenVisitorCompactChat.kt` (`compactRewardChat`) und `VisitorPriceCalculator.kt`
  (`calculatePricePerCopper`) (am Klon gelesen, Stand 4.12.2026; LGPL-2.1): die Idee, die Sprechzeilen der Besucher auszublenden, den Block nach „OFFER ACCEPTED“ („REWARDS“ und die vier Zeichen
  eingerückten Belohnungszeilen) zu sperren und als eine Zeile mit den Originalzeilen als Text beim Zeigen zu senden (bei Copper, Farming XP, Garden Experience und Bits nur die Zahl), dazu die
  Rechnung Preis der verlangten Gegenstände durch Copper. Kein Code übernommen: `VisitorChat` ist eigenes Java. **Eigenes Anliegen des Users** (4.12.): die Coins je Copper stehen hinter dem Copper in
  der kurzen Zeile, einstellbar auf den Preis eines NPC (Vorgabe) oder Insta Buy; die verlangten Gegenstände kommen aus dem Tooltip von „Accept Offer“ (nicht aus dem Besucherbuch).
  **Abweichungen:** SkyHanni nimmt Besucher mit langen Gesprächen vom Ausblenden aus (Liste im Repo), hier gibt es die Ausnahme nicht; SkyHanni erkennt Besucher auch an ihrer Figur im Stall, hier nur
  am offenen Fenster und an der Tab-Liste. Von Haus aus aus.

- **Pet exp tooltip (seit 2.9.7)**, `features/pets/PetExpTooltip.kt` (am Klon gelesen, Stand 3.12.2026): die Idee, bei gehaltener Umschalttaste (oder immer) in die Beschreibung eines Pets
  zwei Zeilen einzufügen - „Progress to Level 100: 48.7 %“ und einen Balken mit Erfahrung/Ziel -, hinter der Zeile „MAX LEVEL“ (zwei Zeilen dahinter) oder „Progress to Level“ (drei
  dahinter); die Erfahrung steht in den eigenen Daten des Pet-Items (`petInfo`). Kein Code übernommen: `PetExpTooltip` ist eigenes Java. **Abweichungen:** SkyHanni rechnet mit festen
  Zahlen (25.353.230 bis Stufe 100 für jede Seltenheit außer Bingo, 210.255.385 bis Stufe 200); hier kommt das Ziel aus den Pet-Tabellen der Mod (`PetLevels`, NotEnoughUpdates-
  Verzeichnis), also je Art und Seltenheit genau. Bei Pets, die bis 200 gehen, gilt erst die 100, danach die 200 (SkyHanni hat dafür die Einstellung „Show Dragon Egg“). Das Ziel steht
  mit allen Stellen da (SkyHanni kürzt es). Einstellungen: „Enabled“ und „Show always“, beide von Haus aus aus.

- **Pest timer (seit 2.9.8)**, `features/garden/pests/PestSpawnTimer.kt`, `PestSpawn.kt` und `PestTimerConfig.kt` (am Klon gelesen, Stand 3.12.2026): die Idee und das Verhalten - ein Kasten mit
  „Last pest spawned: 8s ago“ und „Pest Cooldown: 1m 8s“, eine Warnung eine einstellbare Zeit vor dem Ende des Cooldowns („Warn Before Cooldown End“, 5 s), und „Custom Pest Cooldown“
  (der Cooldown zählt ab dem Spawn statt aus der Tab-Liste, mit dem Perk „Pest Eradicator“ von Finnegan eine kürzere Zeit). Übernommen sind die Muster der Zeilen: die Chatzeilen
  „GROSS! A Pest has appeared in Plot - 4!“ und „YUCK! 4 Pest have spawned in …!“ (die Zeile „While you were offline“ zählt nicht), das Widget „Pests“ der Tab-Liste mit den Zeilen
  „Cooldown: 1m 58s“ / „READY“ / „MAX PESTS“ und „Alive: 8“ (acht lebende Pests heißen „MAX PESTS“) und die Reihenfolge, nach der der eigene Cooldown die Zeit des Widgets ersetzt.
  Kein Code übernommen: `PestTimer`, `PestCooldownTab` und `PestTimerHud` sind eigenes Java. **Abweichungen:** Die Warnung ist eine Chatzeile mit Ton (wie die Erinnerung an volle
  Pest-Fallen) statt eines Titels auf dem Bildschirm, es gibt keine Wiederholung der Warnung und keine Zeile mit der Durchschnittszeit, der Kasten hat keine Einstellung „nur mit
  Werkzeug in der Hand“, die Standardzeiten sind 130 und 70 Sekunden (SkyHanni 135 und 75), und der Perk kommt aus den Wahldaten der Mod (`SkyBlockYear`: Perk des Bürgermeisters oder
  des Ministers). Von Haus aus aus.
- **Alerts > Reminder > Ubik's Cube** (`UbikReminder`): SkyHanni „Ubik's Cube Reminder" (`UbikReminder`, `MountaintopConfig`, gelesen am 09.12.2026). Übernommen ist die Regel: Der Würfel im Rift hat
  zwei Stunden Wartezeit; sie beginnt, wenn das Fenster „Split or Steal“ aufgeht; die Chatzeile „SPLIT! You need to wait 1h 23m before you can play again.“ nennt die genaue Restzeit und setzt sie neu;
  ist die Zeit um, kommt in SkyBlock einmal die Meldung „Ubik's Cube is ready in the Rift!“, danach bleibt es still. Kein Code übernommen: `UbikReminder` ist eigenes Java. **Abweichungen:** Die Zeit
  wird als Zeitstempel in der Mod-Einstellung gemerkt und gilt für alle Profile (die Mod kennt das Profil nicht; die Zeile mit der Restzeit richtet den Stand wieder), dazu ein Ton mit der
  Alarmlautstärke, ein Testknopf und ein Knopf zum Vergessen. Nicht übernommen: die Anzeige mit dem Würfel-Symbol („Ubik's Cube GUI“, „Only Show When Ready“) und „Ubik's Cube Quick Close“. Von Haus aus aus.
- **Misc > Hotbar cooldowns** (`HotbarCooldown`, `HotbarCooldownHud`): SkyHanni „Item Ability Cooldown" (`ItemAbilityCooldown`, `ItemAbility`, gelesen am 10.12.2026). Übernommen ist die Idee: Auf dem Platz der
  Schnellzugriffsleiste steht, wie lange die Fähigkeit des Items noch nicht wieder geht; unter etwa zwei Sekunden mit einer Stelle nach dem Punkt; die Zahl wird kurz vor Ende rot; wer die Fähigkeit
  nutzt, wird an der Aktionsleiste „-24 Mana (Name)" erkannt. Kein Code übernommen: `HotbarCooldown` ist eigenes Java. **Abweichungen:** Keine Tabelle mit Klängen und festen Zeiten je Item; die Zeit steht in
  der Beschreibung des Items („Cooldown: 10s", je Fähigkeit), der Name der Fähigkeit in der Aktionsleiste - das gilt für jedes Item mit Mana-Kosten, auch neue, und für zwei Fähigkeiten eines Items.
  Dafür: keine Fähigkeit ohne Mana-Kosten, keine Verkürzung durch die Klasse Mage im Dungeon. Nicht übernommen: die Färbung des Platzes, das „R" für bereit, die Sonderfälle (Ragnarock, Wither-Schriftrollen).
  Von Haus aus aus.

---

### IQ (Apache-2.0, PeHenrii und DarkJota, `iqaddons/IQ`)

Aus IQ, einer Kuudra-Mod für Hypixel SkyBlock, kommen die Funktionen im Reiter **IQ**. Sie sind in Java nachgebaut; die Regeln, Zahlen und der
Wortlaut stammen aus IQs Quelltext (Zweig `ver/26.1.x`), und was anders ist, steht dabei. Die Entwickler sind PeHenrii (Lead) und DarkJota.

**Zur Lizenz:** IQ ist nicht eindeutig ausgezeichnet. Die Datei `LICENSE` im Repository und die in IQs Jar mitgelieferte `LICENSE_IQ` sind der
Text der **Apache License 2.0**, und GitHub erkennt sie so; `fabric.mod.json` und das README nennen dagegen "MIT". Befolgt wird die strengere, die Apache
License 2.0 - was sie verlangt, erfüllt auch die MIT-Bedingung. Verlangt (Abschnitt 4): den Lizenztext mitzugeben (unten, und diese Datei liegt im
Jar), geänderte Dateien als geändert zu kennzeichnen (alle Dateien unten sind neu geschrieben und tragen den Hinweis auf IQ im Kopf), die Hinweise
des Originals zu behalten (die Quelltextdateien tragen keinen Urheberhinweis; die Entwickler stehen hier und im Kopf jeder Datei) und eine
NOTICE-Datei zu übernehmen, falls es eine gibt (im IQ-Repository gibt es keine). Die Namen "IQ", PeHenrii und DarkJota stehen nur als
Herkunftsangabe da (Abschnitt 6).

- **Fire Veil Overlay** (`FireVeilOverlayFeature`, `FireVeilOverlayManager`, `FireVeilOverlayWidget`, `PhaseTwoConfig.FireVeilOverlayConfig`,
  `WorldRenderUtils.drawThickCircleOutline` und `drawCircleWireframeWall`) — Version 1.18.5. Nach einem Rechtsklick mit dem Fire Veil Wand (Item
  `FIRE_VEIL_WAND`, Rückfall: der Name enthält "fire veil") zeichnet die Mod fünf Sekunden lang den Wirkungskreis um die Spielerfigur: ein dicker
  Ring (Radius 3,5 Blöcke, Dicke 0,08, 60 Segmente) oder eine Wand (drei Ringe auf Boden, halber und voller Höhe von einem Block, dazu senkrechte
  Striche), neun Sekunden lang werden die Flammen des Spiels ausgeblendet, ein Kasten zählt die Zeit herunter ("Fire Veil: 4.83s", Farbstufen
  grün, gelb, orange, rot; danach zwei Sekunden "READY"), und beim Wiederwerfen kommt ein Ton (Notenblock-Pling, Lautstärke 2, Tonhöhe 1,6).
  Einstellungen wie bei IQ: Render (Default / Wall / Circle, Standard Circle), Farbe (Standard orange, 255/170/0), Deckkraft (IQ: 200 von 255), durch
  Wände, Countdown, Ton. Nachgebaut als `FireVeil`, `FireVeilRenderer`, `FireVeilHud` und die Klappe "Fire Veil Overlay" im Reiter IQ.
  Anders: Der Hauptschalter steht standardmäßig **aus** (bei IQ an); die Deckkraft ist ein eigener Regler in Prozent (Standard 78), weil der
  Farbwähler hier keine Deckkraft kennt; gezeichnet wird mit Minecrafts Gizmos statt mit IQs eigenen Zeichenschichten; der Wurf kommt aus dem
  Rechtsklick-Ereignis von Fabric; ausgeblendet werden die Flammen, die der Server schickt (das Partikel-Paket), nicht jede Flamme im Spiel - Fackeln und
  Feuer in der Welt bleiben; der Kasten ist ein Kasten des HUD-Editors (`/shoki hud`) mit Lage, Größe und Deckkraft.

Der Lizenztext von IQ (Quelle: `LICENSE` im IQ-Repository, gleichlautend mit `LICENSE_IQ` in IQs Jar; die Vorlage am Ende ist von der Lizenz selbst
und nicht ausgefüllt, ein eigener Urheberhinweis steht dort nicht):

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

## Nur nachgeschlagen — kein Code

Diese Mods stehen hier, weil gegen sie geprüft wurde, nicht weil etwas von ihnen
drinsteckt.

- **SkyHanni** (LGPL-2.1, `SkyHanniStudios/SkyHanni`) — die Schadenszahl über einem getroffenen Mob (`HideDamageSplash`,
  `DamageIndicatorManager.isDamageSplash`, `damagePattern`), Version 1.18.9: ein Rüstungsständer mit Namen, höchstens 300 Ticks alt, dessen Name ohne
  Kommas nur aus einer Zahl mit ein paar Zeichen davor und dahinter besteht (✧ ✯ ⚔ + ❤ ♞ ☄ ✷ ﬗ). Das ist eine Beobachtung darüber, wie Hypixel diese Namen
  schickt, und kein Code: Das Muster ist hier selbst hingeschrieben (`FrozenBlaze.hidesDamage`), nur die Zeichen sind dieselben. Anders: SkyHanni blendet die
  Zahlen immer aus, wenn man es einschaltet; hier nur, solange man das ganze Frozen-Blaze-Set trägt (Fishing > Frozen Blaze > Hide damage numbers).
  *Korrektur:* An dieser Stelle stand bisher "AGPL-3.0". Die `LICENSE` im Repository ist die GNU Lesser General Public License v2.1 (am 24.10.2026 gelesen).
- **SkyHanni** (LGPL-2.1) — das Vorgehen, ein Pet zu erkennen (Version 1.19.5, `PetStorageApi`, `CurrentPetApi`): Das
  Pet-Item im Menü trägt `petInfo` mit Kennung, Erfahrung, Item und Skin; die Autopet-Zeile nennt das Item im
  Mauszeiger-Text ("Held Item: ..."); gleich nach einem Wechsel gilt die Tab-Liste fünf Sekunden lang weniger als Chat und Menü,
  weil sie hinterherhinkt; eine Zuordnung zählt nur, wenn genau ein gemerktes Pet passt (Name, Seltenheit, Skin, Item).
  Hier ist es eigener Code (`PetIdentity`, `PetState`): der Schlüssel besteht aus Name, Skin-Zeichen und Item, weil Tab-Liste,
  Chatzeile und Menü diese drei alle nennen, die Kennung aber nur das Menü. Die Kennung wird erst ins Protokoll geschrieben (`shokimod-pet.log`).
- **SkyHanni** (LGPL-2.1) — dagegen gegengeprüft wurden: die Sky-Mall-Platzierung, die
  Mengen in der Hunting Box, das Whale-Bait-Rezept und die vier Helme, an denen eine
  gefrorene Leiche zu erkennen ist (`LAPIS_ARMOR_HELMET`, `ARMOR_OF_YOG_HELMET`,
  `MINERAL_HELMET`, `VANGUARD_HELMET` — Lapis, Umber, Tungsten, Vanguard) sowie die
  Farben, an denen eine Edelstein-Ader zu erkennen ist (gefärbtes Glas bzw. Glasscheibe:
  rot = Ruby, lila = Amethyst, hellblau = Sapphire, blau = Aquamarine, braun = Citrine,
  grün = Peridot, lime = Jade, magenta = Jasper, weiß = Opal, schwarz = Onyx, gelb =
  Topaz, orange = Amber — nachgesehen in `OreBlock`). Aus `CorpseType` stammt zusätzlich,
  welcher Schlüssel zu welcher Leiche gehört: Tungsten und Umber je ihren, Vanguard den
  `SKELETON_KEY`, Lapis keinen — und die Farbe je Sorte (Lapis blau, Tungsten grau, Umber
  gold, Vanguard weiß). Das sind Tatsachen über Hypixel; Scanner und Marker hier sind
  eigener Code. Dagegen gehalten wurde außerdem das **Aussehen** seiner Wegweiser: Die
  Führungslinie beginnt zwei Blöcke vor der Kamera — am Fadenkreuz, nicht an den Füßen —
  und das Ziel wird gefüllt statt nur umrissen, mit einer Deckkraft, die mit der
  Entfernung wächst (`WorldRenderUtils.drawLineToCrosshair`, `drawWaypointFilled`).
  Abgelesen, nicht übernommen: Die Umsetzung hier nutzt die Gizmos der Spielversion,
  und die Steigung der Deckkraft ist flacher, weil eine Ader mehr als einen Block füllt.
  Die AGPL wäre mit der LGPL **nicht** vereinbar, deshalb ist hier bewusst nie Code
  übernommen worden, nur Tatsachen abgelesen. Auch der eigene Slayer-Boss ist so entstanden:
  Aus `Mob`, `MobFilter` und `MobUtils` stammt, dass Hypixel den Mob und seine Namensschilder
  nacheinander anlegt und der Besitzer in der Zeile „Spawned by: <Name>“ steht, zwei Kennungen
  hinter dem ersten Namensschild. Hier wird bis sechs Kennungen zurück gesucht, weil nicht geprüft
  ist, ob es immer genau zwei sind, und dazu in der Nähe; gewählt wird nach Art, Kennung, Sichtbarkeit
  und Nähe. Kein Code übernommen. Dazu stammt aus
  `SlayerApi` die Zeile „Slay the boss!“ in der Seitenleiste als Zeichen, dass der eigene Boss da
  ist; sie entscheidet hier auch, wem ein Boss gehört, der keine Zeile „Spawned by“ trägt (so auf
  Bildern von Hypixel gesehen). Dass aus NPC-Spielern gebaute Mobs (keine Kennung der Version 4)
  zählen, stammt aus `MobFilter.isSkyBlockMob`. Partikel nutzt SkyHanni dafür nicht, nur um die Spawn-Effekte auszublenden
  (`HideSlayerSpawnParticles`); hier gilt allein die Seitenleiste. Die Namen der Slayer-Minibosse
  (`SlayerMiniBossType`) stammen ebenfalls von dort und stimmen mit denen in Skyblockers
  `SlayerType` überein; Erkennung und Umriss sind eigener Code. SkyHanni zeichnet außerdem eine Linie
  zum Miniboss (`SlayerMiniBossFeatures`); die Idee ist dieselbe, die Umsetzung (nur die nächste Linie
  je Art, über die Linien der Mob-Markierung) ist eigen. Dass ein als unsichtbar gekennzeichneter Mob
  trotzdem der Boss sein kann, stammt aus `Mob.isInvisible` (Zombies gelten dort immer als sichtbar,
  und angelegt wird der Mob ohnehin ohne diese Prüfung); Skyblocker (`BossFight`) sucht den Boss nach
  Art (Zombie, Spinne, Wolf, Enderman, Blaze) und ohne Sichtbarkeitsprüfung. Beides nur abgelesen;
  die Zuordnung der Schilder zu einer Art (`SlayerMobKind`) und die Bewertung sind eigener Code.
- **Feesh** (Apache-2.0, `Sleepy-Panda/Feesh`) — dort wird ein Pet, das die Höchststufe
  erreicht, in den Tracker gelegt: Die Zeile "Your … leveled up to level 100!" wird
  gelesen, und nur 100 und 200 zählen. Auch die Schreibweise der Kennung ist von dort
  übernommen (`FLYING_FISH;4+100`) — zwei Mods, die dieselbe Ware gleich benennen,
  ersparen dem nächsten Leser eine Übersetzung. Der Preis kommt hier aus der eigenen
  Auktions-Auswertung, nicht aus einer fremden Schnittstelle.
- **Feesh** (Apache-2.0, `Sleepy-Panda/Feesh`) — die Einblendung, wenn ein Pet seine
  Höchststufe erreicht (`features/alerts/PetLevelUpAlert.kt`): ein Titel „X is maxed"
  mit der Stufe darunter, ein Ton, und wahlweise eine Zeile dazu, was das Hochziehen
  wert war. Nachgebaut, nicht übernommen — und mit einem Unterschied: Feesh meldet bei
  Stufe 100 und 200 gleichermaßen, hier zählt die Höchststufe des jeweiligen Pets. Ein
  Golden Dragon auf 100 ist nicht fertig, sondern halb fertig, und „is maxed" wäre dort
  falsch. Die beiden Preise kommen aus der eigenen Auktions-Auswertung statt aus zwei
  Einzelabfragen.
- **Feesh** (Apache-2.0, `Sleepy-Panda/Feesh`) — die Form der Pet-Beutezeile
  (`events/publishers/RareDropsPublisher.kt`): "PET DROP!", davor optional die Seltenheit als
  Wort. Abgelesen als Zeilenformat, die Umsetzung (Kennung `NAME;Stufe`, Rettung aus dem Chat)
  ist eigen.
- **Feesh** (Apache-2.0, `Sleepy-Panda/Feesh`) — der Alarm bei seltenen Meeresbewohnern
  (`features/alerts/RareCatchAlert.kt` und `constants/SeaCreatures.kt`). Hier ist zum
  ersten Mal nicht nur die Idee übernommen, sondern **Daten**: die Tabelle der neunzig
  Meeresbewohner mit dem Satz, mit dem Hypixel jeden Fang meldet, dazu Seltenheit und
  die Angabe, welche als selten gelten (26 von 90). Diese Sammlung *ist* die Arbeit —
  ohne sie erkennt eine Mod gar nichts, und sie Zeile für Zeile neu abzuschreiben
  brächte niemandem etwas. Übernommen sind außerdem die Muster, mit denen Feesh und
  SkyHanni ihre Funde in den Gruppenchat schreiben, damit der Alarm auch dann greift,
  wenn die anderen in der Gruppe eine andere Mod benutzen. Die Einblendung selbst ist
  die dieser Mod: dasselbe Banner, derselbe Ton und dieselbe Lautstärkeregel wie bei
  einem seltenen Fund.
- **Feesh** (Apache-2.0, `Sleepy-Panda/Feesh`) — dort steht auch, dass George für einen
  Baby Yeti eine Million zahlt (`npcPrice = 1_000_000.0`). Nachgebaut ist das anders:
  Feesh trägt die Zahl je Fund von Hand ein und nimmt sie nur, wenn Basar und Auktionshaus
  nichts hergeben; hier kommt die ganze Liste aus dem NEU-Repo und gilt als Untergrenze,
  nicht als Rückfall — steht im Auktionshaus weniger, zählt trotzdem George.
- **Feesh** (Apache-2.0, `Sleepy-Panda/Feesh`) — dort wurde nachgesehen, woher ein
  Essence-Zugang überhaupt zu erfahren ist. Feesh liest ihn für Ice Essence aus der
  Action Bar (`+100 Ice Essence`) und behilft sich gegen das Segment, das mehrere
  Sekunden stehen bleibt, mit der zuletzt gesehenen Zahl. Dass Hypixel den Zugang dort
  ankündigt, ist eine Tatsache über Hypixel; der Umgang mit dem Dauer-Segment ist
  derselbe Gedanke, hier je Sorte statt für eine. Der Stand aus dem Essence-Widget der
  Tab-Liste hat hier Vorrang, weil er nichts verlieren kann — Feesh liest ihn nicht.
- **Feesh** (Apache-2.0, `Sleepy-Panda/Feesh`) — die Zeilen zu Deployables
  (`features/overlays/DeployablesTimer.kt`): „Your flare disappeared because you were too far
  away!" und „Your previous … was removed!". Das sind Texte von Hypixel, kein Code. Die Meldung,
  wenn ein Deployable abläuft (`DeployableReminder`), liest daneben „Your … despawned." Die
  Warnung davor (`DeployableCountdown`, seit 1.15.19) geht den Weg, den SkyHanni (`Deployable.kt`),
  Riccio's Fishing Utils und SkyCubed gehen: die Restzeit aus dem Namen des Rüstungsständers über
  dem Deployable, „Umberella 298s". Sie gilt deshalb für jedes Deployable in Reichweite, auch ein
  fremdes — der Ständer sagt nicht, wem es gehört.
- **Feesh** (Apache-2.0, `Sleepy-Panda/Feesh`) — die HP-Anzeige der Meeresbewohner
  (`features/overlays/SeaCreatureHpTracker.kt`, Fassung 1.13.0, und das Lesen der Namensschilder in
  `utils/EntityUtils.kt`): die Namensschilder der Rüstungsständer im Umkreis von 30 Blöcken, der
  Reindrake auch weiter weg, die Zeilen nach niedrigsten Lebenspunkten, die Liste der Bewohner mit
  der Voreinstellung (achtundzwanzig), die Immune-Anzeige für die ersten fünf Sekunden und Nessies
  Flucht, der Ton beim Neuzugang (nicht beim Wiederkehren des Reindrake). Nachgebaut, nicht
  übernommen — und mit vier Unterschieden: Die Symbole links vom Namen und das Herz rechts fehlen,
  die Reihenfolge lässt sich auch nach Seltenheit wählen, die Namen stehen in der Farbe ihrer
  Seltenheit (abschaltbar; die Farben der Lebenspunkte bleiben die des Namensschilds), und die Auswahl
  der Bewohner steht im selben Fenster wie die des Alarms (`/shoki seacreatures`, Spalte HP) statt in
  einer eigenen Liste.
- **Feesh** (Apache-2.0, `Sleepy-Panda/Feesh`) — der Banner bei seltenen Fängen
  (`utils/CommonUtils.kt` `showTitle`, `constants/SeaCreatures.kt` `getTitle`): Feesh zeigt den Fang als
  Titel des Spiels — der Name fett in der Farbe der Seltenheit, bei einem Double Hook ein rotes „X2",
  bei einem Mythic ein flackerndes goldenes „x" davor und dahinter, darunter der Name des Fängers; zwei
  Sekunden stehen, eine halbe Sekunde ausblenden. Die Voreinstellung „Feesh" (Hintergrund „Like the game's
  title") zeichnet es mit demselben Aufruf wie das Spiel selbst und stimmt Pixel für Pixel mit dessen
  Titel überein. Übernommen ist die Gestalt und der Aufbau der Zeilen, kein Code.
- **Feesh** (Apache-2.0, `Sleepy-Panda/Feesh`) — die Markierung der Bücher, die man loswerden will
  (`features/items/background/TrashBooksHighlighter.kt`, `BackgroundHighlighterManager.kt`,
  `ItemUtils.getEnchantedBookName`): Ein Slot mit einem „Enchanted Book" bekommt einen roten Untergrund
  (`0x90FF0000`), den Namen des Buches liest Feesh aus der ersten Beschreibungszeile ohne „Combinable in
  Anvil", gezeichnet wird in `extractSlot` vor dem Aufruf, der das Stück zeichnet (`SlotBackgroundMixin`).
  Nachgebaut — mit vier Unterschieden: Die Bücher stehen in einem Fenster (die bisher im Inventar gesehenen
  und ein Feld für einen neuen Namen) statt in einem Textfeld mit Komma, und jedes hat drei Zustände —
  neutral, rot, grün —, wobei ein neu gefundenes immer neutral beginnt (Feesh hat nur Rot und „Corruption I"
  von Haus aus); gemerkt wird nur, was im eigenen Inventar liegt, und gefärbt wird nur dort, nicht in jedem
  Fenster.
- **Feesh** (Apache-2.0, `Sleepy-Panda/Feesh`) — die beiden Stummschaltungen
  (`features/sounds/MuteJadeDragonSound.kt`, `MuteReindrakeGifts.kt`, `mixin/SoundEngineMixin.java`):
  Der Mixin in `SoundEngine.play` verschluckt alle Töne `entity.ender_dragon.*` im Moonglade Marsh in den
  Zonen „Dragon's Lair" und „Murkwater Depths" und den Ton `item.totem.use` mit der Lautstärke 0,5 in Jerry's
  Workshop. Nachgebaut — mit drei Unterschieden: Der Mixin meldet „nicht gestartet" statt nichts
  zurückzugeben, die Zone wird einmal in der Sekunde aus der Seitenleiste gelesen statt bei jedem Ton, und
  beide Schalter stehen unter Fishing > Mute.
- **Feesh** (Apache-2.0, `Sleepy-Panda/Feesh`) — die Warnung vor dem Ertrinken
  (`features/alerts/OutOfAirAlert.kt`): Einmal in der Sekunde die Luft des Spielers im Verhältnis zum vollen
  Vorrat, bei 15 Prozent oder weniger eine Meldung — Titel „Out of air soon!", Chatzeile „You are almost out of
  air!" und der Ertrink-Ton —, nur im Moonglade Marsh und im Torrhus Canyon, einmal, bis die Luft wieder über
  der Schwelle war. Nachgebaut — mit einem Unterschied: Banner, Chatzeile und Ton lassen sich einzeln
  abschalten, der Ton lässt sich durch eine eigene Datei ersetzen, und der Banner nimmt ein Design (Voreinstellung
  „Feesh", das den Titel des Spiels nachzeichnet).
- **Feesh** (Apache-2.0, `Sleepy-Panda/Feesh`) — der Vorschlag, einen gefundenen Hotspot zu teilen
  (`features/chat/HotspotFoundMessage.kt`, `utils/HotspotUtils.kt`): Alle zehn Ticks der nächste Rüstungsständer
  namens „HOTSPOT" in zehn Blöcken (mit einer Angel in der Hotbar, in einer der acht Welten mit Hotspots), der
  Bonus vom Ständer knapp darunter (gleiches X und Z, bis ein Block tiefer, gleicher Neigungswinkel); jeder
  Hotspot einmal, gemerkt werden die letzten zwei. Im Chat „You found <Bonus> Hotspot." und darunter
  „[Share to PARTY chat] or [Share to ALL chat]"; ein Klick schickt „x: …, y: …, z: … | <Bonus> Hotspot at <Zone>"
  an `/pchat`, an `/achat` mit einer zufälligen Kennung dahinter. Nachgebaut — mit drei Unterschieden: Der
  Ton lässt sich einzeln abschalten, die Einstellungen haben einen Testknopf, dessen Zeile nicht anklickbar
  ist, und Feeshs Vergessen eines Hotspots, wenn sein Ständer in der Nähe verschwindet, entfällt (ein neuer
  Hotspot ist ein neuer Ständer mit neuer Kennung, gemerkt werden ohnehin nur die letzten zwei). Dazu Feeshs
  Taste „Share hotspot", die den nächsten Hotspot in zehn Blöcken ohne Chat an die Gruppe schickt (`sendMessageWithNearestHotspot`):
  übernommen nur für die Gruppe, ohne Angel-Pflicht, mit einer Hinweiszeile, wenn keiner in Reichweite ist. Nicht
  übernommen: Feeshs Taste für alle und das selbsttätige Teilen.
- **Odin** — die Ping-Anzeige wurde gegen seine gehalten, um den eigenen Messfehler zu
  finden.
- **Odin** (BSD-3-Clause, Odtheking, `OdinFabric`) — die eigene Figur in anderer Größe
  (`features/impl/render/PlayerSize.kt`, `AvatarRendererMixin`): kurz vor dem Körper das
  Matrix-Blatt skalieren, bei negativer Höhe um die doppelte Höhe nach oben schieben, damit
  die umgekippte Figur auf dem Boden bleibt, und der Wertebereich von −1 bis 3. Das ist
  der Handgriff, und er ist hier nachgebaut (`PlayerSize`, `PlayerSizeMixin`). **Nicht**
  übernommen ist, was Odin daneben vom Entwickler-Server holt (feste Größen und Namen für
  einzelne Spieler). Anders ist auch das Erkennen der eigenen Figur: Odin merkt sich das
  Spielerprofil im Render-Zustand über einen Fabric-Schlüssel, hier genügt die
  Entitätsnummer. Der Mixin zielt auf `AvatarRenderer.scale(AvatarRenderState, PoseStack)`,
  das in 26.1, 26.2 und 26.3 dieselbe Signatur hat.

- **Skyblocker** (LGPL-3.0-or-later, `SkyblockerMod/Skyblocker`) — die Zeilen des Forge-Widgets in der Tab-Liste
  (`skyblock/tabhud/widget/ForgeWidget.java`, am 06.11.2026 gelesen): "Forges:" als Überschrift, darunter je Platz
  `<Nr>) LOCKED`, `<Nr>) EMPTY` oder `<Nr>) <Gegenstand>: <Zeit>`, mit "Ready!" statt der Zeit; sieben Plätze, Platz 3 bis 7
  gesperrt bis Heart of the Mountain 3 bis 7. Das ist eine Beobachtung darüber, wie Hypixel die Zeilen schickt, und kein
  Code: Das Lesen (`ForgeTab`), das Merken des Endes (`ForgeTracker`) und der Kasten (`ForgeHud`) sind eigen. Anders als
  Skyblockers Widget, das nur zeigt, was gerade in der Liste steht, merkt sich die Mod das Ende und zeigt es auf jeder Map.
  Auf Hypixel selbst ist das Format hier noch nicht gesehen (`ForgeTracker` schreibt unverstandene Zeilen ins Log).

- **Skyblocker** (LGPL-3.0-or-later, `SkyblockerMod/Skyblocker`) — der Corpse-Profit-Tracker (Mining > Corpse tracker, seit 2.7.4, am
  28.11.2026 gelesen: `skyblock/dwarven/profittrackers/corpse/CorpseProfitTracker.java`, `CorpseLoot.java`, `CorpseList.java`,
  `RewardList.java`, `skyblock/dwarven/CorpseType.java`; der Befehl `/skyblocker rewardTrackers corpse list`). Von dort stammt die
  Idee und die Rechnung: Eine Leiche ist ihre Beute aus dem Chat-Block "UMBER CORPSE LOOT!" ... Strichzeile, abzüglich des
  Schlüssels ihrer Sorte (Lapis keinen, Umber den Umber Key, Tungsten den Tungsten Key, Vanguard den Skeleton Key); danach eine
  Chatzeile mit dem Gewinn (grün oder rot, mit Zeigen-Text und Klick auf die Liste); eine Liste mit allen Waren und Mengen, der Zahl
  der Leichen je Sorte, der verbrauchten Schlüssel und dem Gesamtgewinn. Ware ohne Preis (Glacite Powder, Kristalle) zählt dort
  wie hier null. Die Umsetzung ist eigene Arbeit (`CorpseReader`, `CorpseLedger`, `CorpseTracker`): kein Code übernommen. Anders als
  dort liegt der Stand als Zahlen in der Einstellungsdatei (je Sorte, je Ware, die letzten zehn Leichen) statt jeder Leiche einzeln
  mit Datum, die Preise gelten beim Fund, die Liste steht in einem Fenster mit vier Reitern (All, Vanguard, Lapis, Tungsten / Umber; `/shoki corpsetracker`, `CorpseTrackerScreen`, `CorpseView`) und im Chat
  (`/shoki corpsetracker list`), die Rettung des
  Schlüssels durch den Resourceful-Perk wird berücksichtigt (die Chatzeile wartet 1,5 s darauf), und gelesen wird mit denselben Regeln
  wie beim Profit Tracker (`RareLootParser`).

- **Skyblocker** (LGPL-3.0-or-later, `SkyblockerMod/Skyblocker`) — die Crystal-Hollows-Karte (Mining > Map, seit 2.8.11, am 30.11.2026 am Klon gelesen, Stand 23.11.:
  `skyblock/dwarven/CrystalsLocationsManager.java`, `CrystalsHudWidget.java`, `MiningLocationLabel.java` mit `CrystalHollowsLocationsCategory`). Von dort stammen die Idee, die
  13 Ortstypen mit ihren Namen und Farben (Jungle Temple, Mines of Divan, Goblin Queen's Den, Lost Precursor City, Khazad-dûm, Fairy Grotto, Dragon's Lair, Corleone, King Yolkar,
  Odawa, Key Guardian, Xalx, Unknown; Purple und Orange aus `DyeColor#getTextColor`), die Zeilen, die einen Ort belegen (die Zeile eines NPCs oder die Kristall-Meldung), die Regeln
  (die Zone in der Seitenleiste ist ein Fund und eine Chatzeile setzt ihn auf die eigene Stelle; ein gemerkter Ort wird nicht verschoben; ein "Unknown" nahe einem benannten Ort
  fällt weg; die Welt reicht von 202 bis 823 in X und Z und von 31 bis 188 in Y), die Karte mit Punkten je Ort (kleine Orte halb so groß) und dem Pfeil des Spielers, die Namen mit
  der Entfernung in der Welt und die Zeile "Mark (x y z) as: [Ort] ..." mit einem Knopf je Ort für Koordinaten aus dem Chat. Die Umsetzung ist eigenes Java (`CrystalPlaces`,
  `CrystalMap`, `CrystalMapPanel`): kein Code übernommen. Anders als dort geht nichts an einen Server - Skyblocker gleicht die Orte einer Lobby über einen WebSocket mit anderen Nutzern
  ab, der nur mit seiner Anmeldung erreichbar ist und hier nicht benutzt wird; die Orte kommen aus eigenen Funden, aus dem Chat und aus dem, was man selbst eingibt. Es gibt kein Bild
  der Welt unter der Karte: Die fünf Gebiete (Jungle, Mithril Deposits, Goblin Holdout, Precursor Remnants, Nucleus; seit 2.9.5, `CrystalAreas`) sind selbst gezeichnete Flächen und
  ein Kreis. Aus Skyblockers Kartenbild (`crystals_map.png`) sind nur gemessene Werte übernommen - die Farben der fünf Gebiete, die Mitte der Teilung (512) und der Halbmesser
  des Kreises (58,5 Blöcke) -, das Bild selbst nicht; die Namen stehen klein in den Vierteln, hell oder dunkel je nach Grund. Die Orte werden mit Befehlen (`/shoki chwaypoint`) statt `/skyblocker crystalWaypoints` gesetzt, Namen im Chat werden als ganze
  Wörter erkannt (Skyblocker nimmt jedes Wort eines Namens, auch "of"), und die Koordinaten werden auch in der Form "x: 500, y: 70, z: 400" gelesen. Mit `/shoki sharechwaypoints`
  gehen die gemerkten Orte als kurze Zeilen ("Jungle Temple: 500, 70, 400") in den Party-Chat, in einer Form, die Skyblocker liest.

- **SkyOcean** (Quelltext `.java`/`.kt` unter MIT, "SkyOcean License v1", `meowdding/SkyOcean`) und die Bibliothek
  **SkyblockAPI** (MIT, `SkyblockAPI/SkyblockAPI`) — das Forge-Fenster als Quelle der Zeit (seit 2.7.3, am 28.11.2026
  gelesen: SkyOceans `features/mining/ForgeReminder.kt` und `CooldownHelper.kt`, SkyblockAPIs
  `api/profile/items/forge/ForgeAPI.kt`, `ForgeSlot.kt`, `api/data/stored/ForgeStorage.kt`). Von dort stammen die Regeln: Das
  Fenster heißt "The Forge"; die sieben Plätze liegen auf den Plätzen 10 bis 16 des Fensters; ein belegter Platz trägt den
  geschmiedeten Gegenstand (mit SkyBlock-Kennung), und seine Beschreibung enthält die Zeile `Time Remaining: <Dauer>`; das Ende
  wird als "jetzt + Restzeit" gespeichert und in Echtzeit verglichen; ein Platz ohne Gegenstand im Fenster gilt als abgeholt.
  Die Umsetzung ist eigene Arbeit (Java, `ForgeWindowParser`, `ForgeWindow`, `ForgeTracker.processWindow`): kein Code
  übernommen. Anders als dort bleibt das Ende, das das Fenster auf die Sekunde festgelegt hat, von der Tab-Liste unberührt
  (sie rundet auf und springt beim Farmen), Ghost-Kills werden nicht mitgerechnet, und der Tab füllt nur, was das Fenster nicht
  sagt. Die Dauer "Time Remaining: 2h 20m 24s" steht auch im eigenen Mitschnitt vom 09.11.2026.

## Daten von außen

- **Spawn-Runde in den Glacite Tunnels** — die 25 Punkte in
  `assets/shokimod/routes/glacite-spawn.json` stammen nicht aus dieser Mod: Sie wurden im
  Spiel abgelaufen und aufgeschrieben und für ShokiMod beigesteuert. Eigene Runden legt man
  als `.json` in `config/shokimod/routes`; die Mod nimmt die, in deren Nähe man steht.


Keine Mod-Funktionen, sondern Zahlen, die die Mod holt:

- **[NotEnoughUpdates-REPO](https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO)**
  (MIT) — Pet-Stufen, Item-Namen und -Bilder, Handwerks- und Forge-Rezepte. Dazu
  `constants/george.json` — was George für ein Pet zahlt, je Pet und Seltenheit. Diese
  Datei stammt laut ihrem eigenen Kopf aus dem [Hypixel-SkyBlock-Wiki](https://hypixelskyblock.minecraft.wiki/w/George/Prices)
  und steht unter CC BY-NC-SA 3.0; sie wird zur Laufzeit geholt und liegt im
  Config-Ordner, statt mitgeliefert zu werden.
- **[SkyShards](https://github.com/Campionnn/SkyShards)** (MIT, Campionnn) — die
  Fusionsdaten für `/shoki shardprofit`.
- **Hypixel API** — Bazaar, Auktionen, Item-Liste.
- **hysky.de** — Auktions-Tiefstpreise.

---

## Ohne Vorbild in einer anderen Mod

Das hier hat keinen Ursprung in einer fremden Mod — Idee, Aufbau und Umsetzung sind
in diesem Projekt entstanden.

**Marktdaten und Gewinn**
- Fusions-Gewinn (`/shoki shardprofit`) samt Bestand aus der geöffneten Hunting Box
- Handwerks- und Forge-Gewinn (`/shoki craftprofit`) mit Forge-Zeit und Coins/h
- Pet-Gewinn (`/shoki petprofit`)
- Der Live-Bazaar mit gzip und 15-Sekunden-Takt
- Die GitHub-Action, die alle zehn Minuten die Listen vorrechnet

**Banner**
- Das ganze Banner-Modell: ein Design statt zwanzig fester Stile
- Die Sandbox mit vier Karteikarten, sechs Umrissen und den vier Schriftschnitten
- Die Kisten-Animation
- Banner teilen und einlesen als Code über die Zwischenablage

**Anzeigen**
- Mining-HUD: Aufträge, Spitzhacken-Fähigkeit mit Abklingzeit, Sky-Mall-Buff
- Performance-HUD mit selbst gemessenem Ping über ein eigenes Ping-Paket
- Pet-HUD mit Overflow-Stufen und der Chat-Meldung beim Aufstieg
- Collection-Tracker
- Contest-HUD mit eigener Uhr
- Nearby-Übersicht der Mobs in der Nähe

**Gilde**
- Die Gilden-Events im Spiel und der ShokiTeufelBot dahinter — eigenes Projekt

**Sonstiges**
- Eigene Audiodateien für jeden Alarm (`CustomSoundPlayer`)
- HUD-Editor und die MoulConfig-Oberfläche
- Shiny-Alarm mit Party-Ruf
- Hideyho-Finder

### Eigene Erweiterungen an übernommenen Funktionen

Der Kern kam von woanders, das hier nicht:

- **Rare Loot:** vier Stufen statt Skysofts einer, jede mit eigener Reaktion und
  eigenem Banner; die Beutebündel aus dem Crystal Nucleus und aus den Leichen der
  Gletscherschächte; der eigene Dye-Alarm.
- **Chat-Regeln:** eigene Audiodateien, die Skyblocker nicht abspielen kann; umgesetzt
  mit Vanilla-APIs statt Skyblockers Innereien.
- **Hunting-Tracker:** der Bestand aus der Hunting Box und die Verbindung zum
  Fusions-Gewinn.
