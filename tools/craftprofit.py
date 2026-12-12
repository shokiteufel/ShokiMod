"""Stores the crafting recipes the mod calculates profit from.

Runs as a GitHub Action. It fetches the NotEnoughUpdates repository - around
nine megabytes compressed, eight thousand item files, a good three thousand of
them with a recipe. That does not belong on a player's machine; what comes out is
one file the mod fetches in one go.

Prices are deliberately not included. The mod already has both sources it needs
for that - the bazaar and the lowest auction prices - and both are fresher there
than anything that could be produced here every few minutes. Recipes only change
when Hypixel changes something.

Two forms occur. The older one stores a single recipe under "recipe", the newer
one a list under "recipes" - with type, yield and sometimes a different result.
Both are read.

The ingredients in turn come in two shapes. At the crafting table they are the
nine slots A1 to C3; in the Forge a plain list under "inputs", because there is
no grid there, only a hopper. Anyone who reads only the slots sees not a single
Forge recipe - and that was exactly the case until now.

The Forge also counts in decimals: "GLOSSY_GEMSTONE:32.0". Bluntly turning that
into an integer raises an error and falls back to one - thirty-two Gemstones
would have become one, and the calculation would have claimed a profit that does
not exist.

Forge recipes come with their duration, in seconds. Without it a profit says
nothing: ten million in thirty seconds and ten million in fifty hours are not the
same business.

The nine slots of a recipe are summed up: five times "STRING:32" in different
slots is 160 String once. That saves space and is the number that counts anyway.

    python craftprofit.py [target.json]
"""
from __future__ import annotations

import hashlib
import io
import json
import os
import re
import sys
import tarfile
import tempfile
import urllib.error
import urllib.request
from collections import defaultdict
from datetime import datetime, timezone
from pathlib import Path

REPO = ("https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO"
        "/archive/refs/heads/master.tar.gz")
KOPF = {"User-Agent": "ShokiMod-craftprofit (+https://github.com/shokiteufel/ShokiMod)"}
SLOTS = ["A1", "A2", "A3", "B1", "B2", "B3", "C1", "C2", "C3"]
# "RAW_FISH-1" - old Minecraft ID with damage value, "RAW_FISH:1" in the bazaar
VARIANTE = re.compile(r"^(?P<basis>.+)-(?P<nr>\d+)$")
# Recipes with more ingredient types than this do not fit a crafting grid and are
# mostly special forms that cannot be calculated
MAX_ZUTATEN = 9


def holen() -> Path:
    """Fetch and unpack the repository. Returns the folder with the items."""
    ziel = Path(tempfile.mkdtemp(prefix="neu-repo-"))
    anfrage = urllib.request.Request(REPO, headers=KOPF)
    with urllib.request.urlopen(anfrage, timeout=300) as antwort:
        daten = antwort.read()
    with tarfile.open(fileobj=io.BytesIO(daten), mode="r:gz") as tar:
        # Only the item files - everything else would be dead weight
        mitglieder = [m for m in tar.getmembers()
                      if "/items/" in m.name and m.name.endswith(".json")]
        tar.extractall(ziel, members=mitglieder, filter="data")
    for wurzel, ordner, _ in os.walk(ziel):
        if "items" in ordner:
            return Path(wurzel) / "items"
    raise SystemExit("The repository has no items folder")


def anzahl_aus(text: str) -> int:
    """Both "32" and "32.0" are thirty-two.

    The Forge writes decimals. int() raises on those, and the old fallback to
    one would have turned thirty-two Gemstones into one.
    """
    try:
        return int(float(text))
    except (TypeError, ValueError):
        return 1


def kennung_aus(text: str) -> str:
    """The bare ID from "STRING:32" or "RAW_FISH-1;3"."""
    kennung = text.split(":")[0].split(";")[0].strip()
    # The repository writes old Minecraft variants with a hyphen, the bazaar
    # with a colon: RAW_FISH-1 there is RAW_FISH:1 here, both Raw Salmon.
    # Without rewriting it, a quarter of all variants find no price - for
    # Whale Bait that was exactly the reason for "no price".
    # Cutting it off would be wrong: RAW_FISH is Raw Cod and costs something else
    m = VARIANTE.match(kennung)
    return m.group("basis") + ":" + m.group("nr") if m else kennung


