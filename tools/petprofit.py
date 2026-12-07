"""Sucht im Auktionshaus die Pets, bei denen sich das Hochleveln am meisten lohnt.

Läuft nicht auf dem Spieler-PC, sondern als GitHub Action: dort werden die rund vierzig
Seiten des Auktionshauses geladen und ausgewertet, und heraus fällt eine kleine Datei,
die die Mod in einem Zug holt. So kostet die Auswertung niemanden Rechenzeit im Spiel.

Gerechnet wird je Auktion: Was kostet dieses Pet jetzt, was kostet dasselbe Pet auf
Höchststufe, und wie viel Erfahrung liegt dazwischen? Der Gewinn je Erfahrungspunkt
sagt, wo sich die Arbeit am ehesten lohnt.

    python petprofit.py [ziel.json]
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

# "[Lvl 40] Rose Dragon Egg" - Stufe und Name stehen im Auktionstitel
NAME_MUSTER = re.compile(r"^\[Lvl (?<lvl>\d+)\] (?<name>.+)$".replace("?<", "?P<"))
# Aus der Beschreibung: "Farming Pet", "Combat Pet" - die Sparte des Pets
SPARTE = re.compile(r"§8(?P<sparte>[A-Za-z ]+) Pet")
FARBE = re.compile("§.")
# Die Sparten, nach denen sich die Liste filtern lässt. Was Hypixel sonst noch an
# Scherz-Pets führt (etwa GABAGOOL), fällt unter SONSTIGE - sonst stünde in der
# Auswahl irgendwann ein Knopf für ein einziges Pet.
SPARTEN = {"ALCHEMY", "COMBAT", "ENCHANTING", "FARMING", "FISHING", "FORAGING", "MINING", "TAMING"}
SONSTIGE = "OTHER"

# Ein Pet mit diesem Gegenstand zählt eine Seltenheitsstufe höher, als es ist - sein
# Preis gehört zu einer anderen Ware und verzerrt jeden Vergleich.
TIER_BOOST = re.compile(r"Held Item:\s*Tier Boost", re.IGNORECASE)
# "(2/10) Pet Candy Used" - Bonbons treiben die Stufe, nicht die Erfahrung
PET_CANDY = re.compile(r"\((\d+)/\d+\)\s*Pet Candy Used", re.IGNORECASE)

# Nur diese Stufen gelten als "fertig hochgezogen"
HOECHSTSTUFE = 100
# Weniger als das ist kein belastbarer Marktpreis, sondern ein Ausreißer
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
            print(f"  Versuch {versuch + 1} fehlgeschlagen ({e}), nochmal ...", file=sys.stderr)
    return {}


class Erfahrung:
    """Wie viel Erfahrung eine Stufe kostet - je nach Seltenheit und Pet-Art."""

    def __init__(self, daten: dict) -> None:
        self.stufen: list[int] = daten["pet_levels"]
        self.versatz: dict[str, int] = daten["pet_rarity_offset"]
        self.sonderfaelle: dict[str, dict] = daten.get("custom_pet_leveling", {})
        self.sparten: dict[str, str] = daten.get("pet_types", {})

    def tabelle(self, pet_id: str, seltenheit: str) -> tuple[list[int], int, int]:
        """Stufentabelle, Startversatz und Höchststufe für dieses Pet."""
        sonder = self.sonderfaelle.get(pet_id, {})
        hoechste = sonder.get("max_level", HOECHSTSTUFE)
        versatz = self.versatz.get(seltenheit, 0)
        if "rarity_offset" in sonder:
            versatz = sonder["rarity_offset"].get(seltenheit, versatz)

        stufen = self.stufen
        eigene = sonder.get("pet_levels")
        if eigene:
            # Die eigene Tabelle SETZT DIE BASIS FORT, sie ersetzt sie nicht. Die drei
            # Drachen steigen bis Stufe 100 wie jedes andere Legendäre, erst darüber
            # gelten ihre eigenen Kosten von je 1.886.700. Ihre Liste hat genau hundert
            # Einträge - das sind die hundert Schritte von 100 auf 200, nicht die
            # neunundneunzig davor.
            #
            # Wer sie ersetzt, rechnet die ersten hundert Stufen mit Drachenkosten und
            # lässt die Liste am Ende auslaufen: Für einen Achtziger kamen so 1.886.700
            # fehlende Erfahrung heraus statt 208.404.000 - ein einziger Schritt. Im
            # Fenster stand dann ein Verhältnis von 223 Münzen je Erfahrung neben
            # 3,18 beim selben Ei auf Stufe 1, und die kaputte Zeile stand ganz oben.
            stufen = self.stufen[versatz:] + eigene
            versatz = 0   # der Versatz steckt schon im Ausschnitt
        return stufen, versatz, hoechste

    def gesamt(self, pet_id: str, seltenheit: str, stufe: int) -> float:
        """Gesamte Erfahrung, die bis zu dieser Stufe schon gesammelt wurde."""
        stufen, versatz, hoechste = self.tabelle(pet_id, seltenheit)
        stufe = max(1, min(stufe, hoechste))
        bis = versatz + stufe - 1
        return float(sum(stufen[versatz:bis])) if bis > versatz else 0.0

    def hoechststufe(self, pet_id: str, seltenheit: str) -> int:
        return self.tabelle(pet_id, seltenheit)[2]


# Was Hypixel dem Namen voranstellt, etwa "[119*]" für die Stufen über der
# Höchststufe. Gehört nicht zum Namen und hat in der Liste nichts verloren.
VORSATZ = re.compile(r"^(?:\[[^\]]*\]\s*)+")


def blosser_name(anzeigename: str) -> str:
    """Der Name ohne Farben und ohne vorangestellte Klammerangaben."""
    return VORSATZ.sub("", FARBE.sub("", anzeigename or "").strip()).strip()


def pet_id(anzeigename: str) -> str:
    """Aus "Rose Dragon Egg" wird ROSE_DRAGON - so heißt es in den Pet-Daten."""
    name = blosser_name(anzeigename)
    name = re.sub(r"\s+Egg$", "", name, flags=re.IGNORECASE)
    return re.sub(r"[^A-Z0-9]+", "_", name.upper()).strip("_")


def sammle_pets() -> tuple[list[dict], int]:
    """Alle Sofortkauf-Angebote für Pets, über alle Seiten des Auktionshauses."""
    erste = hole(AUKTIONEN.format(page=0))
    seiten = int(erste.get("totalPages") or 1)
    gefunden: list[dict] = []
    gesamt = 0

    def verarbeite(daten: dict) -> None:
        nonlocal gesamt
        for a in daten.get("auctions", []):
            gesamt += 1
            if not a.get("bin"):
                continue  # Ein laufendes Gebot ist kein Preis, den man zahlen kann
            treffer = NAME_MUSTER.match(a.get("item_name", ""))
            if not treffer:
                continue
            lore = FARBE.sub("", a.get("item_lore", "") or "")
            # Wer eine geliehene Seltenheit trägt, gehört nicht in den Vergleich
            if TIER_BOOST.search(lore):
                continue
            bonbons = PET_CANDY.search(lore)
            sparte = SPARTE.search(a.get("item_lore", ""))
            gefunden.append({
                "candy": int(bonbons.group(1)) if bonbons else 0,
                # Die Kennung der Auktion - damit lässt sie sich im Spiel direkt
                # öffnen (/viewauction), ohne im Auktionshaus zu suchen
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
    """Die Sparte des Pets, auf die bekannten Namen gebracht."""
    roh = (pet.get("sparte") or xp.sparten.get(kennung, "") or "").upper()
    return roh if roh in SPARTEN else SONSTIGE


def fertige(pets: list[dict], xp: Erfahrung) -> list[dict]:
    """Das günstigste Angebot je Pet-Art auf Höchststufe.

    Beantwortet die Frage "was kostet das billigste fertige Exemplar" - unabhängig
    davon, ob sich das Hochziehen gerade lohnt.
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
    """Das günstigste Angebot je Pet-Art auf Stufe eins.

    Das Gegenstück zu fertige(). Gebraucht wird es, um den Zugewinn zu beziffern: Wenn
    im Profit-Tracker ein Pet die Höchststufe erreicht, ist nicht der ganze Preis des
    fertigen Tiers dazugekommen - das frisch geschlüpfte war schon da und stand dort
    schon mit seinem Wert. Angewachsen ist nur der Unterschied.
    """
    beste: dict[tuple[str, str], dict] = {}
    for p in pets:
        if p["preis"] <= 0 or not p["seltenheit"] or p["stufe"] != 1:
            continue
        # Bonbons heben die Stufe, ohne dass Erfahrung dahintersteckt - so ein Tier ist
        # kein frisch geschlüpftes und sein Preis nicht der Einstiegspreis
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
    """Je Angebot: was es kostet, was es fertig wert ist, und was dazwischen liegt."""
    nach_art: dict[tuple[str, str], list[dict]] = defaultdict(list)
    for p in pets:
        if p["preis"] > 0 and p["seltenheit"]:
            nach_art[(p["id"], p["seltenheit"])].append(p)

    # Der günstigste Hundertste je Art - für die Drachen, deren Ziel bei 200 liegt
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
            continue  # Ohne Vergleichspreis auf Höchststufe ist der Gewinn geraten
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
                # Bei den drei Drachen ist die Höchststufe 200; der Preis eines
                # Hundertsten interessiert trotzdem, weil dort die meisten einsteigen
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

    # Je Pet und Seltenheit zwei Angebote: das beste überhaupt und das beste auf
    # Stufe 1. Sonst steht zehnmal dasselbe Pet da - aber mit nur einem Eintrag fiel die
    # Stufe 1 weg, sobald ein Vierziger das bessere Verhältnis hatte, und wer im Fenster
    # "Level 1 only" anhakte, sah das Pet gar nicht mehr. Frisch geschlüpft kauft man
    # aber genau dort, und der Preis dafür ist eine eigene Frage.
    beste: dict[tuple[str, str, bool], dict] = {}
    for e in ergebnis:
        schluessel = (e["id"], e["seltenheit"], e["stufe"] == 1)
        if schluessel not in beste or e["proXp"] > beste[schluessel]["proXp"]:
            beste[schluessel] = e
    return sorted(beste.values(), key=lambda e: -e["proXp"])


