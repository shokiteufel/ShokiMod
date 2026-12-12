"""Searches the auction house for the pets that are most worth leveling up.

Runs not on the player's PC but as a GitHub Action: there the roughly forty pages of
the auction house are loaded and evaluated, and what comes out is a small file the mod
fetches in one go. That way the evaluation costs nobody computing time in game.

The calculation is per auction: what does this pet cost now, what does the same pet
cost at max level, and how much experience lies in between? The profit per experience
point says where the work pays off best.

    python petprofit.py [target.json]
"""
from __future__ import annotations

import json
import re
import sys
import urllib.error
import urllib.request
from collections import defaultdict
from datetime import datetime, timezone
from pathlib import Path

AUKTIONEN = "https://api.hypixel.net/v2/skyblock/auctions?page={page}"
PET_DATEN = "https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/constants/pets.json"
KOPF = {"User-Agent": "ShokiMod-petprofit (+https://github.com/shokiteufel/ShokiMod)"}

# "[Lvl 40] Rose Dragon Egg" - level and name are in the auction title
NAME_MUSTER = re.compile(r"^\[Lvl (?<lvl>\d+)\] (?<name>.+)$".replace("?<", "?P<"))
# From the description: "Farming Pet", "Combat Pet" - the pet's category
SPARTE = re.compile(r"§8(?P<sparte>[A-Za-z ]+) Pet")
FARBE = re.compile("§.")
# The categories the list can be filtered by. Whatever joke pets Hypixel has beyond
# these (GABAGOOL, for instance) fall under SONSTIGE - otherwise the selection would
# eventually have a button for a single pet.
SPARTEN = {"ALCHEMY", "COMBAT", "ENCHANTING", "FARMING", "FISHING", "FORAGING", "MINING", "TAMING"}
SONSTIGE = "OTHER"

# A pet with this item counts one rarity higher than it is - its price belongs to a
# different product and distorts every comparison.
TIER_BOOST = re.compile(r"Held Item:\s*Tier Boost", re.IGNORECASE)
# "(2/10) Pet Candy Used" - candies push the level, not the experience
PET_CANDY = re.compile(r"\((\d+)/\d+\)\s*Pet Candy Used", re.IGNORECASE)

# Only this level counts as "fully leveled"
HOECHSTSTUFE = 100
# Fewer than this is not a reliable market price but an outlier
MIN_ANGEBOTE = 2


def hole(url: str, versuche: int = 3) -> dict:
    for versuch in range(versuche):
        try:
            req = urllib.request.Request(url, headers=KOPF)
            with urllib.request.urlopen(req, timeout=60) as antwort:
                return json.load(antwort)
        except (urllib.error.URLError, TimeoutError, json.JSONDecodeError) as e:
            if versuch == versuche - 1:
                raise
            print(f"  Attempt {versuch + 1} failed ({e}), retrying ...", file=sys.stderr)
    return {}


class Erfahrung:
    """How much experience a level costs - depending on rarity and pet type."""

    def __init__(self, daten: dict) -> None:
        self.stufen: list[int] = daten["pet_levels"]
        self.versatz: dict[str, int] = daten["pet_rarity_offset"]
        self.sonderfaelle: dict[str, dict] = daten.get("custom_pet_leveling", {})
        self.sparten: dict[str, str] = daten.get("pet_types", {})

    def tabelle(self, pet_id: str, seltenheit: str) -> tuple[list[int], int, int]:
        """Level table, start offset and max level for this pet."""
        sonder = self.sonderfaelle.get(pet_id, {})
        hoechste = sonder.get("max_level", HOECHSTSTUFE)
        versatz = self.versatz.get(seltenheit, 0)
        if "rarity_offset" in sonder:
            versatz = sonder["rarity_offset"].get(seltenheit, versatz)

        stufen = self.stufen
        eigene = sonder.get("pet_levels")
        if eigene:
            # The pet's own table CONTINUES THE BASE, it does not replace it. The three
            # dragons level to 100 like any other legendary, only above that do their
            # own costs of 1,886,700 each apply. Their list has exactly one hundred
            # entries - those are the hundred steps from 100 to 200, not the
            # ninety-nine before.
            #
            # Replacing it calculates the first hundred levels with dragon costs and
            # lets the list run out at the end: for a level 80 that gave 1,886,700
            # missing experience instead of 208,404,000 - a single step. The window
            # then showed a ratio of 223 coins per experience next to 3.18 for the
            # same egg at level 1, and the broken row sat at the very top.
            stufen = self.stufen[versatz:] + eigene
            versatz = 0   # the offset is already contained in the slice
        return stufen, versatz, hoechste

    def gesamt(self, pet_id: str, seltenheit: str, stufe: int) -> float:
        """Total experience already collected up to this level."""
        stufen, versatz, hoechste = self.tabelle(pet_id, seltenheit)
        stufe = max(1, min(stufe, hoechste))
        bis = versatz + stufe - 1
        return float(sum(stufen[versatz:bis])) if bis > versatz else 0.0

    def hoechststufe(self, pet_id: str, seltenheit: str) -> int:
        return self.tabelle(pet_id, seltenheit)[2]