def zutaten(feld: dict) -> dict:
    """Sum up the ingredients into "ID -> count".

    At the crafting table they are in nine slots, in the Forge in a list.
    """
    out = defaultdict(int)

    # The Forge: a list, because there is no grid there, only a hopper
    if isinstance(feld.get("inputs"), list):
        for eintrag in feld["inputs"]:
            if not isinstance(eintrag, str):
                continue
            text = eintrag.strip()
            if not text:
                continue
            kennung = kennung_aus(text)
            if not kennung:
                continue
            teile = text.split(":")
            menge = anzahl_aus(teile[1]) if len(teile) > 1 and teile[1] else 1
            if menge > 0:
                out[kennung] += menge
        return dict(out)

    for slot in SLOTS:
        wert = feld.get(slot)
        if not wert:
            continue
        text = str(wert).strip()
        if not text:
            continue
        # "STRING:32" - and some carry a variant after a semicolon
        teile = text.split(":")
        kennung = kennung_aus(text)
        if not kennung:
            continue
        anzahl = anzahl_aus(teile[1]) if len(teile) > 1 and teile[1] else 1
        if anzahl > 0:
            out[kennung] += anzahl
    return dict(out)


def lesen(ordner: Path) -> dict:
    """Collect all recipes, grouped by result."""
    rezepte = defaultdict(list)
    namen = {}
    for datei in sorted(os.listdir(ordner)):
        if not datei.endswith(".json"):
            continue
        try:
            d = json.load(io.open(ordner / datei, encoding="utf-8"))
        except (ValueError, OSError):
            continue
        eigen = d.get("internalname")
        if not eigen:
            continue
        # Align the variant spelling here too, otherwise the name is filed under
        # "RAW_FISH-1" while the ingredient is "RAW_FISH:1" - and the window would
        # show the bare ID instead of "Raw Salmon"
        m = VARIANTE.match(eigen)
        if m:
            eigen = m.group("basis") + ":" + m.group("nr")
        anzeige = d.get("displayname") or eigen
        # Minecraft's color codes have no business in a data file
        namen[eigen] = "".join(
            c for i, c in enumerate(anzeige)
            if c != "§" and (i == 0 or anzeige[i - 1] != "§")).strip()

        formen = []
        if isinstance(d.get("recipe"), dict):
            formen.append((d["recipe"], "crafting", 1, eigen, 0))
        for r in d.get("recipes") or []:
            if not isinstance(r, dict):
                continue
            formen.append((r, r.get("type") or "crafting",
                           anzahl_aus(r.get("count") or 1),
                           r.get("overrideOutputId") or eigen,
                           anzahl_aus(r.get("duration") or 0)))

        for feld, art, menge, ergebnis, dauer in formen:
            z = zutaten(feld)
            if not z or len(z) > MAX_ZUTATEN or menge <= 0:
                continue
            # A recipe that has itself as an ingredient leads nowhere
            if ergebnis in z:
                continue
            eintrag = {"a": art, "c": menge, "z": z}
            # Only where there is one: nineteen out of twenty recipes have no
            # duration, and a zero per entry would be needless weight in the file
            if dauer > 0:
                eintrag["d"] = dauer
            rezepte[ergebnis].append(eintrag)
    return rezepte, namen


def main() -> int:
    ziel = Path(sys.argv[1] if len(sys.argv) > 1 else "craftrecipes.json")
    ziel.parent.mkdir(parents=True, exist_ok=True)
    try:
        ordner = holen()
    except (urllib.error.URLError, tarfile.TarError, OSError) as e:
        print("Fetching the repository failed: %s" % e, file=sys.stderr)
        return 1

    rezepte, namen = lesen(ordner)
    anzahl = sum(len(v) for v in rezepte.values())
    if anzahl < 500:
        print("Only %d recipes - something is wrong" % anzahl, file=sys.stderr)
        return 1

    # Keep only names that actually occur: as a result or as an ingredient.
    # Eight thousand display names would triple the file size for nothing
    gebraucht = set(rezepte)
    for liste in rezepte.values():
        for r in liste:
            gebraucht.update(r["z"])
    namen = {k: v for k, v in namen.items() if k in gebraucht and v}

    roh = json.dumps(rezepte, separators=(",", ":"), sort_keys=True)
    kennung = hashlib.sha256(roh.encode("utf-8")).hexdigest()[:16]

    ziel.write_text(json.dumps({
        "aktualisiert": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "kennung": kennung,
        "rezepte_gesamt": anzahl,
        "quelle": "https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO",
        "namen": namen,
        "rezepte": rezepte,
    }, separators=(",", ":"), ensure_ascii=False), encoding="utf-8")

    print("%d recipes for %d results, %d names -> %s (%.1f MB, %s)"
          % (anzahl, len(rezepte), len(namen), ziel,
             ziel.stat().st_size / 1e6, kennung))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