def kappe(reihen: list[dict], je_topf: int = 40) -> list[dict]:
    """Kürzt die Liste - aber je Sparte und Einstiegsstufe, nicht über alles.

    Gekappt werden musste bisher global: die hundert besten Verhältnisse, fertig. Das
    Fenster filtert aber nach Sparte, und dann hängt die Sichtbarkeit eines Foraging-Pets
    davon ab, wie gut die Combat-Pets gerade stehen. Ein Jade Dragon auf Stufe 1 bringt
    0,3 Münzen je Erfahrung - ehrlich gerechnet der letzte Platz, aber es ist das einzige
    Foraging-Pet seiner Art, und wer unter Foraging nachsieht, sucht genau danach.

    Darum je Sparte ein eigener Topf, und darin noch einmal getrennt nach "Stufe 1" und
    "Rest": "Level 1 only" ist eine eigene Frage, die nicht daran scheitern soll, dass
    vierzig hochgezogene Angebote davor liegen. Die Reihenfolge innerhalb der Töpfe
    steht schon, die Eingabe ist nach Verhältnis sortiert.
    """
    toepfe: dict[tuple[str, bool], list[dict]] = defaultdict(list)
    for e in reihen:
        toepfe[(e["sparte"], e["stufe"] == 1)].append(e)
    gekappt = [e for topf in toepfe.values() for e in topf[:je_topf]]
    return sorted(gekappt, key=lambda e: -e["proXp"])