# What Hypixel puts in front of the name, such as "[119*]" for the levels above the
# max level. Not part of the name and has no place in the list.
VORSATZ = re.compile(r"^(?:\[[^\]]*\]\s*)+")


def blosser_name(anzeigename: str) -> str:
    """The name without colors and without leading bracketed tags."""
    return VORSATZ.sub("", FARBE.sub("", anzeigename or "").strip()).strip()


def pet_id(anzeigename: str) -> str:
    """Turns "Rose Dragon Egg" into ROSE_DRAGON - that is its name in the pet data."""
    name = blosser_name(anzeigename)
    name = re.sub(r"\s+Egg$", "", name, flags=re.IGNORECASE)
    return re.sub(r"[^A-Z0-9]+", "_", name.upper()).strip("_")


def sammle_pets() -> tuple[list[dict], int]:
    """All buy-it-now offers for pets, across all pages of the auction house."""
    erste = hole(AUKTIONEN.format(page=0))
    seiten = int(erste.get("totalPages") or 1)
    gefunden: list[dict] = []
    gesamt = 0

    def verarbeite(daten: dict) -> None:
        nonlocal gesamt
        for a in daten.get("auctions", []):
            gesamt += 1
            if not a.get("bin"):
                continue  # A running bid is not a price one can pay
            treffer = NAME_MUSTER.match(a.get("item_name", ""))
            if not treffer:
                continue
            lore = FARBE.sub("", a.get("item_lore", "") or "")
            # A pet with a borrowed rarity does not belong in the comparison
            if TIER_BOOST.search(lore):
                continue
            bonbons = PET_CANDY.search(lore)
            sparte = SPARTE.search(a.get("item_lore", ""))
            gefunden.append({
                "candy": int(bonbons.group(1)) if bonbons else 0,
                # The auction's ID - with it the auction can be opened directly in
                # game (/viewauction), without searching the auction house
                "auktion": str(a.get("uuid") or ""),
                "id": pet_id(treffer.group("name")),
                "name": blosser_name(treffer.group("name")),
                "stufe": int(treffer.group("lvl")),
                "seltenheit": (a.get("tier") or "").upper(),
                "preis": int(a.get("starting_bid") or 0),
                "sparte": (sparte.group("sparte").strip().upper() if sparte else ""),
            })

    verarbeite(erste)
    for seite in range(1, seiten):
        verarbeite(hole(AUKTIONEN.format(page=seite)))
    return gefunden, gesamt


def sparte_von(pet: dict, kennung: str, xp: Erfahrung) -> str:
    """The pet's category, mapped to the known names."""
    roh = (pet.get("sparte") or xp.sparten.get(kennung, "") or "").upper()
    return roh if roh in SPARTEN else SONSTIGE


def fertige(pets: list[dict], xp: Erfahrung) -> list[dict]:
    """The cheapest offer per pet type at max level.

    Answers the question "what does the cheapest finished one cost" - regardless
    of whether leveling is currently worth it.
    """
    beste: dict[tuple[str, str], dict] = {}
    for p in pets:
        if p["preis"] <= 0 or not p["seltenheit"]:
            continue
        hoechste = xp.hoechststufe(p["id"], p["seltenheit"])
        if p["stufe"] < hoechste:
            continue
        schluessel = (p["id"], p["seltenheit"])
        vorher = beste.get(schluessel)
        if vorher is None or p["preis"] < vorher["preis"]:
            beste[schluessel] = {
                "auktion": p.get("auktion", ""),
                "id": p["id"],
                "name": p["name"],
                "sparte": sparte_von(p, p["id"], xp),
                "seltenheit": p["seltenheit"],
                "stufe": p["stufe"],
                "preis": p["preis"],
            }
    return sorted(beste.values(), key=lambda e: e["preis"])


def frische(pets: list[dict], xp: Erfahrung) -> list[dict]:
    """The cheapest offer per pet type at level one.

    The counterpart to fertige(). It is needed to quantify the gain: when a pet
    reaches max level in the profit tracker, the whole price of the finished pet
    has not been added - the freshly hatched one was already there and already
    listed with its value. Only the difference has grown.
    """
    beste: dict[tuple[str, str], dict] = {}
    for p in pets:
        if p["preis"] <= 0 or not p["seltenheit"] or p["stufe"] != 1:
            continue
        # Candies raise the level without experience behind it - such a pet is not a
        # freshly hatched one and its price is not the entry price
        if p.get("candy", 0) > 0:
            continue
        schluessel = (p["id"], p["seltenheit"])
        vorher = beste.get(schluessel)
        if vorher is None or p["preis"] < vorher["preis"]:
            beste[schluessel] = {
                "auktion": p.get("auktion", ""),
                "id": p["id"],
                "name": p["name"],
                "sparte": sparte_von(p, p["id"], xp),
                "seltenheit": p["seltenheit"],
                "stufe": 1,
                "preis": p["preis"],
            }
    return sorted(beste.values(), key=lambda e: e["preis"])