def main() -> int:
    ziel = Path(sys.argv[1] if len(sys.argv) > 1 else "petprofit.json")
    print("Pet-Daten holen ...")
    xp = Erfahrung(hole(PET_DATEN))
    print("Auktionshaus durchgehen ...")
    pets, gesamt = sammle_pets()
    print(f"  {gesamt:,} Angebote gesehen, {len(pets):,} davon Pets zum Sofortkauf")
    reihen = rechne(pets, xp)
    print(f"  {len(reihen):,} Pets mit Gewinnaussicht, {len(kappe(reihen)):,} davon in der Liste")
    fertig = fertige(pets, xp)
    print(f"  {len(fertig):,} Pet-Arten mit einem Angebot auf Hoechststufe")
    frisch = frische(pets, xp)
    print(f"  {len(frisch):,} Pet-Arten mit einem Angebot auf Stufe eins")

    ziel.parent.mkdir(parents=True, exist_ok=True)
    ziel.write_text(json.dumps({
        "aktualisiert": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "angebote": gesamt,
        "pets": kappe(reihen),
        "fertige": fertig[:150],
        "frische": frisch[:300],
    }, ensure_ascii=False, indent=1), encoding="utf-8")
    print(f"geschrieben: {ziel} ({ziel.stat().st_size:,} Bytes)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