def rechne(pets: list[dict], xp: Erfahrung) -> list[dict]:
    """Per offer: what it costs, what it is worth finished, and what lies in between."""
    nach_art: dict[tuple[str, str], list[dict]] = defaultdict(list)
    for p in pets:
        if p["preis"] > 0 and p["seltenheit"]:
            nach_art[(p["id"], p["seltenheit"])].append(p)

    # The cheapest level 100 per type - for the dragons, whose target is 200
    hundert: dict[tuple[str, str], int] = {}
    for p in pets:
        if p["stufe"] != 100 or p["preis"] <= 0 or not p["seltenheit"]:
            continue
        schluessel = (p["id"], p["seltenheit"])
        if schluessel not in hundert or p["preis"] < hundert[schluessel]:
            hundert[schluessel] = p["preis"]

    ergebnis = []
    for (kennung, seltenheit), angebote in nach_art.items():
        hoechste = xp.hoechststufe(kennung, seltenheit)
        fertige = [p["preis"] for p in angebote if p["stufe"] >= hoechste]
        if len(fertige) < MIN_ANGEBOTE:
            continue  # Without a comparison price at max level the profit is guesswork
        zielpreis = min(fertige)
        xp_ziel = xp.gesamt(kennung, seltenheit, hoechste)

        for p in angebote:
            if p["stufe"] >= hoechste:
                continue
            fehlend = xp_ziel - xp.gesamt(kennung, seltenheit, p["stufe"])
            if fehlend <= 0:
                continue
            gewinn = zielpreis - p["preis"]
            if gewinn <= 0:
                continue
            ergebnis.append({
                "auktion": p.get("auktion", ""),
                "candy": p.get("candy", 0),
                # For the three dragons the max level is 200; the price of a level
                # 100 is still of interest, because that is where most people get in
                "preis100": hundert.get((kennung, seltenheit), 0),
                "id": kennung,
                "name": p["name"],
                "sparte": sparte_von(p, kennung, xp),
                "seltenheit": seltenheit,
                "stufe": p["stufe"],
                "preis": p["preis"],
                "zielpreis": zielpreis,
                "zielstufe": hoechste,
                "gewinn": gewinn,
                "xp": round(fehlend),
                "proXp": round(gewinn / fehlend, 4),
            })

    # Two offers per pet and rarity: the best overall and the best at level 1.
    # Otherwise the same pet appears ten times - but with only one entry, level 1
    # dropped out as soon as a level 40 had the better ratio, and whoever ticked
    # "Level 1 only" in the window no longer saw the pet at all. That is exactly
    # where one buys freshly hatched, and its price is a question of its own.
    beste: dict[tuple[str, str, bool], dict] = {}
    for e in ergebnis:
        schluessel = (e["id"], e["seltenheit"], e["stufe"] == 1)
        if schluessel not in beste or e["proXp"] > beste[schluessel]["proXp"]:
            beste[schluessel] = e
    return sorted(beste.values(), key=lambda e: -e["proXp"])


def kappe(reihen: list[dict], je_topf: int = 40) -> list[dict]:
    """Shortens the list - but per category and entry level, not across everything.

    Until now the cut had to be global: the hundred best ratios, done. The window,
    however, filters by category, and then the visibility of a Foraging pet depends
    on how well the Combat pets are doing right now. A level 1 Jade Dragon yields
    0.3 coins per experience - honestly calculated the last place, but it is the only
    Foraging pet of its kind, and whoever looks under Foraging is looking for exactly it.

    Hence one bucket per category, split again into "level 1" and "rest": "Level 1
    only" is a question of its own that should not fail because forty leveled offers
    are ahead of it. The order within the buckets is already settled, the input is
    sorted by ratio.
    """
    toepfe: dict[tuple[str, bool], list[dict]] = defaultdict(list)
    for e in reihen:
        toepfe[(e["sparte"], e["stufe"] == 1)].append(e)
    gekappt = [e for topf in toepfe.values() for e in topf[:je_topf]]
    return sorted(gekappt, key=lambda e: -e["proXp"])


def main() -> int:
    ziel = Path(sys.argv[1] if len(sys.argv) > 1 else "petprofit.json")
    print("Fetching pet data ...")
    xp = Erfahrung(hole(PET_DATEN))
    print("Going through the auction house ...")
    pets, gesamt = sammle_pets()
    print(f"  {gesamt:,} offers seen, {len(pets):,} of them buy-it-now pets")
    reihen = rechne(pets, xp)
    print(f"  {len(reihen):,} pets with a chance of profit, {len(kappe(reihen)):,} of them in the list")
    fertig = fertige(pets, xp)
    print(f"  {len(fertig):,} pet types with an offer at max level")
    frisch = frische(pets, xp)
    print(f"  {len(frisch):,} pet types with an offer at level one")

    ziel.parent.mkdir(parents=True, exist_ok=True)
    ziel.write_text(json.dumps({
        "aktualisiert": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "angebote": gesamt,
        "pets": kappe(reihen),
        "fertige": fertig[:150],
        "frische": frisch[:300],
    }, ensure_ascii=False, indent=1), encoding="utf-8")
    print(f"written: {ziel} ({ziel.stat().st_size:,} bytes)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
